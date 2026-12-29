use crate::model::{DIRECT, GROUP_SELECT};
use crate::nodes::NodeSet;
use crate::policy;
use serde_json::{json, Map, Value};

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

pub fn assemble(
    node_set: &NodeSet,
    route_rules: Vec<Value>,
    dns_rules: Vec<Value>,
    rule_sets: Vec<Value>,
    test_url: Option<&str>,
) -> Value {
    let mut outbounds = Vec::new();
    let mut endpoints = Vec::new();
    for node in &node_set.nodes {
        if node.endpoint {
            endpoints.push(node.value.clone());
        } else {
            outbounds.push(node.value.clone());
        }
    }
    outbounds.extend(policy::universal_groups(&node_set.tags, test_url));
    outbounds.push(json!({
        "type": "direct",
        "tag": DIRECT,
        "connect_timeout": "5s",
    }));

    let mut rules = vec![
        json!({"action": "sniff"}),
        json!({"protocol": "dns", "action": "hijack-dns"}),
        json!({
            "ip_cidr": LAN_CIDRS.to_vec(),
            "action": "route",
            "outbound": DIRECT,
        }),
    ];
    rules.extend(route_rules);

    let local = json!({
        "type": "udp",
        "tag": "local",
        "server": "223.5.5.5",
    });
    let remote = json!({
        "type": "https",
        "tag": "remote",
        "server": "8.8.8.8",
        "detour": GROUP_SELECT,
    });
    let dns = json!({
        "servers": [local, remote],
        "rules": dns_rules,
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

    let mut route = Map::new();
    route.insert("rules".to_string(), Value::Array(rules));
    route.insert(
        "final".to_string(),
        Value::String(GROUP_SELECT.to_string()),
    );
    route.insert("auto_detect_interface".to_string(), Value::Bool(true));
    route.insert("override_android_vpn".to_string(), Value::Bool(true));
    route.insert(
        "default_domain_resolver".to_string(),
        json!({"server": "local"}),
    );
    let has_rule_sets = !rule_sets.is_empty();
    if has_rule_sets {
        route.insert("rule_set".to_string(), Value::Array(rule_sets));
        route.insert(
            "default_http_client".to_string(),
            Value::String("direct".to_string()),
        );
    }

    let mut config = Map::new();
    config.insert(
        "log".to_string(),
        json!({"level": "warn", "timestamp": true}),
    );
    config.insert("dns".to_string(), dns);
    config.insert("inbounds".to_string(), json!([tun]));
    config.insert("outbounds".to_string(), Value::Array(outbounds));
    config.insert("route".to_string(), Value::Object(route));
    config.insert(
        "experimental".to_string(),
        json!({"cache_file": {"enabled": true}}),
    );
    if !endpoints.is_empty() {
        config.insert("endpoints".to_string(), Value::Array(endpoints));
    }
    if has_rule_sets {
        config.insert(
            "http_clients".to_string(),
            json!([{"tag": "direct", "detour": DIRECT}]),
        );
    }
    Value::Object(config)
}
