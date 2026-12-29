use jni::errors::ThrowRuntimeExAndDefault;
use jni::objects::{JObject, JString};
use jni::refs::Global;
use jni::sys::jstring;
use jni::{jni_sig, jni_str, EnvUnowned, JavaVM, JValue};
use serde_json::{json, Value};
use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};
use std::sync::{Mutex, OnceLock};

mod engine;
mod input;
mod model;
mod nodes;
mod output;
mod policy;
mod proxy;
mod route;
mod uri;
mod util;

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

pub(crate) fn log(message: &str) {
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
    subscription: JString<'caller>,
    port: jni::sys::jint,
) -> jstring {
    let mut result: jstring = std::ptr::null_mut();
    unowned_env
        .with_env(|env| -> jni::errors::Result<()> {
            let text = subscription.mutf8_chars(env)?.to_string();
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

#[no_mangle]
#[allow(non_snake_case)]
pub extern "system" fn Java_com_responseapi_singbridge_NativeCore_nativeConvertMany<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _this: JObject<'caller>,
    subscriptions: JString<'caller>,
    port: jni::sys::jint,
) -> jstring {
    let mut result: jstring = std::ptr::null_mut();
    unowned_env
        .with_env(|env| -> jni::errors::Result<()> {
            let payload = subscriptions.mutf8_chars(env)?.to_string();
            let values: Vec<String> = match serde_json::from_str(&payload) {
                Ok(values) => values,
                Err(error) => {
                    let _ = env.throw(format!("invalid subscription payload: {}", error));
                    return Ok(());
                }
            };
            let texts: Vec<&str> = values.iter().map(String::as_str).collect();
            match convert_subscriptions(&texts, port as u16) {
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
            let value = JString::from_str(env, rule_set())?;
            result = value.into_raw();
            Ok(())
        })
        .resolve::<ThrowRuntimeExAndDefault>();
    result
}

fn cache_key(texts: &[&str], china: &[String], port: u16) -> u64 {
    let mut hasher = DefaultHasher::new();
    texts.len().hash(&mut hasher);
    for text in texts {
        text.hash(&mut hasher);
    }
    china.hash(&mut hasher);
    port.hash(&mut hasher);
    hasher.finish()
}

pub fn convert_subscription(text: &str, port: u16) -> Result<String, String> {
    convert_subscriptions(&[text], port)
}

pub fn convert_subscriptions(texts: &[&str], port: u16) -> Result<String, String> {
    let china = CHINA_CIDRS.get().map(|list| list.as_slice()).unwrap_or(&[]);
    let key = cache_key(texts, china, port);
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
    let output = engine::convert_many(texts, china, port)?;
    if let Ok(mut guard) = CACHE.lock() {
        *guard = Some(CacheEntry {
            key,
            output: output.clone(),
        });
    }
    Ok(output)
}

pub fn rule_set() -> String {
    CN_RULESET_JSON.get().cloned().unwrap_or_default()
}

#[cfg(test)]
fn convert_subscription_with(text: &str, china: &[String], port: u16) -> Result<String, String> {
    engine::convert_many(&[text], china, port)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashSet;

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

    fn convert(text: &str, china: &[String]) -> Value {
        convert_at(text, china, 9615)
    }

    fn convert_at(text: &str, china: &[String], port: u16) -> Value {
        let output = convert_subscription_with(text, china, port).expect("convert");
        serde_json::from_str(&output).expect("json")
    }

    fn convert_many(texts: &[&str], china: &[String]) -> Value {
        let output = engine::convert_many(texts, china, 9615).expect("convert many");
        serde_json::from_str(&output).expect("json")
    }

    fn outbound<'a>(config: &'a Value, tag: &str) -> &'a Value {
        config["outbounds"]
            .as_array()
            .expect("outbounds")
            .iter()
            .find(|item| item["tag"] == tag)
            .expect("outbound")
    }

    fn outbound_tags(config: &Value) -> Vec<&str> {
        config["outbounds"]
            .as_array()
            .expect("outbounds")
            .iter()
            .filter_map(|item| item["tag"].as_str())
            .collect()
    }

    fn find_rule<'a>(config: &'a Value, field: &str, value: &str) -> &'a Value {
        config["route"]["rules"]
            .as_array()
            .expect("rules")
            .iter()
            .find(|rule| {
                rule.get(field)
                    .map(|item| match item {
                        Value::String(text) => text == value,
                        Value::Array(values) => values.iter().any(|entry| entry == value),
                        _ => false,
                    })
                    .unwrap_or(false)
            })
            .expect("rule")
    }

    fn assert_universal(config: &Value) {
        let outbounds = config["outbounds"].as_array().expect("outbounds");
        let mut seen = HashSet::new();
        for item in outbounds {
            let tag = item["tag"].as_str().expect("tag");
            assert!(seen.insert(tag.to_string()), "duplicate outbound tag {}", tag);
        }
        let groups: Vec<&Value> = outbounds
            .iter()
            .filter(|item| item["type"] == "selector" || item["type"] == "urltest")
            .collect();
        assert_eq!(groups.len(), 3, "expected three policy groups");
        let group_tags: HashSet<&str> = groups
            .iter()
            .filter_map(|group| group["tag"].as_str())
            .collect();
        assert_eq!(group_tags.len(), 3);
        for tag in ["节点选择", "自动选择", "手动选择"] {
            assert!(group_tags.contains(tag), "missing group {}", tag);
        }
        let main = outbound(config, "节点选择");
        assert_eq!(main["type"], "selector");
        assert_eq!(main["default"], "自动选择");
        let main_refs: Vec<&str> = main["outbounds"]
            .as_array()
            .expect("main refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        assert!(main_refs.contains(&"自动选择"));
        assert!(main_refs.contains(&"手动选择"));
        assert!(main_refs.contains(&"DIRECT"));
        let auto = outbound(config, "自动选择");
        assert_eq!(auto["type"], "urltest");
        let manual = outbound(config, "手动选择");
        assert_eq!(manual["type"], "selector");
        let auto_refs: HashSet<&str> = auto["outbounds"]
            .as_array()
            .expect("auto refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        let manual_refs: HashSet<&str> = manual["outbounds"]
            .as_array()
            .expect("manual refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        assert_eq!(auto_refs, manual_refs);
        for group in groups {
            let refs = group["outbounds"].as_array().expect("group refs");
            let mut unique = HashSet::new();
            for item in refs {
                let tag = item.as_str().expect("ref tag");
                assert!(unique.insert(tag), "duplicate group reference {}", tag);
            }
        }
        assert!(outbounds.iter().all(|item| item["type"] != "block"));
        assert!(outbounds.iter().all(|item| item["tag"] != "REJECT"));
        assert_http_clients(config);
        assert_eq!(config["route"]["final"], "节点选择");
    }

    fn assert_http_clients(config: &Value) {
        let rule_sets = config["route"].get("rule_set").and_then(|value| value.as_array());
        if let Some(rule_sets) = rule_sets {
            if !rule_sets.is_empty() {
                let clients = config["http_clients"].as_array().expect("http_clients");
                assert!(clients
                    .iter()
                    .any(|client| client["tag"] == "direct" && client["detour"] == "DIRECT"));
                assert_eq!(config["route"]["default_http_client"], "direct");
                for rule_set in rule_sets {
                    assert!(rule_set.get("download_detour").is_none());
                    if rule_set["type"] == "remote" {
                        assert_eq!(rule_set["http_client"], "direct");
                    }
                }
                return;
            }
        }
        assert!(config.get("http_clients").is_none());
        assert!(config["route"].get("default_http_client").is_none());
    }

    fn singbox_fixture() -> Value {
        json!({
            "inbounds": [{"type": "tun", "tag": "tun-in"}],
            "outbounds": [
                {"type": "socks", "tag": "node-a", "server": "1.1.1.1", "server_port": 1080},
                {"type": "socks", "tag": "node-b", "server": "2.2.2.2", "server_port": 1080},
                {"type": "selector", "tag": "🚀 节点选择", "outbounds": ["♻️ 自动选择", "🎯 全球直连", "node-a", "node-b"], "default": "♻️ 自动选择"},
                {"type": "urltest", "tag": "♻️ 自动选择", "outbounds": ["node-a", "node-b"], "url": "http://www.gstatic.com/generate_204"},
                {"type": "selector", "tag": "🎯 全球直连", "outbounds": ["DIRECT"]},
                {"type": "selector", "tag": "🛑 全球拦截", "outbounds": ["REJECT"]},
                {"type": "selector", "tag": "🍎 苹果服务", "outbounds": ["🎯 全球直连", "🚀 节点选择"]},
                {"type": "selector", "tag": "🌍 国外媒体", "outbounds": ["🚀 节点选择", "DIRECT"]},
                {"type": "selector", "tag": "👉 手动选择", "outbounds": ["node-a", "node-b"]},
                {"type": "direct", "tag": "自定义直连"},
                {"type": "block", "tag": "自定义拦截"},
                {"type": "direct", "tag": "DIRECT"},
                {"type": "block", "tag": "REJECT"}
            ],
            "route": {
                "final": "🚀 节点选择",
                "rules": [
                    {"action": "sniff"},
                    {"protocol": "dns", "action": "hijack-dns"},
                    {"inbound": "tun-in", "domain_suffix": ["inbound.test"], "outbound": "🚀 节点选择"},
                    {"domain_suffix": ["direct.test"], "outbound": "🎯 全球直连"},
                    {"domain_suffix": ["ads.test"], "outbound": "🛑 全球拦截"},
                    {"domain_suffix": ["apple.test"], "outbound": "🍎 苹果服务"},
                    {"domain_suffix": ["media.test"], "outbound": "🌍 国外媒体"},
                    {"domain_suffix": ["auto.test"], "outbound": "♻️ 自动选择"},
                    {"domain_suffix": ["manual.test"], "outbound": "👉 手动选择"},
                    {"domain_suffix": ["node.test"], "outbound": "node-b"},
                    {"domain_suffix": ["custom-direct.test"], "outbound": "自定义直连"},
                    {"domain_suffix": ["custom-block.test"], "outbound": "自定义拦截"},
                    {"rule_set": "cn", "outbound": "🚀 节点选择"}
                ],
                "rule_set": [
                    {"type": "remote", "tag": "cn", "format": "source", "url": "http://127.0.0.1:9615/cn.json", "http_client": "direct"},
                    {"type": "remote", "tag": "unused", "format": "source", "url": "https://example.com/unused.json", "download_detour": "🚀 节点选择"}
                ]
            },
            "http_clients": [{"tag": "direct", "detour": "DIRECT"}]
        })
    }

    #[test]
    fn converts_clash_config_to_universal_groups() {
        let china = vec!["1.0.0.0/8".to_string()];
        let config = convert(SAMPLE, &china);
        assert_universal(&config);
        let tags = outbound_tags(&config);
        for tag in [
            "vmess-ws",
            "ss-node",
            "vless-node",
            "节点选择",
            "自动选择",
            "手动选择",
            "DIRECT",
        ] {
            assert!(tags.contains(&tag), "missing tag {}", tag);
        }
        for tag in ["Proxy", "Auto", "REJECT"] {
            assert!(!tags.contains(&tag), "unexpected tag {}", tag);
        }
        let auto_refs: Vec<&str> = outbound(&config, "自动选择")["outbounds"]
            .as_array()
            .expect("auto refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        for tag in ["vmess-ws", "ss-node", "vless-node"] {
            assert!(auto_refs.contains(&tag), "auto missing {}", tag);
        }
        assert_eq!(
            outbound(&config, "自动选择")["url"],
            "http://www.gstatic.com/generate_204"
        );
        let vmess = outbound(&config, "vmess-ws");
        assert_eq!(vmess["type"], "vmess");
        assert_eq!(vmess["security"], "auto");
        assert_eq!(vmess["transport"]["path"], "/ws");
        assert_eq!(vmess["transport"]["headers"]["Host"], "example.com");
        assert_eq!(vmess["tls"]["server_name"], "example.com");
        let ss = outbound(&config, "ss-node");
        assert_eq!(ss["type"], "shadowsocks");
        assert_eq!(ss["method"], "aes-256-gcm");
        let vless = outbound(&config, "vless-node");
        assert_eq!(vless["type"], "vless");
        assert_eq!(vless["transport"]["service_name"], "svc");
        assert_eq!(vless["tls"]["utls"]["fingerprint"], "chrome");
        assert_eq!(vless["tls"]["reality"]["public_key"], "pubkey");

        let reject = find_rule(&config, "domain_suffix", "ads.example.com");
        assert_eq!(reject["action"], "reject");
        assert!(reject.get("outbound").is_none());
        let example = find_rule(&config, "domain_suffix", "example.com");
        assert_eq!(example["action"], "route");
        assert_eq!(example["outbound"], "节点选择");
        let local = find_rule(&config, "domain_suffix", "local.test");
        assert_eq!(local["outbound"], "DIRECT");
        let rules = config["route"]["rules"].as_array().expect("rules");
        let china_rule = rules
            .iter()
            .find(|rule| rule["rule_set"] == "cn")
            .expect("china rule");
        assert_eq!(china_rule["action"], "route");
        assert_eq!(china_rule["outbound"], "DIRECT");
        let rule_sets = config["route"]["rule_set"].as_array().expect("rule sets");
        assert_eq!(rule_sets.len(), 1);
        assert_eq!(rule_sets[0]["tag"], "cn");
        assert_eq!(rule_sets[0]["url"], "http://127.0.0.1:9615/cn.json");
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
  - name: reality-node
    type: vless
    server: 8.8.8.8
    port: 443
    uuid: 33333333-3333-3333-3333-333333333333
    reality-opts:
      public-key: pubkey
      short-id: abcd
      support-x25519mlkem768: true
    client-fingerprint: chrome
    servername: example.com
rules:
  - PROCESS-NAME,curl,DIRECT
  - PROCESS-PATH,/usr/bin/curl,REJECT
  - NETWORK,udp,DIRECT
  - SRC-PORT,1234,DIRECT
  - DST-PORT,443,REJECT
  - DOMAIN-REGEX,^ad\.example$,REJECT
  - MATCH,DIRECT
"#;
        let config = convert(yaml, &[]);
        assert_universal(&config);
        let trojan = outbound(&config, "trojan-node");
        assert_eq!(trojan["type"], "trojan");
        assert_eq!(trojan["tls"]["server_name"], "example.com");
        let hy = outbound(&config, "hy-node");
        assert_eq!(hy["type"], "hysteria");
        assert_eq!(hy["auth_str"], "auth");
        assert_eq!(hy["up_mbps"], 100);
        assert_eq!(hy["down_mbps"], 200);
        assert_eq!(hy["obfs"], "obfs");
        let hy2 = outbound(&config, "hy2-node");
        assert_eq!(hy2["type"], "hysteria2");
        assert_eq!(hy2["obfs"]["type"], "salamander");
        assert_eq!(hy2["obfs"]["password"], "obfs");
        assert_eq!(hy2["up_mbps"], 1000);
        assert_eq!(hy2["down_mbps"], 500);
        let tuic = outbound(&config, "tuic-node");
        assert_eq!(tuic["type"], "tuic");
        assert_eq!(tuic["congestion_control"], "bbr");
        assert_eq!(tuic["udp_relay_mode"], "native");
        assert_eq!(tuic["tls"]["alpn"][0], "h3");
        assert_eq!(tuic["tls"]["insecure"], true);
        let http = outbound(&config, "http-node");
        assert_eq!(http["type"], "http");
        assert_eq!(http["username"], "user");
        assert_eq!(http["tls"]["enabled"], true);
        let anytls = outbound(&config, "anytls-node");
        assert_eq!(anytls["type"], "anytls");
        assert_eq!(anytls["password"], "pw");
        assert_eq!(anytls["tls"]["insecure"], true);
        let socks = outbound(&config, "socks-node");
        assert_eq!(socks["type"], "socks");
        assert_eq!(socks["username"], "user");
        assert_eq!(socks["password"], "pw");
        let reality = outbound(&config, "reality-node");
        assert_eq!(reality["type"], "vless");
        assert_eq!(reality["tls"]["reality"]["enabled"], true);
        assert_eq!(
            reality["tls"]["curve_preferences"],
            json!(["X25519MLKEM768", "X25519", "P256", "P384", "P521"])
        );

        let rules = config["route"]["rules"].as_array().expect("rules");
        assert!(rules.iter().any(|rule| rule["process_name"] == json!(["curl"])
            && rule["outbound"] == "DIRECT"
            && rule["action"] == "route"));
        assert!(rules.iter().any(|rule| rule["process_path"] == json!(["/usr/bin/curl"])
            && rule["action"] == "reject"
            && rule.get("outbound").is_none()));
        assert!(rules.iter().any(|rule| rule["network"] == json!(["udp"])
            && rule["outbound"] == "DIRECT"));
        assert!(rules.iter().any(|rule| rule["source_port"] == json!([1234])
            && rule["outbound"] == "DIRECT"));
        assert!(rules.iter().any(|rule| rule["port"] == json!([443])
            && rule["action"] == "reject"));
        assert!(rules.iter().any(|rule| rule["domain_regex"] == json!(["^ad\\.example$"])
            && rule["action"] == "reject"));
        assert_eq!(
            outbound(&config, "自动选择")["url"],
            "http://www.gstatic.com/generate_204"
        );
        assert!(config["route"].get("rule_set").is_none());
    }

    #[test]
    fn keeps_named_nodes_and_dedupes_exact_duplicates() {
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
  - name: a
    type: socks5
    server: 1.2.3.4
    port: 1080
proxy-groups:
  - name: Proxy
    type: select
    proxies:
      - a-copy
      - b
      - DIRECT
rules:
  - DOMAIN,alias.test,a-copy
  - DOMAIN,duplicate.test,a
  - MATCH,a-copy
"#;
        let config = convert(yaml, &[]);
        assert_universal(&config);
        let tags = outbound_tags(&config);
        for tag in ["a", "a-copy", "b", "b-2"] {
            assert!(tags.contains(&tag), "missing tag {}", tag);
        }
        assert!(!tags.contains(&"a-2"));
        let alias_rule = find_rule(&config, "domain", "alias.test");
        assert_eq!(alias_rule["outbound"], "a-copy");
        let duplicate_rule = find_rule(&config, "domain", "duplicate.test");
        assert_eq!(duplicate_rule["outbound"], "a");
        assert_eq!(outbound(&config, "b")["server"], "5.6.7.8");
        assert_eq!(outbound(&config, "b-2")["server"], "9.9.9.9");
        let auto_refs: Vec<&str> = outbound(&config, "自动选择")["outbounds"]
            .as_array()
            .expect("auto refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        assert!(auto_refs.contains(&"b-2"));
        assert!(auto_refs.contains(&"a-copy"));
    }

    #[test]
    fn keeps_converting_with_unknown_group_member() {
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
  - DOMAIN-SUFFIX,example.com,Proxy
"#;
        let config = convert(yaml, &[]);
        assert_universal(&config);
        assert!(outbound_tags(&config).contains(&"node"));
        let rule = find_rule(&config, "domain_suffix", "example.com");
        assert_eq!(rule["outbound"], "节点选择");
    }

    #[test]
    fn skips_unsupported_proxy_types() {
        let unsupported = r#"
proxies:
  - name: node
    type: ssr
    server: 1.2.3.4
    port: 1080
rules:
  - MATCH,DIRECT
"#;
        let error = convert_subscription_with(unsupported, &[], 9615).expect_err("should fail");
        assert!(error.contains("no supported proxy nodes"));
        let mixed = r#"
proxies:
  - name: node
    type: ssr
    server: 1.2.3.4
    port: 1080
  - name: ok
    type: socks5
    server: 5.6.7.8
    port: 1080
rules:
  - MATCH,DIRECT
"#;
        let config = convert(mixed, &[]);
        assert_universal(&config);
        let tags = outbound_tags(&config);
        assert!(tags.contains(&"ok"));
        assert!(!tags.contains(&"node"));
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
        let config = convert(yaml, &[]);
        assert_universal(&config);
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
        assert!(outbound_tags(&config).iter().all(|tag| *tag != "wg-node"));
        let auto_refs: Vec<&str> = outbound(&config, "自动选择")["outbounds"]
            .as_array()
            .expect("auto refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        assert!(auto_refs.contains(&"wg-node"));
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
        let config = convert(yaml, &[]);
        assert_universal(&config);
        let ssh = outbound(&config, "ssh-node");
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
        let config = convert(&encoded, &[]);
        assert_universal(&config);
        assert_eq!(outbound(&config, "ss-node")["type"], "shadowsocks");
        let vless = outbound(&config, "vless-node");
        assert_eq!(vless["type"], "vless");
        assert_eq!(vless["tls"]["enabled"], true);
        assert_eq!(vless["tls"]["reality"]["public_key"], "pub");
        assert_eq!(vless["transport"]["type"], "grpc");
        assert_eq!(vless["transport"]["service_name"], "svc");
        assert_eq!(outbound(&config, "trojan-node")["type"], "trojan");
        let hy = outbound(&config, "hy-node");
        assert_eq!(hy["type"], "hysteria");
        assert_eq!(hy["auth_str"], "token");
        assert_eq!(hy["up_mbps"], 100);
        let hy2 = outbound(&config, "hy2-node");
        assert_eq!(hy2["type"], "hysteria2");
        assert_eq!(hy2["obfs"]["type"], "salamander");
        assert_eq!(outbound(&config, "tuic-node")["congestion_control"], "bbr");
        assert_eq!(outbound(&config, "socks-node")["type"], "socks");
        assert_eq!(outbound(&config, "http-node")["type"], "http");
        assert_eq!(outbound(&config, "anytls-node")["type"], "anytls");
        assert_eq!(outbound(&config, "ssh-node")["user"], "user");
        let vmess = outbound(&config, "vmess-node");
        assert_eq!(vmess["type"], "vmess");
        assert_eq!(vmess["transport"]["type"], "ws");
        assert_eq!(vmess["tls"]["enabled"], true);
        assert_eq!(
            outbound(&config, "自动选择")["url"],
            "http://www.gstatic.com/generate_204"
        );
        assert!(!outbound_tags(&config).contains(&"Proxy"));
    }

    #[test]
    fn converts_singbox_config() {
        let source = singbox_fixture().to_string();
        let config = convert_at(&source, &[], 9250);
        assert_universal(&config);
        let tags = outbound_tags(&config);
        for tag in ["node-a", "node-b"] {
            assert!(tags.contains(&tag));
        }
        for tag in [
            "🚀 节点选择",
            "♻️ 自动选择",
            "自定义直连",
            "自定义拦截",
            "REJECT",
        ] {
            assert!(!tags.contains(&tag), "unexpected tag {}", tag);
        }
        let inbound_rule = find_rule(&config, "domain_suffix", "inbound.test");
        assert_eq!(inbound_rule["action"], "route");
        assert_eq!(inbound_rule["outbound"], "节点选择");
        assert!(inbound_rule.get("inbound").is_none());
        assert_eq!(
            find_rule(&config, "domain_suffix", "direct.test")["outbound"],
            "DIRECT"
        );
        assert_eq!(
            find_rule(&config, "domain_suffix", "apple.test")["outbound"],
            "DIRECT"
        );
        assert_eq!(
            find_rule(&config, "domain_suffix", "media.test")["outbound"],
            "节点选择"
        );
        assert_eq!(
            find_rule(&config, "domain_suffix", "auto.test")["outbound"],
            "自动选择"
        );
        assert_eq!(
            find_rule(&config, "domain_suffix", "manual.test")["outbound"],
            "手动选择"
        );
        assert_eq!(
            find_rule(&config, "domain_suffix", "node.test")["outbound"],
            "node-b"
        );
        assert_eq!(
            find_rule(&config, "domain_suffix", "custom-direct.test")["outbound"],
            "DIRECT"
        );
        let ads = find_rule(&config, "domain_suffix", "ads.test");
        assert_eq!(ads["action"], "reject");
        assert!(ads.get("outbound").is_none());
        let custom_block = find_rule(&config, "domain_suffix", "custom-block.test");
        assert_eq!(custom_block["action"], "reject");
        let rules = config["route"]["rules"].as_array().expect("rules");
        let rule_set_rule = rules
            .iter()
            .find(|rule| rule["rule_set"] == "cn")
            .expect("rule set rule");
        assert_eq!(rule_set_rule["outbound"], "节点选择");
        assert!(rules.iter().any(|rule| rule["action"] == "sniff"));
        assert!(rules.iter().any(|rule| rule["action"] == "hijack-dns"));
        let rule_sets = config["route"]["rule_set"].as_array().expect("rule sets");
        assert_eq!(rule_sets.len(), 1);
        assert_eq!(rule_sets[0]["tag"], "cn");
        assert_eq!(rule_sets[0]["url"], "http://127.0.0.1:9250/cn.json");
        assert_eq!(rule_sets[0]["http_client"], "direct");
        assert!(rule_sets[0].get("download_detour").is_none());
        assert_eq!(
            outbound(&config, "自动选择")["url"],
            "http://www.gstatic.com/generate_204"
        );
        assert_eq!(config["inbounds"][0]["tag"], "tun-in");
    }

    #[test]
    fn base64_wrapped_singbox_json_is_extracted() {
        use base64::engine::general_purpose::STANDARD;
        use base64::Engine;
        let source = singbox_fixture().to_string();
        let encoded = STANDARD.encode(source.as_bytes());
        let config = convert(&encoded, &[]);
        assert_universal(&config);
        assert!(outbound_tags(&config).contains(&"node-a"));
        assert_eq!(
            config["route"]["rule_set"][0]["url"],
            "http://127.0.0.1:9615/cn.json"
        );
    }

    #[test]
    fn geoip_cn_uses_target() {
        let yaml = r#"
proxies:
  - name: node
    type: socks5
    server: 1.2.3.4
    port: 1080
proxy-groups:
  - name: Auto
    type: url-test
    proxies: [node]
rules:
  - GEOIP,CN,Auto
"#;
        let china = vec!["1.0.0.0/8".to_string()];
        let config = convert(yaml, &china);
        assert_universal(&config);
        let rules = config["route"]["rules"].as_array().expect("rules");
        let china_rule = rules
            .iter()
            .find(|rule| rule["rule_set"] == "cn")
            .expect("china rule");
        assert_eq!(china_rule["outbound"], "自动选择");
        assert_eq!(china_rule["action"], "route");
    }

    #[test]
    fn renames_nodes_that_collide_with_group_tags() {
        let yaml = r#"
proxies:
  - name: 节点选择
    type: socks5
    server: 1.2.3.4
    port: 1080
rules:
  - DOMAIN,node.test,节点选择
"#;
        let config = convert(yaml, &[]);
        assert_universal(&config);
        let tags = outbound_tags(&config);
        assert!(tags.contains(&"节点选择"));
        assert!(tags.contains(&"节点选择-节点"));
        let rule = find_rule(&config, "domain", "node.test");
        assert_eq!(rule["outbound"], "节点选择-节点");
        let auto_refs: Vec<&str> = outbound(&config, "自动选择")["outbounds"]
            .as_array()
            .expect("auto refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        assert!(auto_refs.contains(&"节点选择-节点"));
    }

    #[test]
    fn merges_subscriptions_with_per_source_node_rules() {
        let first = r#"
proxies:
  - name: hk
    type: socks5
    server: 1.2.3.4
    port: 1080
  - name: same-content
    type: socks5
    server: 1.2.3.4
    port: 1080
  - name: shared
    type: socks5
    server: 5.6.7.8
    port: 1080
proxy-groups:
  - name: Proxy
    type: select
    proxies: [hk, same-content, shared]
  - name: Auto
    type: url-test
    url: http://a.test/generate_204
    proxies: [hk, shared]
rules:
  - DOMAIN,a-hk.test,hk
  - DOMAIN,a-shared.test,shared
  - GEOIP,CN,DIRECT
"#;
        let second = r#"
proxies:
  - name: hk
    type: socks5
    server: 9.9.9.9
    port: 1080
  - name: other
    type: socks5
    server: 5.6.7.8
    port: 1080
  - name: shared
    type: socks5
    server: 5.6.7.8
    port: 1080
proxy-groups:
  - name: Proxy
    type: select
    proxies: [hk, other, shared]
  - name: Auto
    type: url-test
    url: http://b.test/generate_204
    proxies: [hk, other, shared]
rules:
  - DOMAIN,b-hk.test,hk
  - DOMAIN,b-other.test,other
  - DOMAIN,b-shared.test,shared
  - GEOIP,CN,DIRECT
"#;
        let china = vec!["1.0.0.0/8".to_string()];
        let config = convert_many(&[first, second], &china);
        assert_universal(&config);
        let tags = outbound_tags(&config);
        for tag in ["hk", "hk-2", "same-content", "shared", "other"] {
            assert!(tags.contains(&tag), "missing tag {}", tag);
        }
        assert!(!tags.contains(&"shared-2"));
        assert_eq!(outbound(&config, "hk")["server"], "1.2.3.4");
        assert_eq!(outbound(&config, "hk-2")["server"], "9.9.9.9");
        assert_eq!(find_rule(&config, "domain", "a-hk.test")["outbound"], "hk");
        assert_eq!(find_rule(&config, "domain", "b-hk.test")["outbound"], "hk-2");
        assert_eq!(
            find_rule(&config, "domain", "b-shared.test")["outbound"],
            "shared"
        );
        assert_eq!(
            find_rule(&config, "domain", "b-other.test")["outbound"],
            "other"
        );
        let auto_refs: Vec<&str> = outbound(&config, "自动选择")["outbounds"]
            .as_array()
            .expect("auto refs")
            .iter()
            .filter_map(|item| item.as_str())
            .collect();
        assert_eq!(auto_refs.len(), 5);
        assert_eq!(
            outbound(&config, "自动选择")["url"],
            "http://a.test/generate_204"
        );
        let rule_sets = config["route"]["rule_set"].as_array().expect("rule sets");
        assert_eq!(rule_sets.len(), 1);
        assert_eq!(rule_sets[0]["tag"], "cn");
    }

    #[test]
    fn merges_conflicting_rule_sets() {
        let first = json!({
            "outbounds": [
                {"type": "socks", "tag": "a-node", "server": "1.1.1.1", "server_port": 1080},
                {"type": "selector", "tag": "Proxy", "outbounds": ["a-node"]}
            ],
            "route": {
                "final": "Proxy",
                "rules": [
                    {"rule_set": "custom", "action": "route", "outbound": "a-node"}
                ],
                "rule_set": [
                    {"type": "remote", "tag": "custom", "format": "source", "url": "https://a.test/rules.json", "download_detour": "Proxy"}
                ]
            }
        })
        .to_string();
        let second = json!({
            "outbounds": [
                {"type": "socks", "tag": "b-node", "server": "2.2.2.2", "server_port": 1080},
                {"type": "selector", "tag": "Proxy", "outbounds": ["b-node"]}
            ],
            "route": {
                "final": "Proxy",
                "rules": [
                    {"rule_set": "custom", "action": "route", "outbound": "b-node"}
                ],
                "rule_set": [
                    {"type": "remote", "tag": "custom", "format": "source", "url": "https://b.test/rules.json", "download_detour": "Proxy"}
                ]
            }
        })
        .to_string();
        let config = convert_many(&[first.as_str(), second.as_str()], &[]);
        assert_universal(&config);
        let rule_sets = config["route"]["rule_set"].as_array().expect("rule sets");
        assert_eq!(rule_sets.len(), 2);
        assert_eq!(rule_sets[0]["tag"], "custom");
        assert_eq!(rule_sets[0]["url"], "https://a.test/rules.json");
        assert!(rule_sets[0].get("download_detour").is_none());
        assert_eq!(rule_sets[1]["tag"], "custom-2");
        assert_eq!(rule_sets[1]["url"], "https://b.test/rules.json");
        assert!(rule_sets[1].get("download_detour").is_none());
        assert_eq!(
            find_rule(&config, "rule_set", "custom")["outbound"],
            "a-node"
        );
        assert_eq!(
            find_rule(&config, "rule_set", "custom-2")["outbound"],
            "b-node"
        );
    }

    #[test]
    fn round_trips_generated_config() {
        let china = vec!["1.0.0.0/8".to_string()];
        let first = convert_subscription_with(SAMPLE, &china, 9615).expect("first convert");
        let first_config: Value = serde_json::from_str(&first).expect("json");
        assert_universal(&first_config);
        let second = convert_subscription_with(&first, &china, 9615).expect("second convert");
        let config: Value = serde_json::from_str(&second).expect("json");
        assert_universal(&config);
        let tags = outbound_tags(&config);
        for tag in ["vmess-ws", "ss-node", "vless-node"] {
            assert!(tags.contains(&tag));
        }
        let example = find_rule(&config, "domain_suffix", "example.com");
        assert_eq!(example["outbound"], "节点选择");
        let reject = find_rule(&config, "domain_suffix", "ads.example.com");
        assert_eq!(reject["action"], "reject");
        assert_eq!(config["route"]["rule_set"][0]["tag"], "cn");
        assert_eq!(
            config["route"]["rule_set"][0]["url"],
            "http://127.0.0.1:9615/cn.json"
        );
    }
}
