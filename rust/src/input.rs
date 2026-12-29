use crate::log;
use crate::model::{GroupKind, Node, ParsedConfig, ParsedRules, SourceGroup};
use crate::proxy;
use crate::uri;
use crate::util::{as_str_val, int_of, map_list, string_list};
use serde_json::{Map, Value};

const MAX_DEPTH: u8 = 2;

pub fn parse(text: &str) -> Result<ParsedConfig, String> {
    parse_inner(text, 0)
}

fn parse_inner(text: &str, depth: u8) -> Result<ParsedConfig, String> {
    let trimmed = text.trim().trim_start_matches('\u{feff}');
    if trimmed.is_empty() {
        return Err("empty subscription".to_string());
    }

    if let Ok(value) = serde_json::from_str::<Value>(trimmed) {
        if let Some(root) = value.as_object() {
            if is_clash_root(root) {
                return parse_clash(root);
            }
            if is_singbox_root(root) {
                return parse_singbox(root);
            }
        }
    }

    if depth < MAX_DEPTH {
        if let Some(decoded) = uri::decode_base64_text(trimmed) {
            if let Ok(decoded) = serde_json::from_str::<Value>(&decoded) {
                if let Some(root) = decoded.as_object() {
                    if is_singbox_root(root) {
                        log("阶段[输入识别] Base64");
                        return parse_singbox(root);
                    }
                    if is_clash_root(root) {
                        log("阶段[输入识别] Base64");
                        return parse_clash(root);
                    }
                }
            }
        }
    }

    if let Ok(value) = serde_yaml_ng::from_str::<Value>(trimmed) {
        if let Some(root) = value.as_object() {
            if is_clash_root(root) {
                return parse_clash(root);
            }
            if is_singbox_root(root) {
                return parse_singbox(root);
            }
        }
    }

    if depth < MAX_DEPTH {
        if let Some(decoded) = uri::decode_base64_text(trimmed) {
            let decoded = decoded.trim();
            if !decoded.is_empty() {
                if let Ok(parsed) = parse_inner(decoded, depth + 1) {
                    log("阶段[输入识别] Base64");
                    return Ok(parsed);
                }
            }
        }
    }

    if trimmed.contains("://") {
        let proxies = uri::parse_uri_list(trimmed);
        if !proxies.is_empty() {
            return nodes_from_clash_proxies(proxies);
        }
    }

    Err("unsupported subscription format".to_string())
}

fn is_clash_root(root: &Map<String, Value>) -> bool {
    root.contains_key("proxies") || root.contains_key("proxy-groups")
}

fn is_singbox_root(root: &Map<String, Value>) -> bool {
    root.contains_key("outbounds")
}

fn parse_clash(root: &Map<String, Value>) -> Result<ParsedConfig, String> {
    let mut config = ParsedConfig::new();
    let mut skipped = 0usize;
    for proxy in map_list(root.get("proxies"))? {
        match proxy::from_clash_proxy(proxy) {
            Ok(node) => config.nodes.push(node),
            Err(_) => skipped += 1,
        }
    }
    if config.nodes.is_empty() {
        return Err("no supported proxy nodes in subscription".to_string());
    }
    for group in map_list(root.get("proxy-groups"))? {
        let group_type = as_str_val(group.get("type")).unwrap_or_default();
        if config.test_url.is_none()
            && matches!(group_type.as_str(), "url-test" | "fallback" | "load-balance")
        {
            if let Some(url) = as_str_val(group.get("url")) {
                let url = url.trim();
                if !url.is_empty() && (url.starts_with("http://") || url.starts_with("https://"))
                {
                    config.test_url = Some(url.to_string());
                }
            }
        }
        if let Some(group) = parse_clash_group(group) {
            config.groups.push(group);
        }
    }
    config.rules = ParsedRules::Clash(string_list(root.get("rules")));
    if skipped > 0 {
        log(&format!("阶段[节点解析] 跳过 {} 个节点", skipped));
    }
    Ok(config)
}

fn parse_clash_group(group: &Map<String, Value>) -> Option<SourceGroup> {
    let name = as_str_val(group.get("name"))?;
    if name.trim().is_empty() {
        return None;
    }
    let kind = GroupKind::from_clash(as_str_val(group.get("type")).as_deref().unwrap_or(""));
    let members = string_list(group.get("proxies"));
    Some(SourceGroup {
        name,
        kind,
        members,
        default: None,
    })
}

