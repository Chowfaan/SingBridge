use jni::errors::ThrowRuntimeExAndDefault;
use jni::sys::jstring;
use jni::objects::{JObject, JString};
use jni::refs::Global;
use jni::{jni_sig, jni_str, EnvUnowned, JavaVM, JValue};
use serde_json::{json, Map, Value};
use std::collections::hash_map::DefaultHasher;
use std::collections::{HashMap, HashSet};
use std::hash::{Hash, Hasher};
use std::sync::{Mutex, OnceLock};
use std::time::Instant;

mod subscription;

const DIRECT: &str = "DIRECT";
const REJECT: &str = "REJECT";

const RULE_TYPES: [(&str, &str); 12] = [
    ("DOMAIN", "domain"),
    ("DOMAIN-SUFFIX", "domain_suffix"),
    ("DOMAIN-KEYWORD", "domain_keyword"),
    ("DOMAIN-REGEX", "domain_regex"),
    ("IP-CIDR", "ip_cidr"),
    ("IP-CIDR6", "ip_cidr"),
    ("SRC-IP-CIDR", "source_ip_cidr"),
    ("DST-PORT", "port"),
    ("SRC-PORT", "source_port"),
    ("PROCESS-NAME", "process_name"),
    ("PROCESS-PATH", "process_path"),
    ("NETWORK", "network"),
];

const DOMAIN_FIELDS: [&str; 4] = ["domain", "domain_suffix", "domain_keyword", "domain_regex"];

const LAN_CIDRS: [&str; 9] = [
    "127.0.0.0/8",
    "10.0.0.0/8",
    "172.16.0.0/12",
    "192.168.0.0/16",
    "169.254.0.0/16",
    "100.64.0.0/10",
    "::1/128",
    "fe80::/10",
    "fc00::/7",
];

struct Bridge {
    vm: JavaVM,
    sink: Global<JObject<'static>>,
}

struct CacheEntry {
    key: u64,
    output: String,
}

static BRIDGE: OnceLock<Bridge> = OnceLock::new();
static CHINA_CIDRS: OnceLock<Vec<String>> = OnceLock::new();
static CN_RULESET_JSON: OnceLock<String> = OnceLock::new();
static CACHE: Mutex<Option<CacheEntry>> = Mutex::new(None);

fn log(message: &str) {
    if let Some(bridge) = BRIDGE.get() {
        let _ = bridge
            .vm
            .attach_current_thread(|env| -> jni::errors::Result<()> {
                let text = JString::from_str(env, message)?;
                env.call_method(
                    &bridge.sink,
                    jni_str!("log"),
                    jni_sig!("(Ljava/lang/String;)V"),
                    &[JValue::from(&text)],
                )?;
                Ok(())
            });
    }
}

#[no_mangle]
#[allow(non_snake_case)]
pub extern "system" fn Java_com_responseapi_singbridge_NativeCore_nativeInit<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _this: JObject<'caller>,
    cidrs: JString<'caller>,
    sink: JObject<'caller>,
) {
    unowned_env
        .with_env(|env| -> jni::errors::Result<()> {
            let text = cidrs.mutf8_chars(env)?.to_string();
            let list: Vec<String> = text
                .lines()
                .map(|line| line.trim().to_string())
                .filter(|line| !line.is_empty())
                .collect();
            let ruleset = build_ruleset_json(&list);
            let _ = CN_RULESET_JSON.set(ruleset);
            let _ = CHINA_CIDRS.set(list);
            let vm = env.get_java_vm()?;
            let global = env.new_global_ref(sink)?;
            let _ = BRIDGE.set(Bridge { vm, sink: global });
            Ok(())
        })
        .resolve::<ThrowRuntimeExAndDefault>();
}

#[no_mangle]
#[allow(non_snake_case)]
pub extern "system" fn Java_com_responseapi_singbridge_NativeCore_nativeConvert<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _this: JObject<'caller>,
    yaml: JString<'caller>,
    port: jni::sys::jint,
) -> jstring {
    let mut result: jstring = std::ptr::null_mut();
    unowned_env
        .with_env(|env| -> jni::errors::Result<()> {
            let text = yaml.mutf8_chars(env)?.to_string();
            match convert_subscription(&text, port as u16) {
                Ok(output) => {
                    let value = JString::from_str(env, output)?;
                    result = value.into_raw();
                }
                Err(message) => {
                    let _ = env.throw(message);
                }
            }
            Ok(())
        })
        .resolve::<ThrowRuntimeExAndDefault>();
    result
}

fn build_ruleset_json(cidrs: &[String]) -> String {
    let ip_cidr: Vec<Value> = cidrs
        .iter()
        .map(|cidr| Value::String(cidr.clone()))
        .collect();
    let value = json!({
        "version": 1,
        "rules": [{"ip_cidr": ip_cidr}],
    });
    serde_json::to_string(&value).unwrap_or_default()
}

#[no_mangle]
#[allow(non_snake_case)]
pub extern "system" fn Java_com_responseapi_singbridge_NativeCore_nativeRuleSet<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _this: JObject<'caller>,
) -> jstring {
    let mut result: jstring = std::ptr::null_mut();
    unowned_env
        .with_env(|env| -> jni::errors::Result<()> {
            let ruleset = CN_RULESET_JSON.get().cloned().unwrap_or_default();
            let value = JString::from_str(env, ruleset)?;
            result = value.into_raw();
            Ok(())
        })
        .resolve::<ThrowRuntimeExAndDefault>();
    result
}

fn cache_key(text: &str, china: &[String], port: u16) -> u64 {
    let mut hasher = DefaultHasher::new();
    text.hash(&mut hasher);
    china.hash(&mut hasher);
    port.hash(&mut hasher);
    hasher.finish()
}

fn convert_subscription(text: &str, port: u16) -> Result<String, String> {
    let china = CHINA_CIDRS.get().map(|list| list.as_slice()).unwrap_or(&[]);
    let key = cache_key(text, china, port);
    let cached = CACHE.lock().ok().and_then(|guard| {
        guard
            .as_ref()
            .filter(|entry| entry.key == key)
            .map(|entry| entry.output.clone())
    });
    if let Some(output) = cached {
        log("阶段[缓存] 命中");
        return Ok(output);
    }
    let output = convert_subscription_with(text, china, port)?;
    if let Ok(mut guard) = CACHE.lock() {
        *guard = Some(CacheEntry {
            key,
            output: output.clone(),
        });
    }
    Ok(output)
}

fn convert_subscription_with(text: &str, china: &[String], port: u16) -> Result<String, String> {
    let trimmed = text.trim().trim_start_matches('\u{feff}');
    let started = Instant::now();
    if let Ok(loaded) = serde_yaml_ng::from_str::<Value>(trimmed) {
        if let Some(root) = loaded.as_object() {
            if root.contains_key("proxies") || root.contains_key("proxy-groups") {
                log(&format!(
                    "阶段[YAML解析] {}ms",
                    started.elapsed().as_millis()
                ));
                return convert_root(root, china, port);
            }
        }
    }
    if let Some(decoded) = subscription::decode_base64_text(trimmed) {
        let decoded = decoded.trim().trim_start_matches('\u{feff}');
        if decoded.contains("://") {
            log("阶段[Base64解码] 命中");
            let uri_started = Instant::now();
            let proxies = subscription::parse_uri_list(decoded);
            if proxies.is_empty() {
                return Err("no supported nodes in subscription".to_string());
            }
            log(&format!(
                "阶段[URI解析] {}ms {}个节点",
                uri_started.elapsed().as_millis(),
                proxies.len()
            ));
            let root = subscription::root_from_proxies(proxies);
            return convert_root(&root, china, port);
        }
        if let Ok(loaded) = serde_yaml_ng::from_str::<Value>(decoded) {
            if let Some(root) = loaded.as_object() {
                if root.contains_key("proxies") || root.contains_key("proxy-groups") {
                    log(&format!(
                        "阶段[Base64解码] {}ms",
                        started.elapsed().as_millis()
                    ));
                    return convert_root(root, china, port);
                }
            }
        }
    }
    if trimmed.contains("://") {
        let uri_started = Instant::now();
        let proxies = subscription::parse_uri_list(trimmed);
        if proxies.is_empty() {
            return Err("no supported nodes in subscription".to_string());
        }
        log(&format!(
            "阶段[URI解析] {}ms {}个节点",
            uri_started.elapsed().as_millis(),
            proxies.len()
        ));
        let root = subscription::root_from_proxies(proxies);
        return convert_root(&root, china, port);
    }
    Err("not a clash config".to_string())
}

