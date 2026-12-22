use base64::engine::general_purpose::{STANDARD, STANDARD_NO_PAD, URL_SAFE, URL_SAFE_NO_PAD};
use base64::Engine;
use serde_json::{json, Map, Value};
use std::collections::{HashMap, HashSet};

pub fn decode_base64_text(text: &str) -> Option<String> {
    let compact: String = text.chars().filter(|c| !c.is_whitespace()).collect();
    if compact.is_empty() {
        return None;
    }
    for engine in [&STANDARD, &STANDARD_NO_PAD, &URL_SAFE, &URL_SAFE_NO_PAD] {
        if let Ok(bytes) = engine.decode(compact.as_bytes()) {
            if let Ok(decoded) = String::from_utf8(bytes) {
                if !decoded.trim().is_empty() {
                    return Some(decoded);
                }
            }
        }
    }
    None
}

pub fn parse_uri_list(text: &str) -> Vec<Value> {
    let mut used_names = HashSet::new();
    let mut proxies = Vec::new();
    for line in text.lines() {
        let line = line.trim().trim_start_matches('\u{feff}');
        if line.is_empty() || !line.contains("://") {
            continue;
        }
        if let Some(mut proxy) = parse_uri(line) {
            let base = proxy
                .get("name")
                .and_then(|value| value.as_str())
                .unwrap_or("node")
                .to_string();
            let name = unique_name(&base, &mut used_names);
            proxy.insert("name".to_string(), Value::String(name));
            proxies.push(Value::Object(proxy));
        }
    }
    proxies
}

pub fn root_from_proxies(proxies: Vec<Value>) -> Map<String, Value> {
    let names: Vec<String> = proxies
        .iter()
        .filter_map(|proxy| {
            proxy
                .get("name")
                .and_then(|value| value.as_str())
                .map(|name| name.to_string())
        })
        .collect();
    let mut group_name = "Proxy".to_string();
    let mut index = 2;
    while names.iter().any(|name| name == &group_name) {
        group_name = format!("Proxy Group {}", index);
        index += 1;
    }
    let mut refs: Vec<Value> = names
        .iter()
        .map(|name| Value::String(name.clone()))
        .collect();
    refs.push(Value::String("DIRECT".to_string()));
    let group = json!({
        "name": group_name,
        "type": "select",
        "proxies": refs,
    });
    let mut root = Map::new();
    root.insert("proxies".to_string(), Value::Array(proxies));
    root.insert("proxy-groups".to_string(), Value::Array(vec![group]));
    root.insert(
        "rules".to_string(),
        json!([format!("MATCH,{}", group_name)]),
    );
    root
}

fn unique_name(base: &str, used: &mut HashSet<String>) -> String {
    let base = if base.trim().is_empty() { "node" } else { base };
    let mut name = base.to_string();
    let mut index = 2;
    while used.contains(&name) {
        name = format!("{}-{}", base, index);
        index += 1;
    }
    used.insert(name.clone());
    name
}

fn parse_uri(line: &str) -> Option<Map<String, Value>> {
    let (scheme_raw, rest) = line.split_once("://")?;
    let scheme = scheme_raw.to_ascii_lowercase();
    let (body, fragment) = split_fragment(rest);
    if scheme == "vmess" {
        return parse_vmess(body, fragment);
    }
    let (authority, query_raw) = match body.split_once('?') {
        Some((authority, query)) => (authority, query),
        None => (body, ""),
    };
    let query = parse_query(query_raw);
    match scheme.as_str() {
        "ss" => parse_ss(authority, &query, fragment),
        "vless" => parse_vless(authority, &query, fragment),
        "trojan" => parse_trojan(authority, &query, fragment),
        "hysteria2" | "hy2" => parse_hysteria2(authority, &query, fragment),
        "hysteria" => parse_hysteria(authority, &query, fragment),
        "tuic" => parse_tuic(authority, &query, fragment),
        "anytls" => parse_anytls(authority, &query, fragment),
        "ssh" => parse_ssh(authority, &query, fragment),
        "socks" | "socks5" => parse_socks(authority, &query, fragment),
        "http" => parse_http(authority, &query, fragment, false),
        "https" => parse_http(authority, &query, fragment, true),
        _ => None,
    }
}

