//! Gets a filter list ready for the engine.
//!
//! uBlock Origin's lists hold parts meant for one browser only, between `!#if`, `!#else` and
//! `!#endif`. The engine reads those marks as comments and would apply both sides, for example a rule
//! for Firefox next to its replacement for Chromium. So the parts that are not for us are taken out
//! here. Conditions are read as uBlock Origin reads them (`utils.preparser` in its
//! static-filtering-parser.js), with one difference: where a condition holds a word we do not know,
//! uBlock Origin keeps both sides and we keep neither, because a rule meant for another browser can
//! break a page and a missing one only shows an advert.

use std::borrow::Cow;

/// The side of an open `!#if` the lines belong to just now.
#[derive(Clone, Copy, PartialEq)]
enum Side {
    ForUs,
    ForOthers,
    /// The condition cannot be judged, so neither side is kept.
    Unknown,
}

/// The list with only the lines meant for a Chromium browser on a phone, one per line.
pub fn prepare(list: &str) -> String {
    let mut open: Vec<Side> = Vec::new();
    let mut out = String::with_capacity(list.len());
    for line in list.lines() {
        if let Some(directive) = line.strip_prefix("!#")
            && follow(directive, &mut open)
        {
            continue;
        }
        if open.iter().any(|side| *side != Side::ForUs) || names_nothing(line) {
            continue;
        }
        out.push_str(&with_known_options(line));
        out.push('\n');
    }
    out
}

/// Opens, turns or closes a part. False when the line is some other comment.
fn follow(directive: &str, open: &mut Vec<Side>) -> bool {
    let end = directive
        .find(|c: char| !(c.is_ascii_alphanumeric() || c == '_'))
        .unwrap_or(directive.len());
    match &directive[..end] {
        "if" => open.push(match evaluate(&directive[end..]) {
            Some(true) => Side::ForUs,
            Some(false) => Side::ForOthers,
            None => Side::Unknown,
        }),
        "else" => {
            if let Some(side) = open.last_mut() {
                *side = match side {
                    Side::ForUs => Side::ForOthers,
                    Side::ForOthers => Side::ForUs,
                    Side::Unknown => Side::Unknown,
                };
            }
        }
        "endif" => {
            open.pop();
        }
        _ => return false,
    }
    true
}

/// The answer to a condition such as `(ext_ublock && !env_mobile)`, read from left to right, or
/// nothing when it cannot be judged.
fn evaluate(condition: &str) -> Option<bool> {
    let condition = condition.trim();
    let inner = condition
        .strip_prefix('(')
        .and_then(|rest| rest.strip_suffix(')'))
        .unwrap_or(condition);
    let mut words = inner.split_whitespace();
    let mut result = answer(words.next()?);
    while let Some(operator) = words.next() {
        let next = answer(words.next()?)?;
        result = match operator {
            "||" if result != Some(true) => Some(next),
            "&&" if result == Some(true) => Some(next),
            "||" | "&&" => result,
            _ => return None,
        };
    }
    result
}

fn answer(word: &str) -> Option<bool> {
    match word.strip_prefix('!') {
        Some(rest) => is_true_here(rest).map(|value| !value),
        None => is_true_here(word),
    }
}

/// What holds here: rules in uBlock Origin's own format, in a Chromium browser, on a phone. Response
/// bodies cannot be changed in a WebView (`cap_html_filtering`) and its addresses are not known
/// (`cap_ipaddress`), so those, like every other `cap_` word, are false.
fn is_true_here(word: &str) -> Option<bool> {
    match word {
        "ext_ublock" | "env_chromium" | "env_mobile" | "adguard_ext_chromium" | "adguard_ext_opera" => {
            Some(true)
        }
        "ext_ubol" | "ext_devbuild" | "ext_abp" | "env_brave" | "env_edge" | "env_firefox"
        | "env_legacy" | "env_mv3" | "env_safari" | "false" => Some(false),
        _ if word == "adguard" || word.starts_with("adguard_") => Some(false),
        _ if word.starts_with("cap_") => Some(false),
        _ => None,
    }
}

/// Whether a line has no address worth the name and no options, such as `||`, `@@` or `https://`. It
/// would block, or allow, every request there is. No list means that: it is a slip, or a line cut short.
fn names_nothing(line: &str) -> bool {
    let line = line.trim();
    if line.starts_with(['!', '[']) || line.contains(['#', '$']) {
        return false;
    }
    let address = line.trim_start_matches("@@").trim_matches(['|', '*', '^']);
    let word = address.trim_matches(['*', '/', '.', ':']);
    address.chars().count() < 3 || word.is_empty() || matches!(word, "http" | "https" | "ws" | "wss")
}

const DENYALLOW: &str = "denyallow=";