#[cfg(test)]
fn convert_yaml_with(text: &str, china: &[String], port: u16) -> Result<String, String> {
    let started = Instant::now();
    let loaded: Value = serde_yaml_ng::from_str(text).map_err(|e| e.to_string())?;
    if loaded.is_null() {
        return Err("empty config".to_string());
    }
    if !loaded.is_object() {
        return Err("not a clash config".to_string());
    }
    log(&format!(
        "阶段[YAML解析] {}ms",
        started.elapsed().as_millis()
    ));
    let root = loaded
        .as_object()
        .ok_or_else(|| "not a clash config".to_string())?;
    convert_root(root, china, port)
}

fn convert_root(root: &Map<String, Value>, china: &[String], port: u16) -> Result<String, String> {
    let all_proxies = map_list(root.get("proxies"))?;
    let all_groups = map_list(root.get("proxy-groups"))?;
    let rules = string_list(root.get("rules"));
    validate_group_refs(&all_proxies, &all_groups)?;
    let (proxies, alias) = dedupe_proxies(&all_proxies);
    let groups = dedupe_groups(&all_groups);
    let (outbounds, endpoints) = build_outbounds(&proxies, &groups, &alias)?;
    let config = timed("构建输出", |_| String::new(), || {
        let defaults = group_defaults(&groups, &alias);
        let result = convert_rules(&rules, &defaults, &alias, china);
        Ok::<Value, String>(assemble_config(
            &groups, outbounds, endpoints, &result, china, port,
        ))
    })?;
    serde_json::to_string_pretty(&config).map_err(|e| e.to_string())
}

fn timed<T, F>(name: &str, detail: impl FnOnce(&T) -> String, block: F) -> Result<T, String>
where
    F: FnOnce() -> Result<T, String>,
{
    let started = Instant::now();
    let value = block()?;
    log(&format!(
        "阶段[{}] {}ms{}",
        name,
        started.elapsed().as_millis(),
        detail(&value)
    ));
    Ok(value)
}

fn validate_group_refs(
    proxies: &[&Map<String, Value>],
    groups: &[&Map<String, Value>],
) -> Result<(), String> {
    let mut tags = HashSet::new();
    for proxy in proxies {
        if let Some(name) = as_str_val(proxy.get("name")) {
            tags.insert(name);
        }
    }
    for group in groups {
        if let Some(name) = as_str_val(group.get("name")) {
            tags.insert(name);
        }
    }
    tags.insert(DIRECT.to_string());
    tags.insert(REJECT.to_string());
    for group in groups {
        for reference in obj_list(group.get("proxies")) {
            match as_str_val(Some(reference)) {
                Some(name) => {
                    if !tags.contains(&name) {
                        return Err(format!("unknown group ref: {}", name));
                    }
                }
                None => return Err("unknown group ref: null".to_string()),
            }
        }
    }
    Ok(())
}

fn remap(alias: &HashMap<String, String>, name: &str) -> String {
    alias
        .get(name)
        .cloned()
        .unwrap_or_else(|| name.to_string())
}

fn dedupe_proxies<'a>(
    proxies: &[&'a Map<String, Value>],
) -> (Vec<&'a Map<String, Value>>, HashMap<String, String>) {
    let mut kept = Vec::new();
    let mut alias = HashMap::new();
    let mut by_content: HashMap<String, String> = HashMap::new();
    let mut used_names = HashSet::new();
    for proxy in proxies.iter().copied() {
        let ptype = as_str_val(proxy.get("type")).unwrap_or_default();
        let name = as_str_val(proxy.get("name")).unwrap_or(ptype);
        if used_names.contains(&name) {
            continue;
        }
        used_names.insert(name.clone());
        let mut content = Map::new();
        for (key, value) in proxy.iter() {
            if key != "name" {
                content.insert(key.clone(), value.clone());
            }
        }
        let key = serde_json::to_string(&Value::Object(content)).unwrap_or_default();
        if let Some(existing) = by_content.get(&key) {
            alias.insert(name, existing.clone());
            continue;
        }
        by_content.insert(key, name);
        kept.push(proxy);
    }
    (kept, alias)
}

fn dedupe_groups<'a>(groups: &[&'a Map<String, Value>]) -> Vec<&'a Map<String, Value>> {
    let mut kept = Vec::new();
    let mut used_names = HashSet::new();
    for group in groups.iter().copied() {
        let name = as_str_val(group.get("name")).unwrap_or_default();
        if used_names.contains(&name) {
            continue;
        }
        used_names.insert(name);
        kept.push(group);
    }
    kept
}

fn build_outbounds(
    proxies: &[&Map<String, Value>],
    groups: &[&Map<String, Value>],
    alias: &HashMap<String, String>,
) -> Result<(Vec<Value>, Vec<Value>), String> {
    let mut outbounds = Vec::new();
    let mut endpoints = Vec::new();
    for proxy in proxies {
        if as_str_val(proxy.get("type")).as_deref() == Some("wireguard") {
            endpoints.push(build_wireguard_endpoint(proxy)?);
        } else {
            outbounds.push(build_proxy(proxy)?);
        }
    }
    for group in groups {
        outbounds.push(build_group(group, alias)?);
    }
    outbounds.push(json!({"type": "direct", "tag": DIRECT, "connect_timeout": "5s"}));
    outbounds.push(json!({"type": "block", "tag": REJECT}));
    Ok((outbounds, endpoints))
}

fn build_wireguard_endpoint(p: &Map<String, Value>) -> Result<Value, String> {
    let name = as_str_val(p.get("name")).unwrap_or_else(|| "wireguard".to_string());
    let required = |key: &str| -> Result<String, String> {
        as_str_val(p.get(key)).ok_or_else(|| format!("node {} missing {}", name, key))
    };
    let server = required("server")?;
    let public_key = required("public-key")?;
    let private_key = required("private-key")?;
    let port = int_of(p.get("port"));
    if port <= 0 {
        return Err(format!("node {} missing port", name));
    }
    let mut addresses = Vec::new();
    if let Some(ip) = as_str_val(p.get("ip")) {
        let ip = ip.trim();
        if !ip.is_empty() {
            addresses.push(if ip.contains('/') {
                ip.to_string()
            } else {
                format!("{}/32", ip)
            });
        }
    }
    if let Some(ipv6) = as_str_val(p.get("ipv6")) {
        let ipv6 = ipv6.trim();
        if !ipv6.is_empty() {
            addresses.push(if ipv6.contains('/') {
                ipv6.to_string()
            } else {
                format!("{}/128", ipv6)
            });
        }
    }
    if addresses.is_empty() {
        return Err(format!("node {} missing ip", name));
    }
    let mut peer = Map::new();
    peer.insert("address".to_string(), Value::String(server));
    peer.insert("port".to_string(), Value::from(port));
    peer.insert("public_key".to_string(), Value::String(public_key));
    if let Some(psk) = as_str_val(p.get("preshared-key"))
        .or_else(|| as_str_val(p.get("pre-shared-key")))
    {
        if !psk.is_empty() {
            peer.insert("pre_shared_key".to_string(), Value::String(psk));
        }
    }
    peer.insert("allowed_ips".to_string(), json!(["0.0.0.0/0", "::/0"]));
    if let Some(Value::Array(items)) = p.get("reserved") {
        let mut reserved = Vec::new();
        for item in items {
            if let Some(number) = item.as_i64() {
                reserved.push(Value::from(number));
            } else if let Some(text) = as_str_val(Some(item)) {
                if let Ok(number) = text.parse::<i64>() {
                    reserved.push(Value::from(number));
                }
            }
        }
        if !reserved.is_empty() {
            peer.insert("reserved".to_string(), Value::Array(reserved));
        }
    }
    if let Some(keepalive) = int_of_opt(p.get("persistent-keepalive"))
        .or_else(|| int_of_opt(p.get("persistent-keepalive-interval")))
    {
        if keepalive > 0 {
            peer.insert(
                "persistent_keepalive_interval".to_string(),
                Value::from(keepalive),
            );
        }
    }
    let mut endpoint = Map::new();
    endpoint.insert("type".to_string(), Value::String("wireguard".to_string()));
    endpoint.insert("tag".to_string(), Value::String(name));
    let address_values: Vec<Value> = addresses.into_iter().map(Value::String).collect();
    endpoint.insert("address".to_string(), Value::Array(address_values));
    endpoint.insert("private_key".to_string(), Value::String(private_key));
    if let Some(mtu) = int_of_opt(p.get("mtu")) {
        if mtu > 0 {
            endpoint.insert("mtu".to_string(), Value::from(mtu));
        }
    }
    endpoint.insert("peers".to_string(), Value::Array(vec![Value::Object(peer)]));
    Ok(Value::Object(endpoint))
}

