use crate::model::{ParsedConfig, ParsedRules, DIRECT, GROUP_SELECT};
use crate::policy::{PolicyMap, Target};
use serde_json::{Map, Value};
use std::collections::{HashMap, HashSet};

pub struct RuleOutput {
    pub rules: Vec<Value>,
    pub skipped: usize,
}

struct Pending {
    key: String,
    values: Vec<Value>,
    seen: HashSet<String>,
    target: Target,
}

pub fn convert_rules(
    config: &ParsedConfig,
    policy: &PolicyMap,
    china_available: bool,
) -> RuleOutput {
    match &config.rules {
        ParsedRules::Clash(rules) => {
            let (rules, skipped) = convert_clash_rules(rules, policy, china_available);
            RuleOutput { rules, skipped }
        }
        ParsedRules::SingBox(rules) => {
            let mut out = Vec::new();
            let mut skipped = 0usize;
            for rule in rules {
                match normalize_singbox_rule(rule, policy) {
                    Some(rule) => out.push(rule),
                    None => skipped += 1,
                }
            }
            RuleOutput {
                rules: out,
                skipped,
            }
        }
        ParsedRules::None => RuleOutput {
            rules: Vec::new(),
            skipped: 0,
        },
    }
}

fn convert_clash_rules(
    rules: &[String],
    policy: &PolicyMap,
    china_available: bool,
) -> (Vec<Value>, usize) {
    let mut result = Vec::new();
    let mut pending: Option<Pending> = None;
    let mut skipped = 0usize;
    for raw in rules {
        let parts: Vec<&str> = raw.split(',').map(str::trim).collect();
        let rule_type = parts.first().copied().unwrap_or("");
        if rule_type.is_empty() {
            skipped += 1;
            continue;
        }
        if rule_type == "MATCH" {
            break;
        }
        if rule_type == "GEOIP" {
            flush(&mut result, &mut pending);
            if parts.len() >= 3
                && parts[1].eq_ignore_ascii_case("CN")
                && china_available
            {
                let target = policy.target(parts[2]);
                let mut rule = Map::new();
                rule.insert("rule_set".to_string(), Value::String("cn".to_string()));
                apply_target(&mut rule, target, "route");
                result.push(Value::Object(rule));
            } else {
                skipped += 1;
            }
            continue;
        }
        let value = parts.get(1).copied().unwrap_or("");
        let Some((key, typed)) = clash_condition(rule_type, value) else {
            skipped += 1;
            continue;
        };
        let target_raw = parts
            .get(2)
            .copied()
            .filter(|item| !item.is_empty())
            .unwrap_or(DIRECT);
        let target = policy.target(target_raw);
        let same = pending
            .as_ref()
            .map(|state| state.key == key && state.target == target)
            .unwrap_or(false);
        if same {
            if let Some(state) = pending.as_mut() {
                if state.seen.insert(typed_key(&typed)) {
                    state.values.push(typed);
                }
            }
        } else {
            flush(&mut result, &mut pending);
            let seen = HashSet::from([typed_key(&typed)]);
            pending = Some(Pending {
                key,
                values: vec![typed],
                seen,
                target,
            });
        }
    }
    flush(&mut result, &mut pending);
    (result, skipped)
}

fn flush(rules: &mut Vec<Value>, pending: &mut Option<Pending>) {
    if let Some(state) = pending.take() {
        let mut rule = Map::new();
        rule.insert(state.key, Value::Array(state.values));
        apply_target(&mut rule, state.target, "route");
        rules.push(Value::Object(rule));
    }
}

fn apply_target(rule: &mut Map<String, Value>, target: Target, action: &str) {
    match target {
        Target::Outbound(tag) => {
            rule.insert("action".to_string(), Value::String(action.to_string()));
            rule.insert("outbound".to_string(), Value::String(tag));
        }
        Target::Reject => {
            rule.insert("action".to_string(), Value::String("reject".to_string()));
            rule.remove("outbound");
        }
        Target::HijackDns => {
            rule.insert(
                "action".to_string(),
                Value::String("hijack-dns".to_string()),
            );
            rule.remove("outbound");
        }
    }
}

fn clash_condition(rule_type: &str, value: &str) -> Option<(String, Value)> {
    if value.trim().is_empty() {
        return None;
    }
    let mapped = match rule_type {
        "DOMAIN" => "domain",
        "DOMAIN-SUFFIX" => "domain_suffix",
        "DOMAIN-KEYWORD" => "domain_keyword",
        "DOMAIN-REGEX" => "domain_regex",
        "IP-CIDR" | "IP-CIDR6" => "ip_cidr",
        "SRC-IP-CIDR" => "source_ip_cidr",
        "PROCESS-NAME" => "process_name",
        "PROCESS-PATH" => "process_path",
        "NETWORK" => "network",
        "DST-PORT" => return port_condition(value, false),
        "SRC-PORT" => return port_condition(value, true),
        _ => return None,
    };
    Some((mapped.to_string(), Value::String(value.to_string())))
}

fn port_condition(value: &str, source: bool) -> Option<(String, Value)> {
    let raw = value.trim();
    if raw.is_empty() {
        return None;
    }
    if let Ok(port) = raw.parse::<u16>() {
        if port == 0 {
            return None;
        }
        let key = if source { "source_port" } else { "port" };
        return Some((key.to_string(), Value::from(port as i64)));
    }
    if raw.contains('-') || raw.contains(':') {
        let key = if source {
            "source_port_range"
        } else {
            "port_range"
        };
        return Some((key.to_string(), Value::String(raw.replace('-', ":"))));
    }
    None
}