fn split_fragment(text: &str) -> (&str, Option<String>) {
    match text.split_once('#') {
        Some((body, fragment)) => (body, Some(percent_decode(fragment))),
        None => (text, None),
    }
}

fn parse_query(raw: &str) -> HashMap<String, String> {
    let mut query = HashMap::new();
    for pair in raw.split('&') {
        if pair.is_empty() {
            continue;
        }
        let (key, value) = match pair.split_once('=') {
            Some((key, value)) => (key, value),
            None => (pair, ""),
        };
        query.insert(percent_decode(key), percent_decode(value));
    }
    query
}

fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut index = 0;
    while index < bytes.len() {
        if bytes[index] == b'%' && index + 2 < bytes.len() {
            if let (Some(high), Some(low)) = (hex_digit(bytes[index + 1]), hex_digit(bytes[index + 2])) {
                out.push((high << 4) | low);
                index += 3;
                continue;
            }
        }
        out.push(bytes[index]);
        index += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn hex_digit(byte: u8) -> Option<u8> {
    match byte {
        b'0'..=b'9' => Some(byte - b'0'),
        b'a'..=b'f' => Some(byte - b'a' + 10),
        b'A'..=b'F' => Some(byte - b'A' + 10),
        _ => None,
    }
}

fn split_authority(authority: &str) -> (Option<String>, String) {
    match authority.rsplit_once('@') {
        Some((userinfo, hostport)) => (Some(percent_decode(userinfo)), hostport.to_string()),
        None => (None, authority.to_string()),
    }
}

fn split_host_port(hostport: &str, default_port: &str) -> Option<(String, String)> {
    let hostport = hostport.trim();
    if let Some(rest) = hostport.strip_prefix('[') {
        let end = rest.find(']')?;
        let host = rest[..end].to_string();
        let after = &rest[end + 1..];
        let port = if after.is_empty() {
            default_port.to_string()
        } else {
            after.strip_prefix(':')?.to_string()
        };
        if host.is_empty() || port.is_empty() {
            return None;
        }
        return Some((host, port));
    }
    match hostport.rsplit_once(':') {
        Some((host, port)) if !host.is_empty() && !port.is_empty() => {
            Some((host.to_string(), port.to_string()))
        }
        _ if !hostport.is_empty() => Some((hostport.to_string(), default_port.to_string())),
        _ => None,
    }
}

fn parse_ss(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let (method, password, server, port) = match userinfo {
        Some(userinfo) => {
            let creds = if userinfo.contains(':') {
                userinfo
            } else {
                decode_base64_text(&userinfo)?
            };
            let (method, password) = creds.split_once(':')?;
            let (server, port) = split_host_port(&hostport, "8388")?;
            (method.to_string(), password.to_string(), server, port)
        }
        None => {
            let decoded = decode_base64_text(authority)?;
            let (creds, hostport) = decoded.rsplit_once('@')?;
            let (method, password) = creds.split_once(':')?;
            let (server, port) = split_host_port(hostport, "8388")?;
            (method.to_string(), password.to_string(), server, port)
        }
    };
    let name = node_name(fragment, "ss", &server);
    let mut map = base_proxy("ss", &name, &server, &port);
    put_str(&mut map, "cipher", Some(&method));
    put_str(&mut map, "password", Some(&password));
    if let Some(plugin) = query_value(query, &["plugin"]) {
        apply_ss_plugin(&mut map, plugin);
    }
    Some(map)
}

fn apply_ss_plugin(map: &mut Map<String, Value>, raw: &str) {
    let parts: Vec<&str> = raw.split(';').collect();
    let plugin = parts.first().copied().unwrap_or("").trim();
    if plugin == "obfs-local" || plugin == "simple-obfs" {
        map.insert("plugin".to_string(), Value::String("obfs".to_string()));
        let mut opts = Map::new();
        for token in &parts[1..] {
            if let Some((key, value)) = token.split_once('=') {
                match key {
                    "obfs" => {
                        opts.insert("mode".to_string(), Value::String(value.to_string()));
                    }
                    "obfs-host" => {
                        opts.insert("host".to_string(), Value::String(value.to_string()));
                    }
                    _ => {}
                }
            }
        }
        map.insert("plugin-opts".to_string(), Value::Object(opts));
    } else if plugin == "v2ray-plugin" {
        map.insert("plugin".to_string(), Value::String("v2ray-plugin".to_string()));
        let mut opts = Map::new();
        for token in &parts[1..] {
            let token = token.trim();
            if token == "tls" {
                opts.insert("tls".to_string(), Value::Bool(true));
            } else if let Some((key, value)) = token.split_once('=') {
                match key {
                    "mode" => {
                        opts.insert("mode".to_string(), Value::String(value.to_string()));
                    }
                    "host" => {
                        opts.insert("host".to_string(), Value::String(value.to_string()));
                    }
                    "path" => {
                        opts.insert("path".to_string(), Value::String(value.to_string()));
                    }
                    _ => {}
                }
            }
        }
        map.insert("plugin-opts".to_string(), Value::Object(opts));
    }
}

fn parse_vmess(body: &str, fragment: Option<String>) -> Option<Map<String, Value>> {
    let decoded = decode_base64_text(body)?;
    let json: Value = serde_json::from_str(decoded.trim()).ok()?;
    let object = json.as_object()?;
    let server = json_string(object, &["add"])?;
    let port = json_string(object, &["port"])?;
    let name = json_string(object, &["ps"])
        .filter(|name| !name.trim().is_empty())
        .or(fragment)
        .unwrap_or_else(|| format!("vmess-{}", server));
    let mut map = base_proxy("vmess", &name, &server, &port);
    if let Some(uuid) = json_string(object, &["id"]) {
        put_str(&mut map, "uuid", Some(&uuid));
    }
    if let Some(aid) = json_int(object, &["aid"]) {
        put_int(&mut map, "alterId", Some(aid));
    }
    let cipher = json_string(object, &["scy"]).unwrap_or_else(|| "auto".to_string());
    put_str(&mut map, "cipher", Some(&cipher));
    if json_string(object, &["tls"])
        .map(|value| value.eq_ignore_ascii_case("tls"))
        .unwrap_or(false)
    {
        map.insert("tls".to_string(), Value::Bool(true));
    }
    let sni = json_string(object, &["sni"]);
    put_str(&mut map, "sni", sni.as_deref());
    let fingerprint = json_string(object, &["fp"]);
    put_str(&mut map, "client-fingerprint", fingerprint.as_deref());
    if let Some(alpn) = json_string(object, &["alpn"]) {
        put_alpn_raw(&mut map, &alpn);
    }
    let network = json_string(object, &["net"]);
    let host = json_string(object, &["host"]);
    let path = json_string(object, &["path"]);
    if !apply_transport(
        &mut map,
        network.as_deref(),
        host.as_deref(),
        path.as_deref(),
        path.as_deref(),
    ) {
        return None;
    }
    Some(map)
}

fn parse_vless(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let uuid = userinfo?;
    let (server, port) = split_host_port(&hostport, "443")?;
    let name = node_name(fragment, "vless", &server);
    let mut map = base_proxy("vless", &name, &server, &port);
    put_str(&mut map, "uuid", Some(&uuid));
    put_str(&mut map, "flow", query_value(query, &["flow"]));
    let security = query_value(query, &["security"]).unwrap_or("");
    if security.eq_ignore_ascii_case("tls") || security.eq_ignore_ascii_case("reality") {
        map.insert("tls".to_string(), Value::Bool(true));
    }
    put_str(&mut map, "sni", query_value(query, &["sni", "servername"]));
    put_str(
        &mut map,
        "client-fingerprint",
        query_value(query, &["fp", "fingerprint"]),
    );
    put_alpn(&mut map, query);
    if query_bool(query, &["allowInsecure", "insecure"]) {
        map.insert("skip-cert-verify".to_string(), Value::Bool(true));
    }
    if security.eq_ignore_ascii_case("reality") {
        let mut reality = Map::new();
        put_str(&mut reality, "public-key", query_value(query, &["pbk", "public-key"]));
        put_str(&mut reality, "short-id", query_value(query, &["sid", "short-id"]));
        map.insert("reality-opts".to_string(), Value::Object(reality));
    }
    let network = query_value(query, &["type", "network"]);
    if !apply_transport(
        &mut map,
        network,
        query_value(query, &["host"]),
        query_value(query, &["path"]),
        query_value(query, &["serviceName", "service_name"]),
    ) {
        return None;
    }
    Some(map)
}

fn parse_trojan(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let password = userinfo?;
    let (server, port) = split_host_port(&hostport, "443")?;
    let name = node_name(fragment, "trojan", &server);
    let mut map = base_proxy("trojan", &name, &server, &port);
    put_str(&mut map, "password", Some(&password));
    put_str(&mut map, "sni", query_value(query, &["sni", "peer"]));
    put_str(
        &mut map,
        "client-fingerprint",
        query_value(query, &["fp", "fingerprint"]),
    );
    put_alpn(&mut map, query);
    if query_bool(query, &["allowInsecure", "insecure"]) {
        map.insert("skip-cert-verify".to_string(), Value::Bool(true));
    }
    let network = query_value(query, &["type", "network"]);
    if !apply_transport(
        &mut map,
        network,
        query_value(query, &["host"]),
        query_value(query, &["path"]),
        query_value(query, &["serviceName", "service_name"]),
    ) {
        return None;
    }
    Some(map)
}

fn parse_hysteria2(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let (server, port) = split_host_port(&hostport, "443")?;
    let password = userinfo
        .or_else(|| query_value(query, &["password", "auth"]).map(|value| value.to_string()))
        .unwrap_or_default();
    let name = node_name(fragment, "hy2", &server);
    let mut map = base_proxy("hysteria2", &name, &server, &port);
    put_str(&mut map, "password", Some(&password));
    put_str(&mut map, "sni", query_value(query, &["sni", "peer"]));
    put_str(&mut map, "obfs", query_value(query, &["obfs"]));
    put_str(
        &mut map,
        "obfs-password",
        query_value(query, &["obfs-password", "obfs_password"]),
    );
    put_str(&mut map, "up", query_value(query, &["up", "upmbps"]));
    put_str(&mut map, "down", query_value(query, &["down", "downmbps"]));
    put_alpn(&mut map, query);
    if query_bool(query, &["insecure", "allowInsecure"]) {
        map.insert("skip-cert-verify".to_string(), Value::Bool(true));
    }
    Some(map)
}

fn parse_hysteria(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let (server, port) = split_host_port(&hostport, "443")?;
    let name = node_name(fragment, "hysteria", &server);
    let mut map = base_proxy("hysteria", &name, &server, &port);
    let auth = query_value(query, &["auth", "auth-str", "auth_str"])
        .map(|value| value.to_string())
        .or(userinfo);
    put_str(&mut map, "auth-str", auth.as_deref());
    put_str(&mut map, "sni", query_value(query, &["sni", "peer"]));
    put_str(&mut map, "obfs", query_value(query, &["obfs", "obfsParam"]));
    put_str(&mut map, "up", query_value(query, &["up", "upmbps"]));
    put_str(&mut map, "down", query_value(query, &["down", "downmbps"]));
    put_alpn(&mut map, query);
    if query_bool(query, &["insecure", "allowInsecure"]) {
        map.insert("skip-cert-verify".to_string(), Value::Bool(true));
    }
    Some(map)
}

fn parse_tuic(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let userinfo = userinfo?;
    let (uuid, password) = userinfo.split_once(':')?;
    let (server, port) = split_host_port(&hostport, "443")?;
    let name = node_name(fragment, "tuic", &server);
    let mut map = base_proxy("tuic", &name, &server, &port);
    put_str(&mut map, "uuid", Some(uuid));
    put_str(&mut map, "password", Some(password));
    put_str(
        &mut map,
        "congestion-controller",
        query_value(query, &["congestion_control", "congestion-controller"]),
    );
    put_str(
        &mut map,
        "udp-relay-mode",
        query_value(query, &["udp_relay_mode", "udp-relay-mode"]),
    );
    put_str(&mut map, "sni", query_value(query, &["sni"]));
    put_alpn(&mut map, query);
    if query_bool(query, &["allow_insecure", "insecure", "allowInsecure"]) {
        map.insert("skip-cert-verify".to_string(), Value::Bool(true));
    }
    Some(map)
}

fn parse_anytls(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let password = userinfo?;
    let (server, port) = split_host_port(&hostport, "443")?;
    let name = node_name(fragment, "anytls", &server);
    let mut map = base_proxy("anytls", &name, &server, &port);
    put_str(&mut map, "password", Some(&password));
    put_str(&mut map, "sni", query_value(query, &["sni"]));
    put_str(
        &mut map,
        "client-fingerprint",
        query_value(query, &["fp", "fingerprint"]),
    );
    put_alpn(&mut map, query);
    if query_bool(query, &["insecure", "allowInsecure"]) {
        map.insert("skip-cert-verify".to_string(), Value::Bool(true));
    }
    Some(map)
}

fn parse_ssh(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let (server, port) = split_host_port(&hostport, "22")?;
    let name = node_name(fragment, "ssh", &server);
    let mut map = base_proxy("ssh", &name, &server, &port);
    if let Some(userinfo) = userinfo {
        let (username, password) = match userinfo.split_once(':') {
            Some((username, password)) => (username.to_string(), password.to_string()),
            None => (userinfo, String::new()),
        };
        put_str(&mut map, "username", Some(&username));
        put_str(&mut map, "password", Some(&password));
    }
    let _ = query;
    Some(map)
}

fn parse_socks(authority: &str, query: &HashMap<String, String>, fragment: Option<String>) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let (server, port) = split_host_port(&hostport, "1080")?;
    let name = node_name(fragment, "socks", &server);
    let mut map = base_proxy("socks5", &name, &server, &port);
    if let Some(userinfo) = userinfo {
        let creds = if userinfo.contains(':') {
            userinfo
        } else {
            decode_base64_text(&userinfo)?
        };
        if let Some((username, password)) = creds.split_once(':') {
            put_str(&mut map, "username", Some(username));
            put_str(&mut map, "password", Some(password));
        }
    }
    let _ = query;
    Some(map)
}