fn build_proxy(p: &Map<String, Value>) -> Result<Value, String> {
    let ptype = as_str_val(p.get("type")).ok_or_else(|| "node missing type".to_string())?;
    let name = as_str_val(p.get("name")).unwrap_or_else(|| ptype.clone());
    let required = |key: &str| -> Result<String, String> {
        as_str_val(p.get(key)).ok_or_else(|| format!("node {} missing {}", name, key))
    };

    let mut o = Map::new();
    o.insert("tag".to_string(), Value::String(name.clone()));
    let out_type = match ptype.as_str() {
        "ss" => "shadowsocks",
        "socks5" => "socks",
        other => other,
    };
    o.insert("type".to_string(), Value::String(out_type.to_string()));
    o.insert("server".to_string(), Value::String(required("server")?));
    o.insert(
        "server_port".to_string(),
        Value::from(int_of(p.get("port"))),
    );

    match ptype.as_str() {
        "vmess" => {
            o.insert("uuid".to_string(), Value::String(required("uuid")?));
            o.insert(
                "security".to_string(),
                Value::String(
                    as_str_val(p.get("cipher")).unwrap_or_else(|| "auto".to_string()),
                ),
            );
            o.insert(
                "alter_id".to_string(),
                Value::from(int_of(p.get("alterId"))),
            );
            o.insert(
                "packet_encoding".to_string(),
                Value::String("xudp".to_string()),
            );
            if bool_of(p.get("tls"))
                || p.get("servername").map(|v| !v.is_null()).unwrap_or(false)
            {
                o.insert("tls".to_string(), build_tls(p));
            }
            if let Some(transport) = build_transport(p)? {
                o.insert("transport".to_string(), transport);
            }
        }
        "ss" => {
            o.insert("method".to_string(), Value::String(required("cipher")?));
            o.insert("password".to_string(), Value::String(required("password")?));
            let plugin = as_str_val(p.get("plugin"));
            let opts = as_map(p.get("plugin-opts"));
            if plugin.as_deref() == Some("obfs") {
                o.insert("plugin".to_string(), Value::String("obfs-local".to_string()));
                let mode = opts
                    .and_then(|m| as_str_val(m.get("mode")))
                    .unwrap_or_else(|| "http".to_string());
                let mut plugin_opts = format!("obfs={}", mode);
                if let Some(host) = opts.and_then(|m| as_str_val(m.get("host"))) {
                    plugin_opts.push_str(&format!(";obfs-host={}", host));
                }
                o.insert("plugin_opts".to_string(), Value::String(plugin_opts));
            } else if plugin.as_deref() == Some("v2ray-plugin") {
                o.insert(
                    "plugin".to_string(),
                    Value::String("v2ray-plugin".to_string()),
                );
                let mut parts = vec![format!(
                    "mode={}",
                    opts.and_then(|m| as_str_val(m.get("mode")))
                        .unwrap_or_else(|| "websocket".to_string())
                )];
                if let Some(host) = opts.and_then(|m| as_str_val(m.get("host"))) {
                    parts.push(format!("host={}", host));
                }
                if let Some(path) = opts.and_then(|m| as_str_val(m.get("path"))) {
                    parts.push(format!("path={}", path));
                }
                if bool_of(opts.and_then(|m| m.get("tls"))) {
                    parts.push("tls".to_string());
                }
                o.insert("plugin_opts".to_string(), Value::String(parts.join(";")));
            }
        }
        "trojan" => {
            o.insert("password".to_string(), Value::String(required("password")?));
            o.insert("tls".to_string(), build_tls(p));
            if let Some(transport) = build_transport(p)? {
                o.insert("transport".to_string(), transport);
            }
        }
        "vless" => {
            o.insert("uuid".to_string(), Value::String(required("uuid")?));
            o.insert(
                "packet_encoding".to_string(),
                Value::String("xudp".to_string()),
            );
            if as_str_val(p.get("network")).as_deref() != Some("ws") {
                if let Some(flow) = as_str_val(p.get("flow")) {
                    o.insert("flow".to_string(), Value::String(flow));
                }
            }
            if bool_of(p.get("tls"))
                || p.get("reality-opts").is_some()
                || as_str_val(p.get("servername")).is_some()
                || as_str_val(p.get("sni")).is_some()
            {
                o.insert("tls".to_string(), build_tls(p));
            }
            if let Some(transport) = build_transport(p)? {
                o.insert("transport".to_string(), transport);
            }
        }
        "hysteria2" => {
            if let Some(password) =
                as_str_val(p.get("password")).or_else(|| as_str_val(p.get("auth")))
            {
                o.insert("password".to_string(), Value::String(password));
            }
            if let Some(up) = rate_mbps(p.get("up")) {
                o.insert("up_mbps".to_string(), Value::from(up));
            }
            if let Some(down) = rate_mbps(p.get("down")) {
                o.insert("down_mbps".to_string(), Value::from(down));
            }
            if let Some(obfs) = p.get("obfs").filter(|v| !v.is_null()) {
                let mut obfs_obj = Map::new();
                put_opt(
                    &mut obfs_obj,
                    "type",
                    as_str_val(Some(obfs)).map(Value::String),
                );
                put_opt(
                    &mut obfs_obj,
                    "password",
                    as_str_val(p.get("obfs-password")).map(Value::String),
                );
                o.insert("obfs".to_string(), Value::Object(obfs_obj));
            }
            o.insert("tls".to_string(), build_tls(p));
        }
        "tuic" => {
            if let Some(uuid) = as_str_val(p.get("uuid")) {
                o.insert("uuid".to_string(), Value::String(uuid));
            }
            if let Some(password) = as_str_val(p.get("password")) {
                o.insert("password".to_string(), Value::String(password));
            }
            if let Some(controller) = as_str_val(p.get("congestion-controller")) {
                o.insert("congestion_control".to_string(), Value::String(controller));
            }
            if let Some(mode) = as_str_val(p.get("udp-relay-mode")) {
                o.insert("udp_relay_mode".to_string(), Value::String(mode));
            }
            o.insert("tls".to_string(), build_tls(p));
        }
        "hysteria" => {
            if let Some(auth) = as_str_val(p.get("auth-str"))
                .or_else(|| as_str_val(p.get("auth_str")))
                .or_else(|| as_str_val(p.get("auth-straight")))
            {
                o.insert("auth_str".to_string(), Value::String(auth));
            }
            if let Some(up) = rate_mbps(p.get("up")) {
                o.insert("up_mbps".to_string(), Value::from(up));
            }
            if let Some(down) = rate_mbps(p.get("down")) {
                o.insert("down_mbps".to_string(), Value::from(down));
            }
            if let Some(obfs) = as_str_val(p.get("obfs")) {
                o.insert("obfs".to_string(), Value::String(obfs));
            }
            o.insert("tls".to_string(), build_tls(p));
        }
        "socks5" => {
            if let Some(username) = as_str_val(p.get("username")) {
                o.insert("username".to_string(), Value::String(username));
            }
            if let Some(password) = as_str_val(p.get("password")) {
                o.insert("password".to_string(), Value::String(password));
            }
        }
        "ssh" => {
            if let Some(user) = as_str_val(p.get("username")) {
                o.insert("user".to_string(), Value::String(user));
            }
            if let Some(password) = as_str_val(p.get("password")) {
                o.insert("password".to_string(), Value::String(password));
            }
            if let Some(key) = as_str_val(p.get("private-key")) {
                if key.contains("PRIVATE KEY") {
                    o.insert("private_key".to_string(), Value::String(key));
                } else {
                    o.insert("private_key_path".to_string(), Value::String(key));
                }
            }
            if let Some(passphrase) = as_str_val(p.get("private-key-passphrase")) {
                o.insert("private_key_passphrase".to_string(), Value::String(passphrase));
            }
            if let Some(value) = p.get("host-key").filter(|value| !value.is_null()) {
                o.insert("host_key".to_string(), value.clone());
            }
            if let Some(value) = p.get("host-key-algorithms").filter(|value| !value.is_null()) {
                o.insert("host_key_algorithms".to_string(), value.clone());
            }
            if let Some(version) = as_str_val(p.get("client-version")) {
                o.insert("client_version".to_string(), Value::String(version));
            }
        }
        "http" => {
            if let Some(username) = as_str_val(p.get("username")) {
                o.insert("username".to_string(), Value::String(username));
            }
            if let Some(password) = as_str_val(p.get("password")) {
                o.insert("password".to_string(), Value::String(password));
            }
            if bool_of(p.get("tls")) {
                o.insert("tls".to_string(), build_tls(p));
            }
        }
        "anytls" => {
            o.insert("password".to_string(), Value::String(required("password")?));
            o.insert("tls".to_string(), build_tls(p));
        }
        other => return Err(format!("unsupported proxy type: {}", other)),
    }
    Ok(Value::Object(o))
}

