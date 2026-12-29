use crate::model::{is_reserved_tag, Node};
use serde_json::Value;
use std::collections::{HashMap, HashSet};

pub struct NodeSet {
    pub nodes: Vec<Node>,
    pub tags: Vec<String>,
}

pub struct NodeSourceIndex {
    pub alias: HashMap<String, String>,
    pub tags: HashSet<String>,
}

pub struct MergedNodes {
    pub node_set: NodeSet,
    pub sources: Vec<NodeSourceIndex>,
}

pub fn merge_sources(sources: Vec<Vec<Node>>) -> MergedNodes {
    let mut nodes = Vec::new();
    let mut tags = Vec::new();
    let mut used = HashSet::new();
    let mut exact: HashMap<(String, String), String> = HashMap::new();
    let mut indexes = Vec::new();
    for raw_nodes in sources {
        let mut alias = HashMap::new();
        let mut source_tags = HashSet::new();
        for node in raw_nodes {
            let raw_tag = node_name(&node);
            let key = (raw_tag.clone(), content_key(&node.value));
            if let Some(existing) = exact.get(&key) {
                alias.entry(raw_tag).or_insert_with(|| existing.clone());
                source_tags.insert(existing.clone());
                continue;
            }
            let tag = unique_tag(&raw_tag, &used);
            let mut value = node.value;
            if let Some(object) = value.as_object_mut() {
                object.insert("tag".to_string(), Value::String(tag.clone()));
            }
            used.insert(tag.clone());
            exact.insert(key, tag.clone());
            alias.entry(raw_tag).or_insert_with(|| tag.clone());
            source_tags.insert(tag.clone());
            nodes.push(Node {
                tag: tag.clone(),
                value,
                endpoint: node.endpoint,
            });
            tags.push(tag);
        }
        indexes.push(NodeSourceIndex {
            alias,
            tags: source_tags,
        });
    }
    MergedNodes {
        node_set: NodeSet { nodes, tags },
        sources: indexes,
    }
}

fn node_name(node: &Node) -> String {
    let raw_tag = node.tag.trim();
    if !raw_tag.is_empty() {
        return raw_tag.to_string();
    }
    node.value
        .get("tag")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|value| !value.is_empty())
        .map(str::to_string)
        .unwrap_or_else(|| fallback_tag(&node.value))
}

fn unique_tag(raw: &str, used: &HashSet<String>) -> String {
    let base = if is_reserved_tag(raw) {
        format!("{}-节点", raw)
    } else {
        raw.to_string()
    };
    if !used.contains(&base) && !is_reserved_tag(&base) {
        return base;
    }
    let mut index = 2;
    loop {
        let candidate = format!("{}-{}", base, index);
        if !used.contains(&candidate) && !is_reserved_tag(&candidate) {
            return candidate;
        }
        index += 1;
    }
}

fn fallback_tag(value: &Value) -> String {
    let kind = value
        .get("type")
        .and_then(Value::as_str)
        .unwrap_or("node");
    let server = value
        .get("server")
        .and_then(Value::as_str)
        .unwrap_or("");
    if server.is_empty() {
        format!("{}-node", kind)
    } else {
        format!("{}-{}", kind, server)
    }
}

fn content_key(value: &Value) -> String {
    match value.as_object() {
        Some(object) => {
            let mut content = object.clone();
            content.remove("tag");
            serde_json::to_string(&Value::Object(content)).unwrap_or_default()
        }
        None => value.to_string(),
    }
}