fn parse_http(authority: &str, query: &HashMap<String, String>, fragment: Option<String>, tls: bool) -> Option<Map<String, Value>> {
    let (userinfo, hostport) = split_authority(authority);
    let (server, port) = split_host_port(&hostport, if tls { "443" } else { "80" })?;
    let name = node_name(fragment, if tls { "https" } else { "http" }, &server);
    let mut map = base_proxy("http", &name, &server, &port);
    if let Some(userinfo) = userinfo {
        if let Some((username, password)) = userinfo.split_once(':') {
            put_str(&mut map, "username", Some(username));
            put_str(&mut map, "password", Some(password));
        }
    }
    if tls {
        map.insert("tls".to_string(), Value::Bool(true));
    }
    let _ = query;
    Some(map)
}

fn base_proxy(kind: &str, name: &str, server: &str, port: &str) -> Map<String, Value> {
    let mut map = Map::new();
    map.insert("type".to_string(), Value::String(kind.to_string()));
    map.insert("name".to_string(), Value::String(name.to_string()));
    map.insert("server".to_string(), Value::String(server.to_string()));
    map.insert("port".to_string(), Value::String(port.to_string()));
    map
}

fn node_name(fragment: Option<String>, kind: &str, server: &str) -> String {
    match fragment {
        Some(name) if !name.trim().is_empty() => name,
        _ => format!("{}-{}", kind, server),
    }
}