fn build_tls(p: &Map<String, Value>) -> Value {
    let sni = as_str_val(p.get("servername"))
        .or_else(|| as_str_val(p.get("sni")))
        .or_else(|| as_str_val(p.get("server")));
    let mut tls = Map::new();
    tls.insert("enabled".to_string(), Value::Bool(true));
    put_opt(&mut tls, "server_name", sni.map(Value::String));
    if bool_of(p.get("skip-cert-verify")) {
        tls.insert("insecure".to_string(), Value::Bool(true));
    }
    if let Some(Value::Array(list)) = p.get("alpn") {
        let mut alpn = Vec::new();
        for item in list {
            if let Some(value) = as_str_val(Some(item)) {
                alpn.push(Value::String(value));
            }
        }
        tls.insert("alpn".to_string(), Value::Array(alpn));
    }
    if let Some(fingerprint) = as_str_val(p.get("client-fingerprint")) {
        tls.insert(
            "utls".to_string(),
            json!({"enabled": true, "fingerprint": fingerprint}),
        );
    }
    if let Some(reality) = as_map(p.get("reality-opts")) {
        let mut r = Map::new();
        r.insert("enabled".to_string(), Value::Bool(true));
        put_opt(
            &mut r,
            "public_key",
            as_str_val(reality.get("public-key")).map(Value::String),
        );
        if let Some(short_id) = as_str_val(reality.get("short-id")) {
            r.insert("short_id".to_string(), Value::String(short_id));
        }
        tls.insert("reality".to_string(), Value::Object(r));
    }
    Value::Object(tls)
}

fn build_transport(p: &Map<String, Value>) -> Result<Option<Value>, String> {
    let network = as_str_val(p.get("network"));
    let Some(network) = network else {
        return Ok(None);
    };
    if network == "tcp" {
        return Ok(None);
    }
    let mut t = Map::new();
    match network.as_str() {
        "ws" => {
            let opts = as_map(p.get("ws-opts"));
            t.insert("type".to_string(), Value::String("ws".to_string()));
            t.insert(
                "path".to_string(),
                Value::String(
                    opts.and_then(|m| as_str_val(m.get("path")))
                        .unwrap_or_else(|| "/".to_string()),
                ),
            );
            if let Some(headers) = opts
                .and_then(|m| m.get("headers"))
                .filter(|v| !v.is_null())
            {
                let map = as_map(Some(headers)).ok_or_else(|| "expected map".to_string())?;
                t.insert("headers".to_string(), headers_to_json(map));
            }
            if let Some(value) = opts
                .and_then(|m| m.get("max-early-data"))
                .filter(|v| !v.is_null())
            {
                t.insert(
                    "max_early_data".to_string(),
                    Value::from(int_of(Some(value))),
                );
            }
            if let Some(name) = opts
                .and_then(|m| m.get("early-data-header-name"))
                .filter(|v| !v.is_null())
            {
                put_opt(
                    &mut t,
                    "early_data_header_name",
                    as_str_val(Some(name)).map(Value::String),
                );
            }
        }
        "grpc" => {
            t.insert("type".to_string(), Value::String("grpc".to_string()));
            let service = as_map(p.get("grpc-opts"))
                .and_then(|m| as_str_val(m.get("grpc-service-name")))
                .unwrap_or_default();
            t.insert("service_name".to_string(), Value::String(service));
        }
        "h2" | "http" => {
            let opts = as_map(p.get("h2-opts"));
            t.insert("type".to_string(), Value::String("http".to_string()));
            t.insert(
                "path".to_string(),
                Value::String(
                    opts.and_then(|m| as_str_val(m.get("path")))
                        .unwrap_or_else(|| "/".to_string()),
                ),
            );
            if let Some(Value::Array(hosts)) = opts.and_then(|m| m.get("host")) {
                let list: Vec<Value> = hosts
                    .iter()
                    .filter_map(|host| as_str_val(Some(host)).map(Value::String))
                    .collect();
                t.insert("host".to_string(), Value::Array(list));
            }
        }
        "httpupgrade" => {
            let opts = as_map(p.get("httpupgrade-opts"));
            t.insert(
                "type".to_string(),
                Value::String("httpupgrade".to_string()),
            );
            t.insert(
                "path".to_string(),
                Value::String(
                    opts.and_then(|m| as_str_val(m.get("path")))
                        .unwrap_or_else(|| "/".to_string()),
                ),
            );
            if let Some(host) = opts.and_then(|m| as_str_val(m.get("host"))) {
                t.insert("host".to_string(), Value::String(host));
            }
            if let Some(headers) = opts
                .and_then(|m| m.get("headers"))
                .filter(|v| !v.is_null())
            {
                let map = as_map(Some(headers)).ok_or_else(|| "expected map".to_string())?;
                t.insert("headers".to_string(), headers_to_json(map));
            }
        }
        other => return Err(format!("unsupported network: {}", other)),
    }
    Ok(Some(Value::Object(t)))
}

fn build_group(g: &Map<String, Value>, alias: &HashMap<String, String>) -> Result<Value, String> {
    let group_type = as_str_val(g.get("type"));
    let mut refs = Vec::new();
    for item in obj_list(g.get("proxies")) {
        refs.push(
            as_str_val(Some(item))
                .map(|name| Value::String(remap(alias, &name)))
                .unwrap_or(Value::Null),
        );
    }
    let mut o = Map::new();
    put_opt(&mut o, "tag", as_str_val(g.get("name")).map(Value::String));
    o.insert("outbounds".to_string(), Value::Array(refs));
    if group_type.as_deref() == Some("url-test") || group_type.as_deref() == Some("fallback") {
        o.insert("type".to_string(), Value::String("urltest".to_string()));
        o.insert(
            "url".to_string(),
            Value::String(
                as_str_val(g.get("url"))
                    .unwrap_or_else(|| "https://www.gstatic.com/generate_204".to_string()),
            ),
        );
        let interval = if g.get("interval").map(|v| !v.is_null()).unwrap_or(false) {
            int_of(g.get("interval"))
        } else {
            300
        };
        o.insert(
            "interval".to_string(),
            Value::String(format!("{}s", interval)),
        );
    } else {
        o.insert("type".to_string(), Value::String("selector".to_string()));
    }
    Ok(Value::Object(o))
}

