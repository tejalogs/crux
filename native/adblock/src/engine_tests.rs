//! What Crux's browser relies on, tried with small made-up lists in the shape of the real ones.

use super::*;
use std::path::PathBuf;
use std::sync::atomic::{AtomicU32, Ordering};

#[path = "measure.rs"]
mod measure;

/// A folder of its own for one test, gone when the test is over.
struct Folder(PathBuf);

impl Folder {
    fn new() -> Self {
        static COUNT: AtomicU32 = AtomicU32::new(0);
        let name = format!("engine-{}-{}", std::process::id(), COUNT.fetch_add(1, Ordering::Relaxed));
        let path = std::env::temp_dir().join(name);
        fs::create_dir_all(&path).unwrap();
        Self(path)
    }

    fn file(&self, name: &str) -> String {
        self.0.join(name).to_string_lossy().into_owned()
    }

    fn list(&self, name: &str, text: impl AsRef<[u8]>, trusted: bool) -> ListFile {
        let path = self.file(name);
        fs::write(&path, text).unwrap();
        ListFile { path, trusted }
    }
}

impl Drop for Folder {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

fn engine_of(list: &str) -> PageEngine {
    let folder = Folder::new();
    PageEngine::build(&[folder.list("a.txt", list, false)], Vec::new()).unwrap()
}

const PAGE: &str = "https://news.example/story";

fn script(engine: &PageEngine, url: &str) -> bool {
    ask(engine, url, PAGE, &["script"])
}

/// Whether [url] is blocked on [page], with the method left open.
fn ask(engine: &PageEngine, url: &str, page: &str, kinds: &[&str]) -> bool {
    engine.blocks(&Question { url, page, kinds, method: "" })
}

#[test]
fn blocks_by_host_and_path_and_leaves_the_rest() {
    let engine = engine_of("[Adblock Plus 2.0]\n! Title: Test\n||ads.example^\n/banner/*/ad.js");
    assert!(script(&engine, "https://ads.example/a.js"));
    assert!(script(&engine, "https://cdn.ads.example/a.js"));
    assert!(script(&engine, "https://cdn.example/banner/7/ad.js"));
    assert!(!script(&engine, "https://notads.example/a.js"));
    assert!(!script(&engine, "https://cdn.example/app.js"));
}

#[test]
fn an_exception_opens_a_rule_and_important_closes_it_again() {
    let engine = engine_of("||ads.example^\n@@||ads.example/player.js$script,domain=news.example");
    assert!(!script(&engine, "https://ads.example/player.js"));
    assert!(script(&engine, "https://ads.example/other.js"));
    assert!(ask(&engine, "https://ads.example/player.js", "https://other.example/", &["script"]));

    let engine = engine_of("||ads.example^$important\n@@||ads.example/player.js");
    assert!(script(&engine, "https://ads.example/player.js"));
}

#[test]
fn third_party_means_another_site_not_another_host() {
    let engine = engine_of("||widget.example^$third-party");
    assert!(script(&engine, "https://cdn.widget.example/w.js"));
    assert!(!ask(&engine, "https://cdn.widget.example/w.js", "https://www.widget.example/", &["script"]));
}

#[test]
fn a_rule_for_one_kind_leaves_the_others() {
    let engine = engine_of("||media.example/p?$image\n||api.example^$xmlhttprequest\n||frames.example^$subdocument");
    assert!(ask(&engine, "https://media.example/p?x=1", PAGE, &["image"]));
    assert!(!ask(&engine, "https://media.example/p?x=1", PAGE, &["script"]));
    assert!(ask(&engine, "https://api.example/log", PAGE, &["xmlhttprequest"]));
    assert!(!ask(&engine, "https://api.example/log", PAGE, &["image"]));
    assert!(ask(&engine, "https://frames.example/", PAGE, &["subdocument"]));
}

#[test]
fn every_kind_kotlin_sends_is_known_to_the_engine() {
    // RequestKind.engineName, in PageBlocker.kt.
    for kind in [
        "document", "subdocument", "script", "image", "stylesheet", "font", "media", "xmlhttprequest", "ping", "other",
    ] {
        let engine = engine_of(&format!("||kinds.example^${kind}"));
        assert!(ask(&engine, "https://kinds.example/x", PAGE, &[kind]), "{kind}");
        let another = if kind == "image" { "script" } else { "image" };
        assert!(!ask(&engine, "https://kinds.example/x", PAGE, &[another]), "{kind}");
    }
}

#[test]
fn two_guesses_block_when_either_matches_and_neither_is_excepted() {
    let both = ["script", "xmlhttprequest"];
    let url = "https://t.example/collect";

    assert!(ask(&engine_of("||t.example^$script"), url, PAGE, &both));
    assert!(ask(&engine_of("||t.example^$xmlhttprequest"), url, PAGE, &both));
    assert!(!ask(&engine_of("||t.example^$image"), url, PAGE, &both));

    // The exception fits only the other guess: the page may need it, so the request goes through.
    let excepted = engine_of("||t.example^$script\n@@||t.example^$xmlhttprequest");
    assert!(!ask(&excepted, url, PAGE, &both));
    assert!(!ask(&excepted, url, PAGE, &["xmlhttprequest", "script"]));
    assert!(ask(&excepted, url, PAGE, &["script"]));

    let important = engine_of("||t.example^$script,important\n@@||t.example^$xmlhttprequest");
    assert!(ask(&important, url, PAGE, &both));
    assert!(ask(&important, url, PAGE, &["xmlhttprequest", "script"]));
}

#[test]
fn a_rule_for_one_method_leaves_the_others() {
    let url = "https://stats.example/collect";
    let with = |engine: &PageEngine, method| engine.blocks(&Question { url, page: PAGE, kinds: &["xmlhttprequest"], method });
    let engine = engine_of("||stats.example^$xhr,method=post");
    assert!(with(&engine, "POST") && with(&engine, "post"));
    assert!(!with(&engine, "GET"));
    assert!(!with(&engine, ""), "an unknown method fits no rule that names one");

    let engine = engine_of("||stats.example^\n@@||stats.example^$method=get");
    assert!(with(&engine, "POST"));
    assert!(!with(&engine, "GET"));
    assert!(with(&engine, ""));
}

#[test]
fn a_stopped_request_gets_the_stand_in_its_rule_names() {
    let engine = engine_of(
        "||ads.example/a.js$script,redirect=noopjs\n||ads.example/b.gif$image,redirect=1x1.gif:5\n||ads.example/c.js\n\
         ||player.example^$script\n*$script,redirect-rule=noop.js,domain=news.example\n\
         ||old.example^$rewrite=abp-resource:blank-js,script",
    );
    let give = |url: &str, kinds: &[&str]| engine.stand_in(&Question { url, page: PAGE, kinds, method: "" });
    let nothing = "data:application/javascript;base64,";
    assert!(give("https://ads.example/a.js", &["script"]).unwrap().starts_with(nothing));
    assert!(give("https://old.example/a.js", &["script"]).unwrap().starts_with(nothing));
    assert!(give("https://ads.example/b.gif", &["image"]).unwrap().starts_with("data:image/gif;base64,R0lGOD"));
    assert_eq!(give("https://ads.example/c.js", &["image"]), None);
    // A redirect-rule only says what to answer, never that a request is stopped.
    assert!(give("https://player.example/x.js", &["script"]).unwrap().starts_with(nothing));
    assert!(give("https://fine.example/x.js", &["script"]).is_some());
    assert!(!script(&engine, "https://fine.example/x.js"));
}

#[test]
fn the_guess_a_rule_fits_gives_the_stand_in() {
    let engine = engine_of("||ads.example/b$image,redirect=1x1.gif\n||else.example^$redirect=nobody-has-this.js,script");
    let give = |url: &str| engine.stand_in(&Question { url, page: PAGE, kinds: &["script", "image"], method: "GET" });
    assert!(give("https://ads.example/b").unwrap().starts_with("data:image/gif;"));
    // A stand-in this app does not have: the request is stopped all the same, with an empty answer.
    assert!(script(&engine, "https://else.example/x.js"));
    assert_eq!(give("https://else.example/x.js"), None);
    assert_eq!(give("not an address"), None);
}

#[test]
fn addresses_the_engine_cannot_read_are_let_through() {
    let engine = engine_of("*$script\n||ads.example^");
    for url in ["", "not an address", "data:text/javascript,1", "blob:https://a.example/1", "https://", "//ads.example/x"] {
        assert!(!script(&engine, url), "{url}");
    }
    assert!(!ask(&engine, "https://ads.example/a.js", "not a page", &["script"]));
    assert!(!ask(&engine, "https://ads.example/a.js", PAGE, &[]));
    assert!(ask(&engine, "https://ads.example/a.js", PAGE, &["script"]));
}

#[test]
fn hides_what_the_lists_name_for_this_site_only() {
    let engine = engine_of(
        "##div[data-ad-slot]\n##.ad-box\nnews.example##.sponsored\nother.example##.teaser\n\
         news.example##body:style(overflow: auto !important)\nnews.example##.wall:remove()",
    );
    let page = engine.cosmetics(PAGE);
    assert!(page.css.contains(".sponsored"));
    assert!(page.css.contains("div[data-ad-slot]"));
    assert!(page.css.contains("body{overflow: auto !important}"));
    assert!(page.css.contains(".wall{display:none!important}"));
    assert!(!page.css.contains(".teaser"));
    assert!(!page.css.contains(".ad-box"), "general class rules come with moreCss");
    assert!(!page.skip_general);
    assert_eq!(page.script, "");
}

#[test]
fn a_hiding_exception_holds_for_the_page_and_for_what_comes_later() {
    let engine = engine_of("##.ad-box\n##.promo\nnews.example##.sponsored\nnews.example#@#.sponsored\nnews.example#@#.ad-box");
    let page = engine.cosmetics(PAGE);
    assert!(!page.css.contains(".sponsored"));
    assert_eq!(page.exceptions, [".ad-box", ".sponsored"]);
    let exceptions = page.exceptions.iter().map(String::as_str);
    assert_eq!(engine.more_css(["ad-box", "promo", "text"], [], exceptions), ".promo{display:none!important}\n");
}

#[test]
fn generichide_switches_the_general_rules_off_and_keeps_the_sites_own() {
    let engine = engine_of("##div[data-ad-slot]\nnews.example##.sponsored\n@@||news.example^$generichide");
    let page = engine.cosmetics(PAGE);
    assert!(page.skip_general);
    assert!(page.css.contains(".sponsored"));
    assert!(!page.css.contains("data-ad-slot"));
    assert!(!engine.cosmetics("https://other.example/").skip_general);
}

#[test]
fn general_rules_come_by_the_names_seen_on_the_page() {
    let engine = engine_of("##.ad-box\n###ad-top\n##.wrap > .ad-in\n###side .ad-row\n##.unseen");
    let css = engine.more_css(["ad-box", "wrap", "article"], ["ad-top", "side", "main"], []);
    for selector in [".ad-box", "#ad-top", ".wrap > .ad-in", "#side .ad-row"] {
        assert!(css.contains(selector), "{selector} in {css}");
    }
    assert!(!css.contains("unseen"));
    assert_eq!(engine.more_css(["article"], ["main"], []), "");
}

/// A stand-in for a scriptlet, as `EngineScriptlets` in Kotlin would write it.
fn resource(name: &str, alias: &str, permission: u8, base64: &str, needs: &[&str]) -> Resource {
    let json = serde_json::json!({
        "name": name, "aliases": [alias], "kind": { "mime": "application/javascript" },
        "content": base64, "dependencies": needs, "permission": permission,
    });
    serde_json::from_value(json).unwrap()
}

/// `function hello(...args){}` and `function trustedHello(...args){}`.
fn hello() -> Vec<Resource> {
    vec![
        resource("hello.js", "hi.js", 0, "ZnVuY3Rpb24gaGVsbG8oLi4uYXJncyl7fQ==", &[]),
        resource("trusted-hello.js", "thi.js", 1, "ZnVuY3Rpb24gdHJ1c3RlZEhlbGxvKC4uLmFyZ3Mpe30=", &[]),
    ]
}

#[test]
fn a_scriptlet_runs_in_a_function_of_its_own() {
    let folder = Folder::new();
    let list = folder.list("a.txt", "news.example##+js(hi, a\\,b, \"quoted\")\nother.example##+js(hello, no)", false);
    let engine = PageEngine::build(&[list], hello()).unwrap();
    let script = engine.cosmetics(PAGE).script;
    assert!(script.starts_with("(function(){\nconst scriptletGlobals={};\n"), "{script}");
    assert!(script.ends_with("})();"), "{script}");
    assert!(script.contains("function hello(...args){}"), "{script}");
    assert!(script.contains(r#"hello("a,b", "quoted")"#), "{script}");
    assert!(!script.contains("no"), "{script}");
    assert_eq!(engine.cosmetics("https://third.example/").script, "");
}

#[test]
fn only_ublock_origins_own_lists_may_use_trusted_scriptlets() {
    let rule = "news.example##+js(trusted-hello, 1)";
    for trusted in [true, false] {
        let folder = Folder::new();
        let engine = PageEngine::build(&[folder.list("a.txt", rule, trusted)], hello()).unwrap();
        assert_eq!(engine.cosmetics(PAGE).script.contains("trustedHello("), trusted);
    }
}

#[test]
fn a_scriptlet_exception_takes_it_away_again() {
    let folder = Folder::new();
    let one = folder.list("a.txt", "news.example##+js(hello, 1)\nnews.example##+js(hello, 2)", false);
    let two = folder.list("b.txt", "news.example#@#+js(hello, 1)", false);
    let script = PageEngine::build(&[one, two], hello()).unwrap().cosmetics(PAGE).script;
    assert!(script.contains("hello(\"2\")") && !script.contains("hello(\"1\")"), "{script}");
}

#[test]
fn a_scriptlet_nobody_supplied_is_left_out_without_harm() {
    let engine = engine_of("news.example##+js(set-cookie, a, 1)\nnews.example##.ad");
    let page = engine.cosmetics(PAGE);
    assert_eq!(page.script, "");
    assert!(page.css.contains(".ad"));
}

#[test]
fn rules_work_across_lists() {
    let folder = Folder::new();
    let ads = folder.list("ads.txt", "||ads.example^\n||good.example^", false);
    let unbreak = folder.list("unbreak.txt", "@@||good.example^\n||ads.example^$badfilter", true);
    let engine = PageEngine::build(&[ads, unbreak], Vec::new()).unwrap();
    assert!(!script(&engine, "https://good.example/a.js"));
    assert!(!script(&engine, "https://ads.example/a.js"), "$badfilter takes a rule away");
}

#[test]
fn nonsense_in_a_list_costs_only_its_own_line() {
    let mut list = b"\xff\xfe\x00 broken \x80\n||ads.example^\n##[[[\n##.a{}\n$$$\n##+js(\n/(/$script\n".to_vec();
    list.extend(std::iter::repeat_n(b'x', 100_000));
    list.extend(b"\nnews.example##.ad\n||last.example^");
    let folder = Folder::new();
    let engine = PageEngine::build(&[folder.list("a.txt", list, false)], Vec::new()).unwrap();
    assert!(script(&engine, "https://ads.example/a.js"));
    assert!(script(&engine, "https://last.example/a.js"));
    assert!(!script(&engine, "https://fine.example/a.js"));
    assert_eq!(engine.cosmetics(PAGE).css, ".ad{display:none!important}\n");
}

#[test]
fn a_line_that_names_nothing_neither_blocks_nor_allows_everything() {
    for line in ["||", "|", "*", "||^", "//", "/.*/", "http", "https://", "|https:", "a", "@@", "@@*", "@@||", "@@|https://", "@@a", "@@^"] {
        let engine = engine_of(&format!("||ads.example^\n{line}"));
        assert!(script(&engine, "https://ads.example/a.js"), "{line} switched blocking off");
        assert!(!script(&engine, "https://fine.example/a.js"), "{line} blocked everything");
    }
}

#[test]
fn no_rule_hides_the_page_itself() {
    let engine = engine_of("##*\n##html\n##body\n##:root\nnews.example##html > body\n##.box, body\nnews.example##body.ad\nnews.example##main .ad");
    assert_eq!(engine.cosmetics(PAGE).css, "body.ad,main .ad{display:none!important}\n");
    assert_eq!(engine.more_css(["box"], [], []), "");
}

#[test]
fn a_missing_list_fails_the_build_with_its_name() {
    let missing = ListFile { path: "/nowhere/easylist.txt".into(), trusted: false };
    let failure = PageEngine::build(&[missing], Vec::new()).err().unwrap();
    assert!(failure.to_string().starts_with("/nowhere/easylist.txt: "), "{failure}");
}

#[test]
fn a_saved_engine_answers_as_before() {
    let folder = Folder::new();
    let list = "||ads.example^\n@@||ads.example/ok.js\nnews.example##.ad\nnews.example##+js(hello, 1)\n##.box\n/track[0-9]+\\.js/$script";
    let built = PageEngine::build(&[folder.list("a.txt", list, false)], hello()).unwrap();
    let file = folder.file("engine.dat");
    built.save(&file).unwrap();
    assert!(!Path::new(&format!("{file}.part")).exists());

    let loaded = PageEngine::load(&file, hello()).unwrap();
    for url in ["https://ads.example/a.js", "https://ads.example/ok.js", "https://x.example/track12.js", "https://x.example/a.js"] {
        assert_eq!(script(&loaded, url), script(&built, url), "{url}");
    }
    assert_eq!(loaded.cosmetics(PAGE), built.cosmetics(PAGE));
    assert!(loaded.cosmetics(PAGE).script.contains("hello(\"1\")"), "scriptlets are given again after loading");
    assert_eq!(loaded.more_css(["box"], [], []), ".box{display:none!important}\n");
}

#[test]
fn a_damaged_saved_engine_is_an_error_not_a_crash() {
    let folder = Folder::new();
    let file = folder.file("engine.dat");
    engine_of("||ads.example^\nnews.example##.ad").save(&file).unwrap();
    let good = fs::read(&file).unwrap();

    let mut flipped = good.clone();
    let last = flipped.len() - 9;
    flipped[last] ^= 0x40;
    for (what, bytes) in [
        ("cut in half", good[..good.len() / 2].to_vec()),
        ("only the start", good[..16].to_vec()),
        ("one bit changed", flipped),
        ("empty", Vec::new()),
        ("something else", vec![7; 5000]),
    ] {
        fs::write(&file, bytes).unwrap();
        assert!(PageEngine::load(&file, Vec::new()).is_err(), "{what}");
    }
    assert!(PageEngine::load("/nowhere/engine.dat", Vec::new()).is_err());
    fs::write(&file, good).unwrap();
    assert!(PageEngine::load(&file, Vec::new()).is_ok());
}

#[test]
fn many_threads_can_ask_the_same_engine() {
    let engine = engine_of("||ads.example^\n/pixel-[a-z]+\\.gif/$image\nnews.example##.ad");
    std::thread::scope(|scope| {
        for _ in 0..8 {
            scope.spawn(|| {
                for i in 0..2_000 {
                    assert!(ask(&engine, &format!("https://ads.example/{i}.js"), PAGE, &["script"]));
                    assert!(ask(&engine, &format!("https://x.example/pixel-abc.gif?{i}"), PAGE, &["image"]));
                    assert!(!ask(&engine, &format!("https://x.example/{i}.js"), PAGE, &["script"]));
                }
                assert!(engine.cosmetics(PAGE).css.contains(".ad"));
            });
        }
    });
}

#[test]
fn the_version_names_the_locked_engine_crate() {
    let lock = include_str!("../Cargo.lock");
    let entry = format!("name = \"adblock\"\nversion = \"{ENGINE_VERSION}\"\n");
    assert!(lock.replace("\r\n", "\n").contains(&entry), "ENGINE_VERSION and Cargo.lock differ");
    assert_eq!(version(), format!("{ENGINE_VERSION}-{}", env!("CARGO_PKG_VERSION")));
}