fn typed_key(value: &Value) -> String {
    match value {
        Value::String(text) => format!("s:{}", text),
        Value::Number(number) => format!("i:{}", number),
        other => format!("v:{}", other),
    }
}

fn normalize_singbox_rule(rule: &Value, policy: &PolicyMap) -> Option<Value> {
    let mut object = rule.as_object()?.clone();
    strip_inbound(&mut object);
    let action = object
        .get("action")
        .and_then(|value| value.as_str())
        .map(str::to_string);
    let target = object
        .get("outbound")
        .and_then(|value| value.as_str())
        .map(str::to_string);
    match action.as_deref() {
        Some("route") | Some("bypass") | None => {
            let action_name = action.clone().unwrap_or_else(|| "route".to_string());
            if let Some(raw) = target {
                let target = policy.target(&raw);
                apply_target(&mut object, target, &action_name);
            } else if action_name == "route" {
                apply_target(
                    &mut object,
                    Target::Outbound(GROUP_SELECT.to_string()),
                    "route",
                );
            }
        }
        Some("reject") | Some("reject-drop") | Some("hijack-dns") | Some("sniff")
        | Some("resolve") | Some("route-options") => {
            object.remove("outbound");
        }
        Some(_) => {}
    }
    Some(Value::Object(object))
}

fn strip_inbound(object: &mut Map<String, Value>) {
    object.remove("inbound");
    if let Some(Value::Array(rules)) = object.get_mut("rules") {
        for rule in rules {
            if let Some(rule) = rule.as_object_mut() {
                strip_inbound(rule);
            }
        }
    }
}

pub fn collect_rule_set_tags(rules: &[Value]) -> HashSet<String> {
    let mut tags = HashSet::new();
    for rule in rules {
        collect_rule_set_tags_in(rule, &mut tags);
    }
    tags
}

pub fn remap_rule_set_tags(rules: &mut [Value], mapping: &HashMap<String, String>) {
    for rule in rules {
        remap_rule_set_tags_in(rule, mapping);
    }
}

fn remap_rule_set_tags_in(rule: &mut Value, mapping: &HashMap<String, String>) {
    let Some(object) = rule.as_object_mut() else {
        return;
    };
    if let Some(value) = object.get_mut("rule_set") {
        match value {
            Value::String(tag) => {
                if let Some(mapped) = mapping.get(tag) {
                    *tag = mapped.clone();
                }
            }
            Value::Array(items) => {
                for item in items {
                    if let Some(tag) = item.as_str() {
                        if let Some(mapped) = mapping.get(tag) {
                            *item = Value::String(mapped.clone());
                        }
                    }
                }
            }
            _ => {}
        }
    }
    if let Some(Value::Array(nested)) = object.get_mut("rules") {
        for item in nested {
            remap_rule_set_tags_in(item, mapping);
        }
    }
}

fn collect_rule_set_tags_in(rule: &Value, tags: &mut HashSet<String>) {
    let Some(object) = rule.as_object() else {
        return;
    };
    match object.get("rule_set") {
        Some(Value::String(tag)) => {
            tags.insert(tag.clone());
        }
        Some(Value::Array(items)) => {
            for item in items {
                if let Some(tag) = item.as_str() {
                    tags.insert(tag.to_string());
                }
            }
        }
        _ => {}
    }
    if let Some(Value::Array(nested)) = object.get("rules") {
        for item in nested {
            collect_rule_set_tags_in(item, tags);
        }
    }
}

pub fn build_dns_rules(route_rules: &[Value]) -> Vec<Value> {
    let mut result = Vec::new();
    let mut seen = HashSet::new();
    for rule in route_rules {
        let Some(object) = rule.as_object() else {
            continue;
        };
        let action = object
            .get("action")
            .and_then(|value| value.as_str())
            .unwrap_or("route");
        let reject = action == "reject" || action == "reject-drop";
        let direct = action == "route"
            && object
                .get("outbound")
                .and_then(|value| value.as_str())
                .map(|tag| tag == DIRECT)
                .unwrap_or(false);
        if !reject && !direct {
            continue;
        }
        let mut dns = Map::new();
        let mut valid = true;
        let mut has_domain = false;
        for (key, value) in object {
            if key == "action" || key == "outbound" {
                continue;
            }
            if !matches!(
                key.as_str(),
                "domain" | "domain_suffix" | "domain_keyword" | "domain_regex"
            ) {
                valid = false;
                break;
            }
            let Some(values) = string_values(value) else {
                valid = false;
                break;
            };
            if values.is_empty() {
                valid = false;
                break;
            }
            has_domain = true;
            dns.insert(key.clone(), Value::Array(values));
        }
        if !valid || !has_domain {
            continue;
        }
        if reject {
            dns.insert("action".to_string(), Value::String("reject".to_string()));
        } else {
            dns.insert("action".to_string(), Value::String("route".to_string()));
            dns.insert("server".to_string(), Value::String("local".to_string()));
        }
        let value = Value::Object(dns);
        if seen.insert(value.to_string()) {
            result.push(value);
        }
    }
    result
}

fn string_values(value: &Value) -> Option<Vec<Value>> {
    match value {
        Value::String(text) => Some(vec![Value::String(text.clone())]),
        Value::Array(items) if items.iter().all(|item| item.is_string()) => Some(items.clone()),
        _ => None,
    }
}