fn group_defaults(
    groups: &[&Map<String, Value>],
    alias: &HashMap<String, String>,
) -> HashMap<String, Option<String>> {
    let mut defaults = HashMap::new();
    for group in groups {
        if let Some(name) = as_str_val(group.get("name")) {
            let mut seen = HashSet::new();
            let resolved = resolve_default(Some(&name), groups, alias, &mut seen);
            defaults.insert(name, resolved);
        }
    }
    defaults
}

fn resolve_default(
    tag: Option<&str>,
    groups: &[&Map<String, Value>],
    alias: &HashMap<String, String>,
    seen: &mut HashSet<String>,
) -> Option<String> {
    let tag = tag?;
    if tag == DIRECT || tag == REJECT {
        return Some(tag.to_string());
    }
    if !seen.insert(tag.to_string()) {
        return None;
    }
    for group in groups {
        if as_str_val(group.get("name")).as_deref() == Some(tag) {
            let refs = obj_list(group.get("proxies"));
            if refs.is_empty() {
                return None;
            }
            let first = as_str_val(Some(refs[0])).map(|name| remap(alias, &name));
            return resolve_default(first.as_deref(), groups, alias, seen);
        }
    }
    None
}

struct RuleResult {
    route: Vec<Value>,
    dns_direct: Vec<(String, Vec<Value>)>,
    dns_reject: Vec<(String, Vec<Value>)>,
    final_out: String,
}

fn merge_dns(bucket: &mut Vec<(String, Vec<Value>)>, key: &str, values: &[Value]) {
    if !DOMAIN_FIELDS.contains(&key) {
        return;
    }
    if let Some((_, existing)) = bucket.iter_mut().find(|(name, _)| name == key) {
        for value in values {
            if !existing.contains(value) {
                existing.push(value.clone());
            }
        }
        return;
    }
    let mut merged = Vec::new();
    for value in values {
        if !merged.contains(value) {
            merged.push(value.clone());
        }
    }
    bucket.push((key.to_string(), merged));
}

fn typed_key(value: &Value) -> String {
    match value {
        Value::String(text) => format!("s:{}", text),
        Value::Number(number) => format!("i:{}", number),
        other => format!("v:{}", other),
    }
}

struct RuleState<'a> {
    result: RuleResult,
    key: Option<String>,
    values: Vec<Value>,
    seen: HashSet<String>,
    action: String,
    target: Option<String>,
    pending: bool,
    group_defaults: &'a HashMap<String, Option<String>>,
}

impl RuleState<'_> {
    fn flush(&mut self) {
        if !self.pending {
            return;
        }
        let key = match self.key.clone() {
            Some(key) => key,
            None => {
                self.pending = false;
                return;
            }
        };
        let values = std::mem::take(&mut self.values);
        let mut rule = Map::new();
        rule.insert(key.clone(), Value::Array(values.clone()));
        if self.action == "reject" {
            rule.insert("action".to_string(), Value::String("reject".to_string()));
            merge_dns(&mut self.result.dns_reject, &key, &values);
        } else {
            put_opt(
                &mut rule,
                "outbound",
                self.target.clone().map(Value::String),
            );
            let mut resolved = self.target.clone();
            if resolved.as_deref() != Some(DIRECT) && resolved.as_deref() != Some(REJECT) {
                resolved = resolved.and_then(|name| self.group_defaults.get(&name).cloned().flatten());
            }
            if resolved.as_deref() == Some(DIRECT) {
                merge_dns(&mut self.result.dns_direct, &key, &values);
            }
        }
        self.result.route.push(Value::Object(rule));
        self.pending = false;
        self.values = Vec::new();
        self.seen.clear();
    }
}

fn convert_rules(
    rules: &[String],
    group_defaults: &HashMap<String, Option<String>>,
    alias: &HashMap<String, String>,
    china: &[String],
) -> RuleResult {
    let mut state = RuleState {
        result: RuleResult {
            route: Vec::new(),
            dns_direct: Vec::new(),
            dns_reject: Vec::new(),
            final_out: DIRECT.to_string(),
        },
        key: None,
        values: Vec::new(),
        seen: HashSet::new(),
        action: "route".to_string(),
        target: None,
        pending: false,
        group_defaults,
    };

    for raw in rules {
        let parts: Vec<&str> = raw.split(',').collect();
        let rule_type = parts[0].trim();
        if rule_type == "MATCH" {
            state.flush();
            if parts.len() > 1 {
                state.result.final_out = remap(alias, parts[1].trim());
            }
            break;
        }
        if rule_type == "GEOIP" {
            state.flush();
            if parts.len() >= 3
                && parts[1].trim().eq_ignore_ascii_case("CN")
                && !china.is_empty()
            {
                state.result.route.push(json!({
                    "rule_set": "cn",
                    "outbound": DIRECT,
                }));
            }
            continue;
        }
        let mapped = match RULE_TYPES.iter().find(|entry| entry.0 == rule_type) {
            Some(entry) => entry.1,
            None => {
                state.flush();
                continue;
            }
        };
        let value = parts.get(1).map(|part| part.trim()).unwrap_or("");
        let rule_target_raw = parts.get(2).map(|part| part.trim()).unwrap_or(DIRECT);
        let rule_target = remap(alias, rule_target_raw);
        let typed = if mapped == "port" || mapped == "source_port" {
            Value::from(value.trim().parse::<i32>().unwrap_or(0))
        } else {
            Value::String(value.to_string())
        };
        let rule_action = if rule_target == REJECT {
            "reject"
        } else {
            "route"
        };
        let same = state.pending
            && state.key.as_deref() == Some(mapped)
            && state.action == rule_action
            && (rule_action == "reject" || state.target.as_deref() == Some(rule_target.as_str()));
        if same {
            if state.seen.insert(typed_key(&typed)) {
                state.values.push(typed);
            }
        } else {
            state.flush();
            state.key = Some(mapped.to_string());
            state.values = vec![typed.clone()];
            state.seen = HashSet::from([typed_key(&typed)]);
            state.action = rule_action.to_string();
            state.target = if rule_action == "reject" {
                None
            } else {
                Some(rule_target.clone())
            };
            state.pending = true;
        }
    }
    state.flush();
    state.result
}

fn build_dns_rules(result: &RuleResult) -> Vec<Value> {
    let mut rules = Vec::new();
    if !result.dns_reject.is_empty() {
        let mut rule = Map::new();
        for (key, values) in &result.dns_reject {
            rule.insert(key.clone(), Value::Array(values.clone()));
        }
        rule.insert("action".to_string(), Value::String("reject".to_string()));
        rules.push(Value::Object(rule));
    }
    if !result.dns_direct.is_empty() {
        let mut rule = Map::new();
        for (key, values) in &result.dns_direct {
            rule.insert(key.clone(), Value::Array(values.clone()));
        }
        rule.insert("action".to_string(), Value::String("route".to_string()));
        rule.insert("server".to_string(), Value::String("local".to_string()));
        rules.push(Value::Object(rule));
    }
    rules
}

