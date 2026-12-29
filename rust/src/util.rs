use serde_json::{Map, Value};

pub(crate) fn as_str_val(value: Option<&Value>) -> Option<String> {
    match value {
        None | Some(Value::Null) => None,
        Some(Value::String(text)) => Some(text.clone()),
        Some(Value::Bool(flag)) => Some(flag.to_string()),
        Some(Value::Number(number)) => Some(number.to_string()),
        Some(other) => Some(other.to_string()),
    }
}

pub(crate) fn as_map(value: Option<&Value>) -> Option<&Map<String, Value>> {
    value.and_then(|item| item.as_object())
}

pub(crate) fn map_list(value: Option<&Value>) -> Result<Vec<&Map<String, Value>>, String> {
    let mut out = Vec::new();
    if let Some(Value::Array(items)) = value {
        for item in items {
            if item.is_null() {
                continue;
            }
            match item.as_object() {
                Some(map) => out.push(map),
                None => return Err("expected map".to_string()),
            }
        }
    }
    Ok(out)
}

pub(crate) fn string_list(value: Option<&Value>) -> Vec<String> {
    let mut out = Vec::new();
    if let Some(Value::Array(items)) = value {
        for item in items {
            if item.is_null() {
                continue;
            }
            if let Some(text) = as_str_val(Some(item)) {
                out.push(text);
            }
        }
    }
    out
}

pub(crate) fn int_of_opt(value: Option<&Value>) -> Option<i32> {
    match value {
        Some(Value::Number(number)) => number
            .as_i64()
            .map(|v| v as i32)
            .or_else(|| number.as_f64().map(|v| v as i32)),
        Some(Value::String(text)) => text.trim().parse::<i32>().ok(),
        _ => None,
    }
}

pub(crate) fn int_of(value: Option<&Value>) -> i32 {
    int_of_opt(value).unwrap_or(0)
}

pub(crate) fn bool_of(value: Option<&Value>) -> bool {
    match value {
        Some(Value::Bool(flag)) => *flag,
        Some(Value::String(text)) => text.eq_ignore_ascii_case("true"),
        Some(Value::Null) | None => false,
        Some(other) => other.to_string().eq_ignore_ascii_case("true"),
    }
}

pub(crate) fn rate_mbps(value: Option<&Value>) -> Option<i32> {
    let text = as_str_val(value)?;
    let trimmed = text.trim();
    if trimmed.is_empty() {
        return None;
    }
    if let Ok(number) = trimmed.parse::<i32>() {
        return Some(number);
    }
    let mut parts = trimmed.split_whitespace();
    let number = parts.next()?.parse::<f64>().ok()?;
    let unit = parts.next().unwrap_or("Mbps");
    let lower = unit.to_ascii_lowercase();
    let bits = if unit.contains('B') { 8.0 } else { 1.0 };
    let scale = if lower.starts_with('k') {
        1.0 / 1000.0
    } else if lower.starts_with('g') {
        1000.0
    } else if lower.starts_with('t') {
        1_000_000.0
    } else {
        1.0
    };
    let mbps = (number * scale * bits).round() as i32;
    Some(mbps.max(1))
}

pub(crate) fn headers_to_json(headers: &Map<String, Value>) -> Value {
    let mut out = Map::new();
    for (key, value) in headers {
        out.insert(key.clone(), value.clone());
    }
    Value::Object(out)
}

pub(crate) fn put_opt(map: &mut Map<String, Value>, key: &str, value: Option<Value>) {
    if let Some(value) = value {
        map.insert(key.to_string(), value);
    }
}