fn parse_singbox(root: &Map<String, Value>) -> Result<ParsedConfig, String> {
    let mut config = ParsedConfig::new();
    let mut skipped = 0usize;
    for outbound in map_list(root.get("outbounds"))? {
        let kind = as_str_val(outbound.get("type")).unwrap_or_default();
        match kind.as_str() {
            "selector" | "urltest" => {
                if kind == "urltest" && config.test_url.is_none() {
                    if let Some(url) = as_str_val(outbound.get("url")) {
                        let url = url.trim();
                        if !url.is_empty()
                            && (url.starts_with("http://") || url.starts_with("https://"))
                        {
                            config.test_url = Some(url.to_string());
                        }
                    }
                }
                if let Some(group) = parse_singbox_group(outbound) {
                    config.groups.push(group);
                }
            }
            "direct" => {
                if let Some(tag) = as_str_val(outbound.get("tag")) {
                    config.direct_tags.insert(tag);
                }
            }
            "block" => {
                if let Some(tag) = as_str_val(outbound.get("tag")) {
                    config.reject_tags.insert(tag);
                }
            }
            "dns" => {
                if let Some(tag) = as_str_val(outbound.get("tag")) {
                    config.dns_tags.insert(tag);
                }
            }
            _ if is_node_type(&kind) => {
                if node_is_valid(outbound) {
                    let tag = as_str_val(outbound.get("tag")).unwrap_or_default();
                    config.nodes.push(Node {
                        tag,
                        value: Value::Object(outbound.clone()),
                        endpoint: false,
                    });
                } else {
                    skipped += 1;
                }
            }
            _ => skipped += 1,
        }
    }
    for endpoint in map_list(root.get("endpoints"))? {
        let tag = as_str_val(endpoint.get("tag"))
            .or_else(|| as_str_val(endpoint.get("type")).map(|kind| format!("{}-endpoint", kind)))
            .unwrap_or_else(|| "endpoint".to_string());
        config.nodes.push(Node {
            tag,
            value: Value::Object(endpoint.clone()),
            endpoint: true,
        });
    }
    if config.nodes.is_empty() {
        return Err("no supported proxy nodes in subscription".to_string());
    }
    if let Some(route) = root.get("route").and_then(|value| value.as_object()) {
        config.final_target = as_str_val(route.get("final"));
        if let Some(Value::Array(rules)) = route.get("rules") {
            config.rules = ParsedRules::SingBox(
                rules
                    .iter()
                    .filter(|rule| rule.is_object())
                    .cloned()
                    .collect(),
            );
        }
        if let Some(Value::Array(rule_sets)) = route.get("rule_set") {
            config.rule_sets = rule_sets
                .iter()
                .filter(|rule_set| rule_set.is_object())
                .cloned()
                .collect();
        }
    }
    if skipped > 0 {
        log(&format!("阶段[节点解析] 跳过 {} 个节点", skipped));
    }
    Ok(config)
}

fn parse_singbox_group(group: &Map<String, Value>) -> Option<SourceGroup> {
    let name = as_str_val(group.get("tag"))?;
    if name.trim().is_empty() {
        return None;
    }
    let kind = GroupKind::from_singbox(as_str_val(group.get("type")).as_deref().unwrap_or(""));
    let members = string_list(group.get("outbounds"));
    let default = as_str_val(group.get("default"));
    Some(SourceGroup {
        name,
        kind,
        members,
        default,
    })
}

fn is_node_type(kind: &str) -> bool {
    matches!(
        kind,
        "shadowsocks"
            | "vmess"
            | "vless"
            | "trojan"
            | "hysteria"
            | "hysteria2"
            | "tuic"
            | "socks"
            | "http"
            | "ssh"
            | "anytls"
            | "shadowtls"
            | "snell"
            | "naive"
            | "wireguard"
    )
}

fn node_is_valid(outbound: &Map<String, Value>) -> bool {
    let server = outbound
        .get("server")
        .and_then(|value| value.as_str())
        .map(str::trim)
        .unwrap_or("");
    if server.is_empty() {
        return false;
    }
    let port = int_of(outbound.get("server_port"));
    (1..=65535).contains(&port)
}

fn nodes_from_clash_proxies(proxies: Vec<Value>) -> Result<ParsedConfig, String> {
    let mut config = ParsedConfig::new();
    let mut skipped = 0usize;
    for proxy in proxies {
        let Some(proxy) = proxy.as_object() else {
            skipped += 1;
            continue;
        };
        match proxy::from_clash_proxy(proxy) {
            Ok(node) => config.nodes.push(node),
            Err(_) => skipped += 1,
        }
    }
    if config.nodes.is_empty() {
        return Err("no supported proxy nodes in subscription".to_string());
    }
    if skipped > 0 {
        log(&format!("阶段[节点解析] 跳过 {} 个节点", skipped));
    }
    Ok(config)
}