fn assemble_config(
    groups: &[&Map<String, Value>],
    outbounds: Vec<Value>,
    endpoints: Vec<Value>,
    result: &RuleResult,
    china: &[String],
    port: u16,
) -> Value {
    let main_group = if groups.is_empty() {
        Some(DIRECT.to_string())
    } else {
        as_str_val(groups[0].get("name"))
    };

    let mut local = Map::new();
    local.insert("type".to_string(), Value::String("udp".to_string()));
    local.insert("tag".to_string(), Value::String("local".to_string()));
    local.insert("server".to_string(), Value::String("223.5.5.5".to_string()));

    let mut remote = Map::new();
    remote.insert("type".to_string(), Value::String("https".to_string()));
    remote.insert("tag".to_string(), Value::String("remote".to_string()));
    remote.insert("server".to_string(), Value::String("8.8.8.8".to_string()));
    if let Some(group) = &main_group {
        remote.insert("detour".to_string(), Value::String(group.clone()));
    }

    let dns = json!({
        "servers": [Value::Object(local), Value::Object(remote)],
        "rules": build_dns_rules(result),
        "final": "remote",
        "strategy": "prefer_ipv4",
    });

    let tun = json!({
        "type": "tun",
        "tag": "tun-in",
        "address": ["172.19.0.1/30"],
        "auto_route": true,
        "strict_route": true,
    });

    let mut route_rules: Vec<Value> = vec![
        json!({"action": "sniff"}),
        json!({"protocol": "dns", "action": "hijack-dns"}),
        json!({"ip_cidr": LAN_CIDRS.to_vec(), "outbound": DIRECT}),
    ];
    route_rules.extend(result.route.iter().cloned());

    let mut route = json!({
        "rules": route_rules,
        "final": &result.final_out,
        "auto_detect_interface": true,
        "override_android_vpn": true,
        "default_domain_resolver": {"server": "local"},
    });
    if !china.is_empty() {
        route["rule_set"] = json!([{
            "type": "remote",
            "tag": "cn",
            "format": "source",
            "url": format!("http://127.0.0.1:{}/cn.json", port),
            "http_client": "direct",
        }]);
        route["default_http_client"] = json!("direct");
    }

    let mut config = json!({
        "log": {"level": "warn", "timestamp": true},
        "dns": dns,
        "inbounds": [tun],
        "outbounds": outbounds,
        "route": route,
        "experimental": {"cache_file": {"enabled": true}},
    });
    if !china.is_empty() {
        config["http_clients"] = json!([{"tag": "direct", "detour": DIRECT}]);
    }
    if !endpoints.is_empty() {
        config["endpoints"] = Value::Array(endpoints);
    }
    config
}

fn as_str_val(value: Option<&Value>) -> Option<String> {
    match value {
        None | Some(Value::Null) => None,
        Some(Value::String(text)) => Some(text.clone()),
        Some(Value::Bool(flag)) => Some(flag.to_string()),
        Some(Value::Number(number)) => Some(number.to_string()),
        Some(other) => Some(other.to_string()),
    }
}

fn rate_mbps(value: Option<&Value>) -> Option<i32> {
    let text = as_str_val(value)?;
    let trimmed = text.trim();
    if trimmed.is_empty() {
        return None;
    }
    if let Ok(number) = trimmed.parse::<i32>() {
        return Some(number);
    }
    let mut parts = trimmed.split_whitespace();
    let number = parts.next()?.parse::<f64>().ok()?;
    let unit = parts.next().unwrap_or("Mbps");
    let lower = unit.to_ascii_lowercase();
    let bits = if unit.contains('B') { 8.0 } else { 1.0 };
    let scale = if lower.starts_with('k') {
        1.0 / 1000.0
    } else if lower.starts_with('g') {
        1000.0
    } else if lower.starts_with('t') {
        1_000_000.0
    } else {
        1.0
    };
    let mbps = (number * scale * bits).round() as i32;
    Some(mbps.max(1))
}

fn int_of_opt(value: Option<&Value>) -> Option<i32> {
    match value {
        Some(Value::Number(number)) => number
            .as_i64()
            .map(|v| v as i32)
            .or_else(|| number.as_f64().map(|v| v as i32)),
        Some(Value::String(text)) => text.trim().parse::<i32>().ok(),
        _ => None,
    }
}

fn int_of(value: Option<&Value>) -> i32 {
    match value {
        Some(Value::Number(number)) => number
            .as_i64()
            .map(|v| v as i32)
            .or_else(|| number.as_f64().map(|v| v as i32))
            .unwrap_or(0),
        Some(Value::String(text)) => text.trim().parse::<i32>().unwrap_or(0),
        _ => 0,
    }
}

fn bool_of(value: Option<&Value>) -> bool {
    match value {
        Some(Value::Bool(flag)) => *flag,
        Some(Value::String(text)) => text.eq_ignore_ascii_case("true"),
        Some(Value::Null) | None => false,
        Some(other) => other.to_string().eq_ignore_ascii_case("true"),
    }
}

fn as_map(value: Option<&Value>) -> Option<&Map<String, Value>> {
    value.and_then(|item| item.as_object())
}

fn obj_list(value: Option<&Value>) -> Vec<&Value> {
    match value {
        Some(Value::Array(items)) => items.iter().filter(|item| !item.is_null()).collect(),
        _ => Vec::new(),
    }
}

fn map_list(value: Option<&Value>) -> Result<Vec<&Map<String, Value>>, String> {
    let mut out = Vec::new();
    if let Some(Value::Array(items)) = value {
        for item in items {
            if item.is_null() {
                continue;
            }
            match item.as_object() {
                Some(map) => out.push(map),
                None => return Err("expected map".to_string()),
            }
        }
    }
    Ok(out)
}

fn string_list(value: Option<&Value>) -> Vec<String> {
    let mut out = Vec::new();
    if let Some(Value::Array(items)) = value {
        for item in items {
            if item.is_null() {
                continue;
            }
            if let Some(text) = as_str_val(Some(item)) {
                out.push(text);
            }
        }
    }
    out
}

fn headers_to_json(headers: &Map<String, Value>) -> Value {
    let mut out = Map::new();
    for (key, value) in headers {
        out.insert(key.clone(), value.clone());
    }
    Value::Object(out)
}

fn put_opt(map: &mut Map<String, Value>, key: &str, value: Option<Value>) {
    if let Some(value) = value {
        map.insert(key.to_string(), value);
    }
}


#[cfg(test)]
mod tests {
    use super::*;

    const SAMPLE: &str = r#"
proxies:
  - name: vmess-ws
    type: vmess
    server: example.com
    port: 443
    uuid: 11111111-1111-1111-1111-111111111111
    alterId: 0
    cipher: auto
    tls: true
    network: ws
    ws-opts:
      path: /ws
      headers:
        Host: example.com
  - name: ss-node
    type: ss
    server: 1.2.3.4
    port: 8388
    cipher: aes-256-gcm
    password: secret
  - name: vless-node
    type: vless
    server: 5.6.7.8
    port: 443
    uuid: 22222222-2222-2222-2222-222222222222
    network: grpc
    grpc-opts:
      grpc-service-name: svc
    reality-opts:
      public-key: pubkey
      short-id: abcd
    client-fingerprint: chrome
    servername: www.example.com
proxy-groups:
  - name: Proxy
    type: select
    proxies:
      - vmess-ws
      - ss-node
      - vless-node
      - DIRECT
  - name: Auto
    type: url-test
    url: http://www.gstatic.com/generate_204
    interval: 300
    proxies:
      - vmess-ws
      - ss-node
rules:
  - DOMAIN-SUFFIX,example.com,Proxy
  - DOMAIN-SUFFIX,ads.example.com,REJECT
  - DOMAIN-KEYWORD,google,Proxy
  - DOMAIN-SUFFIX,local.test,DIRECT
  - IP-CIDR,10.0.0.0/8,DIRECT
  - GEOIP,CN,DIRECT
  - MATCH,Auto
"#;