/// `denyallow=a.com|b.com` is the older way to write `to=~a.com|~b.com`. The engine knows only the
/// newer one and would drop the whole rule, so it is written the newer way.
fn with_known_options(line: &str) -> Cow<'_, str> {
    let Some(start) = line.find(DENYALLOW) else {
        return Cow::Borrowed(line);
    };
    let is_option = matches!(line[..start].chars().next_back(), Some('$' | ','));
    if !is_option || line.contains("##") {
        return Cow::Borrowed(line);
    }
    let rest = &line[start + DENYALLOW.len()..];
    let end = rest.find(',').unwrap_or(rest.len());
    let hosts: Vec<&str> = rest[..end].split('|').collect();
    let plain = hosts
        .iter()
        .all(|host| !host.is_empty() && !host.starts_with('~'));
    // With a `to=` of its own the two would have to be merged; no list does that today.
    if !plain || line.contains(",to=") || line.contains("$to=") {
        return Cow::Borrowed(line);
    }
    let to = hosts
        .iter()
        .map(|host| format!("~{host}"))
        .collect::<Vec<_>>()
        .join("|");
    Cow::Owned(format!("{}to={}{}", &line[..start], to, &rest[end..]))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn lines(list: &str) -> Vec<String> {
        prepare(list).lines().map(str::to_string).collect()
    }

    #[test]
    fn keeps_only_the_part_meant_for_chromium_on_a_phone() {
        let list = "||always.example^\n!#if env_firefox\n||firefox.example^\n!#else\n||other.example^\n!#endif\n\
                    !#if env_mobile\n||phone.example^\n!#endif\n||end.example^";
        assert_eq!(
            lines(list),
            ["||always.example^", "||other.example^", "||phone.example^", "||end.example^"]
        );
    }

    #[test]
    fn html_filtering_is_not_possible_so_the_replacement_is_kept() {
        let list = "!#if cap_html_filtering\na.example##^script:has-text(ads)\n!#else\na.example##+js(acs, ads)\n!#endif";
        assert_eq!(lines(list), ["a.example##+js(acs, ads)"]);
        assert_eq!(lines("!#if !cap_html_filtering\n##x\n!#endif"), ["##x"]);
        assert_eq!(lines("!#if cap_something_new\n##x\n!#endif"), Vec::<String>::new());
    }

    #[test]
    fn a_part_inside_a_part_is_out_when_either_is() {
        let list = "!#if env_firefox\n!#if env_mobile\ninner\n!#endif\nouter\n!#endif\nafter";
        assert_eq!(lines(list), ["after"]);
        let list = "!#if env_mobile\n!#if env_firefox\ninner\n!#else\nturned\n!#endif\nouter\n!#endif";
        assert_eq!(lines(list), ["turned", "outer"]);
    }

    #[test]
    fn a_condition_nobody_here_can_judge_leaves_both_sides_out() {
        for condition in [" env_next_year", " !env_next_year", " env_mobile && env_next_year", "", " env_mobile ^ ext_ublock"] {
            let list = format!("##first\n!#if{condition}\n##a\n!#else\n##b\n!#endif\n##last");
            assert_eq!(lines(&list), ["##first", "##last"], "{condition}");
        }
        // A part we could judge is out as well when it stands inside one we cannot.
        let list = "!#if env_next_year\n!#if env_mobile\n##a\n!#endif\n!#else\n!#if env_mobile\n##b\n!#endif\n!#endif\n##c";
        assert_eq!(lines(list), ["##c"]);
    }

    #[test]
    fn conditions_are_read_from_left_to_right() {
        assert_eq!(evaluate(" env_chromium "), Some(true));
        assert_eq!(evaluate("!env_chromium"), Some(false));
        assert_eq!(evaluate("(ext_ublock && env_mobile)"), Some(true));
        assert_eq!(evaluate("env_firefox || env_mobile"), Some(true));
        assert_eq!(evaluate("env_firefox && env_mobile"), Some(false));
        assert_eq!(evaluate("env_chromium && !env_mobile || ext_ublock"), Some(true));
        assert_eq!(
            evaluate("(adguard_app_windows || adguard_ext_chromium || adguard_ext_firefox)"),
            Some(true)
        );
        assert_eq!(evaluate("(!adguard_ext_chromium && !ext_ublock)"), Some(false));
        assert_eq!(evaluate("env_chromium ^ env_mobile"), None);
        assert_eq!(evaluate("env_chromium &&"), None);
        assert_eq!(evaluate("nobody_knows"), None);
        assert_eq!(evaluate(""), None);
    }

    #[test]
    fn stray_marks_and_other_comments_do_no_harm() {
        assert_eq!(lines("!#endif\n##a\n!#else\n##b"), ["##a", "##b"]);
        assert_eq!(
            lines("! a comment\n!#safari_cb_affinity(general)\n!#iffy\n!######\n##a"),
            ["! a comment", "!#safari_cb_affinity(general)", "!#iffy", "!######", "##a"]
        );
    }

    #[test]
    fn a_line_that_names_nothing_is_left_out() {
        for line in ["", " ", "||", "@@", "@@||", "*", "||^", "//", "/.*/", "http", "https://", "@@|https://", "ab"] {
            assert_eq!(lines(line), Vec::<String>::new(), "{line}");
        }
        for line in ["!", "[Adblock Plus 2.0]", "*$ping,third-party", "@@*$xhr,domain=a.example", "||t.co^", "/ad.", "/ad/*", "-ad-", "##a"] {
            assert_eq!(lines(line), [line]);
        }
    }

    #[test]
    fn denyallow_becomes_the_to_option_the_engine_knows() {
        assert_eq!(
            lines("*$script,3p,denyallow=google.com|gstatic.com,domain=video.example"),
            ["*$script,3p,to=~google.com|~gstatic.com,domain=video.example"]
        );
        assert_eq!(lines("*$denyallow=a.com"), ["*$to=~a.com"]);
    }

    #[test]
    fn other_lines_stay_exactly_as_they_are() {
        for line in [
            "||ads.example^$third-party",
            "/path?denyallow=1",
            "a.example##.x[data-a=\",denyallow=b\"]",
            "*$script,denyallow=~a.com",
            "*$script,denyallow=,domain=a.example",
            "*$script,to=b.com,denyallow=a.b.com",
        ] {
            assert_eq!(lines(line), [line]);
        }
    }

    #[test]
    fn windows_line_ends_and_an_open_branch_at_the_end_are_fine() {
        assert_eq!(lines("!#if env_firefox\r\n##a\r\n!#endif\r\n##b\r\n"), ["##b"]);
        assert_eq!(lines("##a\n!#if env_firefox\n##b"), ["##a"]);
    }
}