fn query_value<'a>(query: &'a HashMap<String, String>, keys: &[&str]) -> Option<&'a str> {
    for key in keys {
        if let Some(value) = query.get(*key) {
            if !value.is_empty() {
                return Some(value.as_str());
            }
        }
    }
    None
}

fn query_bool(query: &HashMap<String, String>, keys: &[&str]) -> bool {
    query_value(query, keys)
        .map(|value| value == "1" || value.eq_ignore_ascii_case("true"))
        .unwrap_or(false)
}

fn put_str(map: &mut Map<String, Value>, key: &str, value: Option<&str>) {
    if let Some(value) = value {
        if !value.is_empty() {
            map.insert(key.to_string(), Value::String(value.to_string()));
        }
    }
}

fn put_int(map: &mut Map<String, Value>, key: &str, value: Option<i64>) {
    if let Some(value) = value {
        map.insert(key.to_string(), Value::from(value));
    }
}

fn put_alpn(map: &mut Map<String, Value>, query: &HashMap<String, String>) {
    if let Some(raw) = query_value(query, &["alpn"]) {
        put_alpn_raw(map, raw);
    }
}

fn put_alpn_raw(map: &mut Map<String, Value>, raw: &str) {
    let list: Vec<Value> = raw
        .split(',')
        .map(|item| item.trim())
        .filter(|item| !item.is_empty())
        .map(|item| Value::String(item.to_string()))
        .collect();
    if !list.is_empty() {
        map.insert("alpn".to_string(), Value::Array(list));
    }
}

