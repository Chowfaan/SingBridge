use crate::model::Node;
use crate::util::{
    as_map, as_str_val, bool_of, headers_to_json, int_of, int_of_opt, put_opt, rate_mbps,
};
use serde_json::{json, Map, Value};

pub fn from_clash_proxy(proxy: &Map<String, Value>) -> Result<Node, String> {
    let ptype = as_str_val(proxy.get("type")).ok_or_else(|| "node missing type".to_string())?;
    if ptype == "wireguard" {
        let value = build_wireguard_endpoint(proxy)?;
        let tag = as_str_val(value.get("tag")).unwrap_or_else(|| "wireguard".to_string());
        Ok(Node {
            tag,
            value,
            endpoint: true,
        })
    } else {
        let value = build_proxy(proxy)?;
        let tag = as_str_val(value.get("tag")).unwrap_or(ptype);
        Ok(Node {
            tag,
            value,
            endpoint: false,
        })
    }
}

fn build_wireguard_endpoint(p: &Map<String, Value>) -> Result<Value, String> {
    let name = as_str_val(p.get("name")).unwrap_or_else(|| "wireguard".to_string());
    let required = |key: &str| -> Result<String, String> {
        as_str_val(p.get(key)).ok_or_else(|| format!("node {} missing {}", name, key))
    };
    let server = required("server")?;
    if server.trim().is_empty() {
        return Err(format!("node {} missing server", name));
    }
    let public_key = required("public-key")?;
    let private_key = required("private-key")?;
    let port = int_of(p.get("port"));
    if port <= 0 || port > 65535 {
        return Err(format!("node {} invalid port", name));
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
    let server = required("server")?;
    if server.trim().is_empty() {
        return Err(format!("node {} missing server", name));
    }
    o.insert("server".to_string(), Value::String(server));
    let port = int_of(p.get("port"));
    if port <= 0 || port > 65535 {
        return Err(format!("node {} invalid port", name));
    }
    o.insert("server_port".to_string(), Value::from(port));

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
        if bool_of(reality.get("support-x25519mlkem768")) {
            tls.insert(
                "curve_preferences".to_string(),
                json!(["X25519MLKEM768", "X25519", "P256", "P384", "P521"]),
            );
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