    #[test]
    fn converts_core_config() {
        let china = vec!["1.0.0.0/8".to_string()];
        let output = convert_yaml_with(SAMPLE, &china, 9615).expect("convert");
        let config: Value = serde_json::from_str(&output).expect("json");
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        let tags: Vec<&str> = outbounds
            .iter()
            .map(|item| item["tag"].as_str().expect("tag"))
            .collect();
        for tag in [
            "vmess-ws", "ss-node", "vless-node", "Proxy", "Auto", "DIRECT", "REJECT",
        ] {
            assert!(tags.contains(&tag), "missing tag {}", tag);
        }
        let direct = outbounds
            .iter()
            .find(|item| item["tag"] == "DIRECT")
            .expect("direct");
        assert_eq!(direct["connect_timeout"], "5s");
        let vmess = outbounds
            .iter()
            .find(|item| item["tag"] == "vmess-ws")
            .expect("vmess");
        assert_eq!(vmess["type"], "vmess");
        assert_eq!(vmess["security"], "auto");
        assert_eq!(vmess["transport"]["path"], "/ws");
        assert_eq!(vmess["transport"]["headers"]["Host"], "example.com");
        assert_eq!(vmess["tls"]["server_name"], "example.com");
        let ss = outbounds
            .iter()
            .find(|item| item["tag"] == "ss-node")
            .expect("ss");
        assert_eq!(ss["type"], "shadowsocks");
        assert_eq!(ss["method"], "aes-256-gcm");
        let vless = outbounds
            .iter()
            .find(|item| item["tag"] == "vless-node")
            .expect("vless");
        assert_eq!(vless["type"], "vless");
        assert_eq!(vless["transport"]["service_name"], "svc");
        assert_eq!(vless["tls"]["utls"]["fingerprint"], "chrome");
        assert_eq!(vless["tls"]["reality"]["public_key"], "pubkey");
        let auto = outbounds
            .iter()
            .find(|item| item["tag"] == "Auto")
            .expect("auto");
        assert_eq!(auto["type"], "urltest");
        assert_eq!(auto["interval"], "300s");

        let route = &config["route"];
        assert_eq!(route["final"], "Auto");
        let rules = route["rules"].as_array().expect("rules");
        let reject = rules
            .iter()
            .find(|rule| rule["action"] == "reject")
            .expect("reject rule");
        assert!(reject["domain_suffix"]
            .as_array()
            .expect("suffix")
            .iter()
            .any(|value| value == "ads.example.com"));
        let china_rule = rules
            .iter()
            .find(|rule| rule["rule_set"] == "cn")
            .expect("china rule");
        assert_eq!(china_rule["outbound"], "DIRECT");
        let rule_set = config["route"]["rule_set"].as_array().expect("rule set");
        assert_eq!(rule_set[0]["url"], "http://127.0.0.1:9615/cn.json");
        let dns_rules = config["dns"]["rules"].as_array().expect("dns rules");
        assert!(dns_rules.iter().any(|rule| rule["action"] == "reject"));
        assert!(dns_rules
            .iter()
            .any(|rule| rule["action"] == "route" && rule["server"] == "local"));
    }

    #[test]
    fn converts_all_protocols_and_rules() {
        let yaml = r#"
proxies:
  - name: trojan-node
    type: trojan
    server: 1.1.1.1
    port: 443
    password: pw
    sni: example.com
  - name: hy-node
    type: hysteria
    server: 2.2.2.2
    port: 443
    auth-str: auth
    up: 100
    down: 200
    obfs: obfs
  - name: hy2-node
    type: hysteria2
    server: 3.3.3.3
    port: 443
    password: pw
    obfs: salamander
    obfs-password: obfs
    up: 1 Gbps
    down: 500 Mbps
  - name: tuic-node
    type: tuic
    server: 4.4.4.4
    port: 443
    uuid: uuid-value
    password: pw
    congestion-controller: bbr
    udp-relay-mode: native
    alpn: [h3]
    skip-cert-verify: true
  - name: http-node
    type: http
    server: 5.5.5.5
    port: 8080
    username: user
    password: pw
    tls: true
  - name: anytls-node
    type: anytls
    server: 6.6.6.6
    port: 443
    password: pw
    sni: example.com
    skip-cert-verify: true
  - name: socks-node
    type: socks5
    server: 7.7.7.7
    port: 1080
    username: user
    password: pw
rules:
  - PROCESS-NAME,curl,DIRECT
  - PROCESS-PATH,/usr/bin/curl,REJECT
  - NETWORK,udp,DIRECT
  - SRC-PORT,1234,DIRECT
  - DST-PORT,443,REJECT
  - DOMAIN-REGEX,^ad\.example$,REJECT
  - MATCH,DIRECT
"#;
        let output = convert_yaml_with(yaml, &[], 9615).expect("convert");
        let config: Value = serde_json::from_str(&output).expect("json");
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        let find = |tag: &str| {
            outbounds
                .iter()
                .find(|item| item["tag"] == tag)
                .expect("outbound")
        };
        let trojan = find("trojan-node");
        assert_eq!(trojan["type"], "trojan");
        assert_eq!(trojan["tls"]["server_name"], "example.com");
        let hy = find("hy-node");
        assert_eq!(hy["type"], "hysteria");
        assert_eq!(hy["auth_str"], "auth");
        assert_eq!(hy["up_mbps"], 100);
        assert_eq!(hy["down_mbps"], 200);
        assert_eq!(hy["obfs"], "obfs");
        let hy2 = find("hy2-node");
        assert_eq!(hy2["type"], "hysteria2");
        assert_eq!(hy2["obfs"]["type"], "salamander");
        assert_eq!(hy2["obfs"]["password"], "obfs");
        assert_eq!(hy2["up_mbps"], 1000);
        assert_eq!(hy2["down_mbps"], 500);
        let tuic = find("tuic-node");
        assert_eq!(tuic["type"], "tuic");
        assert_eq!(tuic["congestion_control"], "bbr");
        assert_eq!(tuic["udp_relay_mode"], "native");
        assert_eq!(tuic["tls"]["alpn"][0], "h3");
        assert_eq!(tuic["tls"]["insecure"], true);
        let http = find("http-node");
        assert_eq!(http["type"], "http");
        assert_eq!(http["username"], "user");
        assert_eq!(http["tls"]["enabled"], true);
        let anytls = find("anytls-node");
        assert_eq!(anytls["type"], "anytls");
        assert_eq!(anytls["password"], "pw");
        assert_eq!(anytls["tls"]["insecure"], true);
        let socks = find("socks-node");
        assert_eq!(socks["type"], "socks");
        assert_eq!(socks["username"], "user");
        assert_eq!(socks["password"], "pw");

        let rules = config["route"]["rules"].as_array().expect("rules");
        assert!(rules.iter().any(|rule| rule["process_name"] == json!(["curl"]) && rule["outbound"] == "DIRECT"));
        assert!(rules.iter().any(|rule| rule["process_path"] == json!(["/usr/bin/curl"]) && rule["action"] == "reject"));
        assert!(rules.iter().any(|rule| rule["network"] == json!(["udp"]) && rule["outbound"] == "DIRECT"));
        assert!(rules.iter().any(|rule| rule["source_port"] == json!([1234]) && rule["outbound"] == "DIRECT"));
        assert!(rules.iter().any(|rule| rule["port"] == json!([443]) && rule["action"] == "reject"));
        assert!(rules.iter().any(|rule| rule["domain_regex"] == json!(["^ad\\.example$"]) && rule["action"] == "reject"));
        assert_eq!(config["route"]["final"], "DIRECT");
    }

    #[test]
    fn dedupes_duplicate_nodes() {
        let yaml = r#"
proxies:
  - name: a
    type: socks5
    server: 1.2.3.4
    port: 1080
  - name: a-copy
    type: socks5
    server: 1.2.3.4
    port: 1080
  - name: b
    type: socks5
    server: 5.6.7.8
    port: 1080
  - name: b
    type: socks5
    server: 9.9.9.9
    port: 1080
proxy-groups:
  - name: Proxy
    type: select
    proxies:
      - a-copy
      - b
      - DIRECT
rules:
  - MATCH,a-copy
"#;
        let output = convert_yaml_with(yaml, &[], 9615).expect("convert");
        let config: Value = serde_json::from_str(&output).expect("json");
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        let tags: Vec<&str> = outbounds
            .iter()
            .filter_map(|item| item["tag"].as_str())
            .collect();
        assert!(tags.contains(&"a"));
        assert!(!tags.contains(&"a-copy"));
        assert!(tags.contains(&"b"));
        let proxy = outbounds
            .iter()
            .find(|item| item["tag"] == "Proxy")
            .expect("proxy group");
        let refs: Vec<&str> = proxy["outbounds"]
            .as_array()
            .expect("refs")
            .iter()
            .filter_map(|value| value.as_str())
            .collect();
        assert!(refs.contains(&"a"));
        assert!(!refs.contains(&"a-copy"));
        assert_eq!(config["route"]["final"], "a");
        let b = outbounds
            .iter()
            .find(|item| item["tag"] == "b")
            .expect("b");
        assert_eq!(b["server"], "5.6.7.8");
    }

