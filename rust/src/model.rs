use serde_json::Value;
use std::collections::HashSet;

pub const DIRECT: &str = "DIRECT";
pub const REJECT: &str = "REJECT";
pub const GROUP_SELECT: &str = "节点选择";
pub const GROUP_AUTO: &str = "自动选择";
pub const GROUP_MANUAL: &str = "手动选择";

pub fn is_reserved_tag(tag: &str) -> bool {
    tag == GROUP_SELECT
        || tag == GROUP_AUTO
        || tag == GROUP_MANUAL
        || tag.eq_ignore_ascii_case(DIRECT)
        || tag.eq_ignore_ascii_case(REJECT)
        || tag.eq_ignore_ascii_case("REJECT-DROP")
        || tag.eq_ignore_ascii_case("block")
        || tag.eq_ignore_ascii_case("dns")
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum GroupKind {
    Selector,
    UrlTest,
    Fallback,
    LoadBalance,
    Other,
}

impl GroupKind {
    pub fn from_clash(value: &str) -> Self {
        match value {
            "select" => Self::Selector,
            "url-test" => Self::UrlTest,
            "fallback" => Self::Fallback,
            "load-balance" => Self::LoadBalance,
            _ => Self::Other,
        }
    }

    pub fn from_singbox(value: &str) -> Self {
        match value {
            "selector" => Self::Selector,
            "urltest" => Self::UrlTest,
            _ => Self::Other,
        }
    }
}

#[derive(Clone, Debug)]
pub struct SourceGroup {
    pub name: String,
    pub kind: GroupKind,
    pub members: Vec<String>,
    pub default: Option<String>,
}

#[derive(Clone, Debug)]
pub struct Node {
    pub tag: String,
    pub value: Value,
    pub endpoint: bool,
}

#[derive(Clone, Debug)]
pub enum ParsedRules {
    Clash(Vec<String>),
    SingBox(Vec<Value>),
    None,
}

#[derive(Clone, Debug)]
pub struct ParsedConfig {
    pub nodes: Vec<Node>,
    pub groups: Vec<SourceGroup>,
    pub rules: ParsedRules,
    pub rule_sets: Vec<Value>,
    pub final_target: Option<String>,
    pub test_url: Option<String>,
    pub direct_tags: HashSet<String>,
    pub reject_tags: HashSet<String>,
    pub dns_tags: HashSet<String>,
}

impl ParsedConfig {
    pub fn new() -> Self {
        let mut direct_tags = HashSet::new();
        direct_tags.insert(DIRECT.to_string());
        let mut reject_tags = HashSet::new();
        for tag in [REJECT, "REJECT-DROP", "block"] {
            reject_tags.insert(tag.to_string());
        }
        let mut dns_tags = HashSet::new();
        dns_tags.insert("dns".to_string());
        Self {
            nodes: Vec::new(),
            groups: Vec::new(),
            rules: ParsedRules::None,
            rule_sets: Vec::new(),
            final_target: None,
            test_url: None,
            direct_tags,
            reject_tags,
            dns_tags,
        }
    }
}
