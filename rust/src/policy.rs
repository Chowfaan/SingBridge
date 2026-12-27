use crate::model::{
    GroupKind, ParsedConfig, SourceGroup, DIRECT, GROUP_AUTO, GROUP_MANUAL, GROUP_SELECT,
};
use crate::nodes::NodeSourceIndex;
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Role {
    Main,
    Auto,
    Manual,
    Direct,
    Reject,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Target {
    Outbound(String),
    Reject,
    HijackDns,
}

pub struct PolicyMap {
    roles: HashMap<String, Role>,
    alias: HashMap<String, String>,
    node_tags: HashSet<String>,
    direct_tags: HashSet<String>,
    reject_tags: HashSet<String>,
    dns_tags: HashSet<String>,
}

impl PolicyMap {
    pub fn new(config: &ParsedConfig, nodes: &NodeSourceIndex) -> Self {
        let mut groups: HashMap<&str, &SourceGroup> = HashMap::new();
        for group in &config.groups {
            groups.entry(group.name.as_str()).or_insert(group);
        }
        let mut roles = HashMap::new();
        for group in &config.groups {
            let mut seen = HashSet::new();
            let role = classify_group(&group.name, &groups, nodes, config, &mut seen);
            roles.insert(group.name.clone(), role);
        }
        Self {
            roles,
            alias: nodes.alias.clone(),
            node_tags: nodes.tags.clone(),
            direct_tags: config.direct_tags.clone(),
            reject_tags: config.reject_tags.clone(),
            dns_tags: config.dns_tags.clone(),
        }
    }

    pub fn target(&self, raw: &str) -> Target {
        let name = raw.trim();
        if name.is_empty() {
            return Target::Outbound(GROUP_SELECT.to_string());
        }
        if self.is_direct(name) {
            return Target::Outbound(DIRECT.to_string());
        }
        if self.is_reject(name) {
            return Target::Reject;
        }
        if self.is_dns(name) {
            return Target::HijackDns;
        }
        if let Some(alias) = self.alias.get(name) {
            if self.node_tags.contains(alias) {
                return Target::Outbound(alias.clone());
            }
        }
        if self.node_tags.contains(name) {
            return Target::Outbound(name.to_string());
        }
        match self.roles.get(name) {
            Some(Role::Auto) => Target::Outbound(GROUP_AUTO.to_string()),
            Some(Role::Manual) => Target::Outbound(GROUP_MANUAL.to_string()),
            Some(Role::Direct) => Target::Outbound(DIRECT.to_string()),
            Some(Role::Reject) => Target::Reject,
            Some(Role::Main) | None => Target::Outbound(GROUP_SELECT.to_string()),
        }
    }

    fn is_direct(&self, name: &str) -> bool {
        name.eq_ignore_ascii_case(DIRECT) || self.direct_tags.contains(name)
    }

    fn is_reject(&self, name: &str) -> bool {
        name.eq_ignore_ascii_case("REJECT")
            || name.eq_ignore_ascii_case("REJECT-DROP")
            || name.eq_ignore_ascii_case("block")
            || self.reject_tags.contains(name)
    }

    fn is_dns(&self, name: &str) -> bool {
        name.eq_ignore_ascii_case("dns") || self.dns_tags.contains(name)
    }
}

fn classify_group(
    name: &str,
    groups: &HashMap<&str, &SourceGroup>,
    nodes: &NodeSourceIndex,
    config: &ParsedConfig,
    seen: &mut HashSet<String>,
) -> Role {
    if !seen.insert(name.to_string()) {
        return Role::Main;
    }
    let role = match groups.get(name).copied() {
        Some(group) => match group.kind {
            GroupKind::UrlTest | GroupKind::Fallback | GroupKind::LoadBalance => Role::Auto,
            GroupKind::Selector | GroupKind::Other => {
                classify_selector(group, groups, nodes, config, seen)
            }
        },
        None => role_for_name(name, groups, nodes, config, seen),
    };
    seen.remove(name);
    role
}

fn classify_selector(
    group: &SourceGroup,
    groups: &HashMap<&str, &SourceGroup>,
    nodes: &NodeSourceIndex,
    config: &ParsedConfig,
    seen: &mut HashSet<String>,
) -> Role {
    let name = group.name.as_str();
    let lower = name.to_ascii_lowercase();
    if lower.contains("direct")
        || name.contains("直连")
        || name.contains("直出")
        || lower.contains("domestic")
        || name.contains("国内")
    {
        return Role::Direct;
    }
    if lower.contains("reject")
        || lower.contains("block")
        || name.contains("拦截")
        || name.contains("屏蔽")
        || name.contains("广告")
        || name.contains("拒绝")
    {
        return Role::Reject;
    }
    if lower.contains("manual") || name.contains("手动") {
        return Role::Manual;
    }
    if lower.contains("auto")
        || lower.contains("url-test")
        || lower.contains("urltest")
        || lower.contains("fallback")
        || lower.contains("load-balance")
        || name.contains("自动")
        || name.contains("故障")
        || name.contains("负载")
    {
        return Role::Auto;
    }
    if config.final_target.as_deref() == Some(name) {
        return Role::Main;
    }
    if lower.contains("proxy")
        || lower.contains("select")
        || name.contains("节点选择")
        || name.contains("代理")
        || name.contains("漏网")
        || name.contains("选择")
        || lower.contains("final")
    {
        return Role::Main;
    }
    let member = group
        .default
        .as_deref()
        .or_else(|| group.members.first().map(String::as_str));
    match member {
        Some(member) => role_for_name(member, groups, nodes, config, seen),
        None => Role::Main,
    }
}

fn role_for_name(
    name: &str,
    groups: &HashMap<&str, &SourceGroup>,
    nodes: &NodeSourceIndex,
    config: &ParsedConfig,
    seen: &mut HashSet<String>,
) -> Role {
    let lower = name.to_ascii_lowercase();
    if lower == "direct" || config.direct_tags.contains(name) {
        return Role::Direct;
    }
    if lower == "reject"
        || lower == "reject-drop"
        || lower == "block"
        || config.reject_tags.contains(name)
    {
        return Role::Reject;
    }
    if lower == "dns" || config.dns_tags.contains(name) {
        return Role::Main;
    }
    if let Some(alias) = nodes.alias.get(name) {
        if nodes.tags.contains(alias) {
            return Role::Main;
        }
    }
    if nodes.tags.contains(name) {
        return Role::Main;
    }
    if groups.contains_key(name) {
        return classify_group(name, groups, nodes, config, seen);
    }
    Role::Main
}

pub fn universal_groups(node_tags: &[String], test_url: Option<&str>) -> Vec<Value> {
    let nodes: Vec<Value> = node_tags
        .iter()
        .map(|tag| Value::String(tag.clone()))
        .collect();
    let url = test_url.unwrap_or("http://www.gstatic.com/generate_204");
    vec![
        json!({
            "type": "selector",
            "tag": GROUP_SELECT,
            "outbounds": [GROUP_AUTO, GROUP_MANUAL, DIRECT],
            "default": GROUP_AUTO,
        }),
        json!({
            "type": "urltest",
            "tag": GROUP_AUTO,
            "outbounds": nodes.clone(),
            "url": url,
            "interval": "3m",
            "tolerance": 50,
            "idle_timeout": "30m",
        }),
        json!({
            "type": "selector",
            "tag": GROUP_MANUAL,
            "outbounds": nodes,
        }),
    ]
}