fn json_string(object: &Map<String, Value>, keys: &[&str]) -> Option<String> {
    for key in keys {
        match object.get(*key) {
            Some(Value::String(value)) if !value.is_empty() => return Some(value.clone()),
            Some(Value::Number(value)) => return Some(value.to_string()),
            Some(Value::Bool(value)) => return Some(value.to_string()),
            _ => {}
        }
    }
    None
}

fn json_int(object: &Map<String, Value>, keys: &[&str]) -> Option<i64> {
    for key in keys {
        match object.get(*key) {
            Some(Value::Number(value)) => return value.as_i64(),
            Some(Value::String(value)) => {
                if let Ok(parsed) = value.trim().parse::<i64>() {
                    return Some(parsed);
                }
            }
            _ => {}
        }
    }
    None
}

fn apply_transport(
    map: &mut Map<String, Value>,
    network: Option<&str>,
    host: Option<&str>,
    path: Option<&str>,
    service_name: Option<&str>,
) -> bool {
    let Some(network) = network else {
        return true;
    };
    let network = network.to_ascii_lowercase();
    match network.as_str() {
        "" | "tcp" => true,
        "ws" => {
            let mut opts = Map::new();
            if let Some(path) = path.filter(|value| !value.is_empty()) {
                opts.insert("path".to_string(), Value::String(path.to_string()));
            }
            if let Some(host) = host.filter(|value| !value.is_empty()) {
                let mut headers = Map::new();
                headers.insert("Host".to_string(), Value::String(host.to_string()));
                opts.insert("headers".to_string(), Value::Object(headers));
            }
            map.insert("network".to_string(), Value::String("ws".to_string()));
            map.insert("ws-opts".to_string(), Value::Object(opts));
            true
        }
        "grpc" => {
            let service = service_name
                .filter(|value| !value.is_empty())
                .or(path.filter(|value| !value.is_empty()))
                .unwrap_or("");
            let mut opts = Map::new();
            opts.insert("grpc-service-name".to_string(), Value::String(service.to_string()));
            map.insert("network".to_string(), Value::String("grpc".to_string()));
            map.insert("grpc-opts".to_string(), Value::Object(opts));
            true
        }
        "h2" | "http" => {
            let mut opts = Map::new();
            if let Some(path) = path.filter(|value| !value.is_empty()) {
                opts.insert("path".to_string(), Value::String(path.to_string()));
            }
            if let Some(host) = host.filter(|value| !value.is_empty()) {
                let hosts: Vec<Value> = host
                    .split(',')
                    .map(|item| item.trim())
                    .filter(|item| !item.is_empty())
                    .map(|item| Value::String(item.to_string()))
                    .collect();
                if !hosts.is_empty() {
                    opts.insert("host".to_string(), Value::Array(hosts));
                }
            }
            map.insert("network".to_string(), Value::String("http".to_string()));
            map.insert("h2-opts".to_string(), Value::Object(opts));
            true
        }
        "httpupgrade" => {
            let mut opts = Map::new();
            if let Some(path) = path.filter(|value| !value.is_empty()) {
                opts.insert("path".to_string(), Value::String(path.to_string()));
            }
            if let Some(host) = host.filter(|value| !value.is_empty()) {
                opts.insert("host".to_string(), Value::String(host.to_string()));
            }
            map.insert("network".to_string(), Value::String("httpupgrade".to_string()));
            map.insert("httpupgrade-opts".to_string(), Value::Object(opts));
            true
        }
        _ => false,
    }
}
