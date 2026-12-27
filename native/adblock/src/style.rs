//! Writes the selectors and styles a list asks for as one style sheet.
//!
//! A browser drops a whole rule when it does not know one selector in it. So selectors made only of
//! parts every WebView knows share a rule, and anything newer or unusual gets a rule of its own.

use adblock::cosmetic_filter_cache::ProceduralOrActionFilter;
use adblock::filters::cosmetic::{CosmeticFilterAction, CosmeticFilterOperator};
use std::collections::BTreeSet;

const HIDE: &str = "{display:none!important}\n";

/// Selectors in one shared rule. Few enough that the browser never has to split the rule itself.
const SHARED: usize = 200;

/// Selectors for the page itself. No list may hide it, whatever a slip in a line says.
const PAGE_ITSELF: [&str; 5] = ["*", "html", "body", ":root", "html > body"];

/// A rule set for every selector in [selectors] to be hidden.
pub fn hide_sheet<'a>(selectors: impl IntoIterator<Item = &'a str>) -> String {
    let mut plain = BTreeSet::new();
    let mut special = BTreeSet::new();
    for selector in selectors {
        if selector.split(',').any(|part| PAGE_ITSELF.contains(&part.trim())) {
            continue;
        }
        if is_plain(selector) {
            plain.insert(selector);
        } else if is_contained(selector) {
            special.insert(selector);
        }
    }
    let mut css = String::new();
    let plain: Vec<&str> = plain.into_iter().collect();
    for group in plain.chunks(SHARED) {
        css.push_str(&group.join(","));
        css.push_str(HIDE);
    }
    for selector in special {
        css.push_str(selector);
        css.push_str(HIDE);
    }
    css
}

/// The rules among [actions] that plain CSS can do: hiding, removing (shown as hiding) and styling.
/// Each is the engine's JSON for one rule. The rest need script on the page and are left out.
pub fn action_sheet<'a>(actions: impl IntoIterator<Item = &'a str>) -> String {
    let mut hidden = BTreeSet::new();
    let mut styled = BTreeSet::new();
    for action in actions {
        let Ok(rule) = serde_json::from_str::<ProceduralOrActionFilter>(action) else {
            continue;
        };
        let [CosmeticFilterOperator::CssSelector(selector)] = &rule.selector[..] else {
            continue;
        };
        match rule.action {
            None | Some(CosmeticFilterAction::Remove) => {
                hidden.insert(selector.clone());
            }
            Some(CosmeticFilterAction::Style(style)) => {
                if is_contained(selector) && is_safe_style(&style) {
                    styled.insert(format!("{selector}{{{style}}}\n"));
                }
            }
            Some(_) => {}
        }
    }
    let mut css = hide_sheet(hidden.iter().map(String::as_str));
    css.extend(styled);
    css
}

/// Whether every browser that runs Crux knows all parts of [selector]: tags, classes, ids,
/// attributes and the ways to join them, with nothing escaped and no `:something`.
fn is_plain(selector: &str) -> bool {
    let mut quoted = false;
    for c in selector.chars() {
        match c {
            '"' => quoted = !quoted,
            '\\' | '\n' | '\r' => return false,
            _ if quoted => {}
            'a'..='z' | 'A'..='Z' | '0'..='9' => {}
            ' ' | '_' | '-' | '.' | '#' | '[' | ']' | '=' | '^' | '$' | '*' | '~' | '>' | '+' | ',' => {}
            _ => return false,
        }
    }
    !quoted && !selector.trim().is_empty()
}

/// Whether [selector] stays inside its own rule: braces only inside quotes, and the quotes closed.
/// The engine has checked it already; this guards the one place where it would matter.
fn is_contained(selector: &str) -> bool {
    let mut quote = None;
    let mut escaped = false;
    for c in selector.chars() {
        if escaped {
            escaped = false;
            continue;
        }
        match (c, quote) {
            ('\n' | '\r', _) => return false,
            ('\\', _) => escaped = true,
            ('"' | '\'', None) => quote = Some(c),
            (_, Some(open)) if c == open => quote = None,
            ('{' | '}' | ';' | '@', None) => return false,
            _ => {}
        }
    }
    quote.is_none() && !escaped && !selector.trim().is_empty()
}

