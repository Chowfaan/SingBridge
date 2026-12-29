use crate::input;
use crate::log;
use crate::model::ParsedConfig;
use crate::nodes;
use crate::output;
use crate::policy::PolicyMap;
use crate::route;
use crate::util::as_str_val;
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};
use std::time::Instant;

pub fn convert_many(texts: &[&str], china: &[String], port: u16) -> Result<String, String> {
    if texts.is_empty() {
        return Err("no subscriptions".to_string());
    }
    let started = Instant::now();
    let mut parsed_sources = Vec::with_capacity(texts.len());
    let mut raw_nodes = Vec::with_capacity(texts.len());
    let mut node_count = 0usize;
    let mut group_count = 0usize;
    for (index, text) in texts.iter().enumerate() {
        let mut parsed = input::parse(text)
            .map_err(|error| format!("订阅 {}: {}", index + 1, error))?;
        node_count += parsed.nodes.len();
        group_count += parsed.groups.len();
        raw_nodes.push(std::mem::take(&mut parsed.nodes));
        parsed_sources.push(parsed);
    }
    log(&format!(
        "阶段[提取配置] {}ms 订阅={} 节点={} 分组={}",
        started.elapsed().as_millis(),
        parsed_sources.len(),
        node_count,
        group_count
    ));

    let node_started = Instant::now();
    let merged = nodes::merge_sources(raw_nodes);
    if merged.node_set.nodes.is_empty() {
        return Err("no supported proxy nodes in subscription".to_string());
    }
    log(&format!(
        "阶段[节点整理] {}ms 节点={}",
        node_started.elapsed().as_millis(),
        merged.node_set.nodes.len()
    ));

    let rule_started = Instant::now();
    let mut rules = Vec::new();
    let mut seen_rules = HashSet::new();
    let mut skipped = 0usize;
    let mut rule_sets = RuleSetRegistry::new();
    let mut test_url: Option<String> = None;
    for (parsed, source_nodes) in parsed_sources.iter().zip(merged.sources.iter()) {
        let policy = PolicyMap::new(parsed, source_nodes);
        let rule_output = route::convert_rules(parsed, &policy, !china.is_empty());
        skipped += rule_output.skipped;
        let definitions =
            build_rule_sets(parsed, &rule_output.rules, !china.is_empty(), port)?;
        let mapping = rule_sets.add(definitions);
        let mut source_rules = rule_output.rules;
        route::remap_rule_set_tags(&mut source_rules, &mapping);
        for rule in source_rules {
            if seen_rules.insert(rule.to_string()) {
                rules.push(rule);
            }
        }
        if test_url.is_none() {
            test_url = parsed.test_url.clone();
        }
    }
    log(&format!(
        "阶段[规则转换] {}ms 规则={} 跳过={}",
        rule_started.elapsed().as_millis(),
        rules.len(),
        skipped
    ));
    let definitions = rule_sets.into_vec();
    let dns_rules = route::build_dns_rules(&rules);
    let config = output::assemble(
        &merged.node_set,
        rules,
        dns_rules,
        definitions,
        test_url.as_deref(),
    );
    let serialized = serde_json::to_string_pretty(&config).map_err(|error| error.to_string())?;
    log(&format!(
        "阶段[输出组装] 节点={} 策略组=3",
        merged.node_set.nodes.len()
    ));
    Ok(serialized)
}

struct RuleSetRegistry {
    order: Vec<String>,
    definitions: HashMap<String, Value>,
    by_signature: HashMap<String, String>,
}

impl RuleSetRegistry {
    fn new() -> Self {
        Self {
            order: Vec::new(),
            definitions: HashMap::new(),
            by_signature: HashMap::new(),
        }
    }

    fn add(&mut self, definitions: Vec<Value>) -> HashMap<String, String> {
        let mut mapping = HashMap::new();
        for mut value in definitions {
            let (original, signature) = {
                let Some(object) = value.as_object_mut() else {
                    continue;
                };
                let Some(original) = as_str_val(object.get("tag")) else {
                    continue;
                };
                let mut content = object.clone();
                content.remove("tag");
                (original, Value::Object(content).to_string())
            };
            if let Some(existing) = self.by_signature.get(&signature) {
                mapping.insert(original, existing.clone());
                continue;
            }
            let tag = unique_rule_set_tag(&original, &self.definitions);
            if let Some(object) = value.as_object_mut() {
                object.insert("tag".to_string(), Value::String(tag.clone()));
            }
            self.by_signature.insert(signature, tag.clone());
            self.definitions.insert(tag.clone(), value);
            self.order.push(tag.clone());
            mapping.insert(original, tag);
        }
        mapping
    }

    fn into_vec(self) -> Vec<Value> {
        self.order
            .into_iter()
            .filter_map(|tag| self.definitions.get(&tag).cloned())
            .collect()
    }
}

fn unique_rule_set_tag(base: &str, definitions: &HashMap<String, Value>) -> String {
    if !definitions.contains_key(base) {
        return base.to_string();
    }
    let mut index = 2;
    loop {
        let candidate = format!("{}-{}", base, index);
        if !definitions.contains_key(&candidate) {
            return candidate;
        }
        index += 1;
    }
}

fn build_rule_sets(
    parsed: &ParsedConfig,
    rules: &[Value],
    china_available: bool,
    port: u16,
) -> Result<Vec<Value>, String> {
    let referenced: HashSet<String> = route::collect_rule_set_tags(rules);
    let mut definitions: HashMap<String, Value> = HashMap::new();
    let mut order = Vec::new();
    for rule_set in &parsed.rule_sets {
        let Some(object) = rule_set.as_object() else {
            continue;
        };
        let Some(tag) = as_str_val(object.get("tag")) else {
            continue;
        };
        if !referenced.contains(&tag) {
            continue;
        }
        if !definitions.contains_key(&tag) {
            order.push(tag.clone());
        }
        definitions.insert(tag.clone(), sanitize_rule_set(rule_set, port));
    }
    if referenced.contains("cn") && !definitions.contains_key("cn") {
        if !china_available {
            return Err("rule-set not found: cn".to_string());
        }
        order.push("cn".to_string());
        definitions.insert("cn".to_string(), china_rule_set(port));
    }
    for tag in &referenced {
        if !definitions.contains_key(tag) {
            return Err(format!("rule-set not found: {}", tag));
        }
    }
    let mut output = Vec::new();
    for tag in order {
        if let Some(value) = definitions.get(&tag) {
            output.push(value.clone());
        }
    }
    Ok(output)
}

fn sanitize_rule_set(value: &Value, port: u16) -> Value {
    let mut object = value.as_object().cloned().unwrap_or_default();
    object.remove("http_client");
    object.remove("download_detour");
    if let Some(Value::String(url)) = object.get("url").cloned() {
        if (url.contains("127.0.0.1") || url.contains("localhost")) && url.ends_with("/cn.json") {
            object.insert(
                "url".to_string(),
                Value::String(format!("http://127.0.0.1:{}/cn.json", port)),
            );
        }
    }
    if object.contains_key("url") {
        object.insert(
            "http_client".to_string(),
            Value::String("direct".to_string()),
        );
    }
    Value::Object(object)
}

fn china_rule_set(port: u16) -> Value {
    json!({
        "type": "remote",
        "tag": "cn",
        "format": "source",
        "url": format!("http://127.0.0.1:{}/cn.json", port),
        "http_client": "direct",
    })
}