    #[test]
    fn rejects_unknown_group_reference() {
        let yaml = r#"
proxies:
  - name: node
    type: socks5
    server: 1.2.3.4
    port: 1080
proxy-groups:
  - name: Proxy
    type: select
    proxies:
      - missing
rules:
  - MATCH,Proxy
"#;
        let error = convert_yaml_with(yaml, &[], 9615).expect_err("should fail");
        assert!(error.contains("unknown group ref"));
    }

    #[test]
    fn rejects_unsupported_proxy_type() {
        let yaml = r#"
proxies:
  - name: node
    type: ssr
    server: 1.2.3.4
    port: 1080
rules:
  - MATCH,DIRECT
"#;
        let error = convert_yaml_with(yaml, &[], 9615).expect_err("should fail");
        assert!(error.contains("unsupported proxy type"));
    }

    #[test]
    fn converts_wireguard_endpoint() {
        let yaml = r#"
proxies:
  - name: wg-node
    type: wireguard
    server: 1.2.3.4
    port: 51820
    ip: 172.16.0.2
    ipv6: fd00::2
    private-key: priv
    public-key: pub
    preshared-key: psk
    reserved: [1, 2, 3]
    mtu: 1408
proxy-groups:
  - name: Proxy
    type: select
    proxies: [wg-node, DIRECT]
rules:
  - MATCH,Proxy
"#;
        let output = convert_yaml_with(yaml, &[], 9615).expect("convert");
        let config: Value = serde_json::from_str(&output).expect("json");
        let endpoints = config["endpoints"].as_array().expect("endpoints");
        assert_eq!(endpoints.len(), 1);
        let wg = &endpoints[0];
        assert_eq!(wg["type"], "wireguard");
        assert_eq!(wg["tag"], "wg-node");
        assert_eq!(wg["address"], json!(["172.16.0.2/32", "fd00::2/128"]));
        assert_eq!(wg["private_key"], "priv");
        assert_eq!(wg["mtu"], 1408);
        assert_eq!(wg["peers"][0]["address"], "1.2.3.4");
        assert_eq!(wg["peers"][0]["port"], 51820);
        assert_eq!(wg["peers"][0]["public_key"], "pub");
        assert_eq!(wg["peers"][0]["pre_shared_key"], "psk");
        assert_eq!(wg["peers"][0]["reserved"], json!([1, 2, 3]));
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        assert!(outbounds.iter().all(|item| item["tag"] != "wg-node"));
        let group = outbounds
            .iter()
            .find(|item| item["tag"] == "Proxy")
            .expect("group");
        assert!(group["outbounds"]
            .as_array()
            .expect("refs")
            .iter()
            .any(|item| item == "wg-node"));
        assert_eq!(config["route"]["final"], "Proxy");
    }

    #[test]
    fn converts_ssh_outbound() {
        let yaml = r#"
proxies:
  - name: ssh-node
    type: ssh
    server: 1.2.3.4
    port: 22
    username: root
    private-key: /root/.ssh/id_ed25519
    private-key-passphrase: secret
    host-key: [ssh-ed25519 AAAA]
    host-key-algorithms: [ssh-ed25519]
rules:
  - MATCH,ssh-node
"#;
        let output = convert_yaml_with(yaml, &[], 9615).expect("convert");
        let config: Value = serde_json::from_str(&output).expect("json");
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        let ssh = outbounds
            .iter()
            .find(|item| item["tag"] == "ssh-node")
            .expect("ssh");
        assert_eq!(ssh["type"], "ssh");
        assert_eq!(ssh["user"], "root");
        assert_eq!(ssh["private_key_path"], "/root/.ssh/id_ed25519");
        assert_eq!(ssh["private_key_passphrase"], "secret");
        assert_eq!(ssh["host_key"], json!(["ssh-ed25519 AAAA"]));
        assert_eq!(ssh["host_key_algorithms"], json!(["ssh-ed25519"]));
    }

    #[test]
    fn converts_base64_uri_subscription() {
        use base64::engine::general_purpose::STANDARD;
        use base64::Engine;
        let vmess_json = json!({
            "v": "2",
            "ps": "vmess-node",
            "add": "2.2.2.2",
            "port": "443",
            "id": "11111111-1111-1111-1111-111111111111",
            "aid": "0",
            "scy": "auto",
            "net": "ws",
            "type": "none",
            "host": "example.com",
            "path": "/ws",
            "tls": "tls",
            "sni": "example.com"
        })
        .to_string();
        let vmess_link = format!("vmess://{}", STANDARD.encode(vmess_json.as_bytes()));
        let lines = vec![
            "ss://YWVzLTI1Ni1nY206c2VjcmV0@1.2.3.4:8388#ss-node".to_string(),
            "vless://11111111-1111-1111-1111-111111111111@5.6.7.8:443?security=reality&type=grpc&serviceName=svc&pbk=pub&sid=abcd&sni=example.com&fp=chrome#vless-node".to_string(),
            "trojan://pw@9.9.9.9:443?sni=example.com#trojan-node".to_string(),
            "hysteria2://pw@2.2.2.2:443?sni=example.com&obfs=salamander&obfs-password=obfs#hy2-node".to_string(),
            "hysteria://1.1.1.1:443?auth=token&peer=example.com&upmbps=100&downmbps=200&obfs=xplus#hy-node".to_string(),
            "tuic://11111111-1111-1111-1111-111111111111:pw@3.3.3.3:443?congestion_control=bbr&udp_relay_mode=native&alpn=h3#tuic-node".to_string(),
            "socks5://user:pass@4.4.4.4:1080#socks-node".to_string(),
            "http://user:pass@6.6.6.6:8080#http-node".to_string(),
            "anytls://pw@7.7.7.7:443?sni=example.com&insecure=1#anytls-node".to_string(),
            "ssh://user:pass@8.8.8.8:22#ssh-node".to_string(),
            vmess_link,
        ];
        let encoded = STANDARD.encode(lines.join("\n").as_bytes());
        let output = convert_subscription_with(&encoded, &[], 9615).expect("convert");
        let config: Value = serde_json::from_str(&output).expect("json");
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        let find = |tag: &str| {
            outbounds
                .iter()
                .find(|item| item["tag"] == tag)
                .expect("outbound")
        };
        assert_eq!(find("ss-node")["type"], "shadowsocks");
        let vless = find("vless-node");
        assert_eq!(vless["type"], "vless");
        assert_eq!(vless["tls"]["enabled"], true);
        assert_eq!(vless["tls"]["reality"]["public_key"], "pub");
        assert_eq!(vless["transport"]["type"], "grpc");
        assert_eq!(vless["transport"]["service_name"], "svc");
        assert_eq!(find("trojan-node")["type"], "trojan");
        let hy = find("hy-node");
        assert_eq!(hy["type"], "hysteria");
        assert_eq!(hy["auth_str"], "token");
        assert_eq!(hy["up_mbps"], 100);
        let hy2 = find("hy2-node");
        assert_eq!(hy2["type"], "hysteria2");
        assert_eq!(hy2["obfs"]["type"], "salamander");
        assert_eq!(find("tuic-node")["congestion_control"], "bbr");
        assert_eq!(find("socks-node")["type"], "socks");
        assert_eq!(find("http-node")["type"], "http");
        assert_eq!(find("anytls-node")["type"], "anytls");
        assert_eq!(find("ssh-node")["type"], "ssh");
        assert_eq!(find("ssh-node")["user"], "user");
        let vmess = find("vmess-node");
        assert_eq!(vmess["type"], "vmess");
        assert_eq!(vmess["transport"]["type"], "ws");
        assert_eq!(vmess["tls"]["enabled"], true);
        let group = find("Proxy");
        assert!(group["outbounds"]
            .as_array()
            .expect("refs")
            .iter()
            .any(|item| item == "ss-node"));
        assert_eq!(config["route"]["final"], "Proxy");
    }
}