/// The engine refuses `url(`, `image-set(`, escapes and comments in a style, but not a closing brace,
/// which would let one rule start another for the whole page.
fn is_safe_style(style: &str) -> bool {
    !style.trim().is_empty()
        && !style.contains(['{', '}', '<', '@', '\\', '\n', '\r'])
        && style.matches('"').count() % 2 == 0
        && style.matches('\'').count() % 2 == 0
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn plain_selectors_share_a_rule_and_others_get_their_own() {
        let css = hide_sheet([".ad", "#top > .banner", "div:has(> .ad)", "a[href^=\"https://x.example/\"]"]);
        assert_eq!(
            css,
            "#top > .banner,.ad,a[href^=\"https://x.example/\"]{display:none!important}\n\
             div:has(> .ad){display:none!important}\n"
        );
    }

    #[test]
    fn long_lists_are_split_into_several_rules() {
        let many: Vec<String> = (0..450).map(|i| format!(".ad{i}")).collect();
        let css = hide_sheet(many.iter().map(String::as_str));
        assert_eq!(css.lines().count(), 3);
        assert_eq!(css.matches(".ad").count(), 450);
    }

    #[test]
    fn nothing_to_hide_gives_no_text() {
        assert_eq!(hide_sheet([]), "");
        assert_eq!(hide_sheet(["", "  "]), "");
        assert_eq!(action_sheet([]), "");
    }

    #[test]
    fn a_selector_that_leaves_its_rule_is_refused() {
        for bad in ["a{color:red}b", "a}b", "a;b", "@import x", "a[b=\"c]", "a\nb", "a\\"] {
            assert_eq!(hide_sheet([bad]), "", "{bad}");
        }
        assert!(hide_sheet(["a[style=\"{x}\"]"]).starts_with("a[style=\"{x}\"]{display"));
        assert!(hide_sheet(["#\\31 23"]).starts_with("#\\31 23{display"));
    }

    fn action(selector: &str, action: Option<CosmeticFilterAction>) -> String {
        serde_json::to_string(&ProceduralOrActionFilter {
            selector: vec![CosmeticFilterOperator::CssSelector(selector.to_string())],
            action,
        })
        .unwrap()
    }

    #[test]
    fn styles_and_removals_become_css() {
        let style = action("body", Some(CosmeticFilterAction::Style("overflow: auto !important".into())));
        let remove = action(".overlay", Some(CosmeticFilterAction::Remove));
        assert_eq!(
            action_sheet([style.as_str(), remove.as_str()]),
            ".overlay{display:none!important}\nbody{overflow: auto !important}\n"
        );
    }

    #[test]
    fn rules_that_need_script_are_left_out() {
        let class = action("body", Some(CosmeticFilterAction::RemoveClass("locked".into())));
        let attr = action("body", Some(CosmeticFilterAction::RemoveAttr("style".into())));
        let text = serde_json::to_string(&ProceduralOrActionFilter {
            selector: vec![
                CosmeticFilterOperator::CssSelector("div".into()),
                CosmeticFilterOperator::HasText("Ad".into()),
            ],
            action: None,
        })
        .unwrap();
        assert_eq!(action_sheet([class.as_str(), attr.as_str(), text.as_str(), "not json"]), "");
    }

    #[test]
    fn a_style_cannot_start_a_rule_of_its_own() {
        for bad in [
            "color:red} html{display:none",
            "color:red;} @import 'x",
            "content:\"</style>",
            "content:'",
            " ",
        ] {
            let rule = action("body", Some(CosmeticFilterAction::Style(bad.into())));
            assert_eq!(action_sheet([rule.as_str()]), "", "{bad}");
        }
    }
}
