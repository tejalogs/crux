//! Not a test but a measuring stick: what the engine makes of the real lists, how fast and how big.
//! Run it before and after changing the engine's version (see README.md):
//!
//! ```text
//! LISTS=/folder/with/lists cargo test --release measure -- --ignored --nocapture
//! ```
//!
//! Every `.txt` file in the folder is read; a name that starts with `ubo-` counts as uBlock Origin's own.

use super::*;
use adblock::lists::parse_filter;
use std::time::Instant;

/// Resident memory and its highest point so far, in megabytes, from the kernel.
fn memory(field: &str) -> f64 {
    let status = fs::read_to_string("/proc/self/status").unwrap_or_default();
    status
        .lines()
        .find_map(|line| line.strip_prefix(field)?.trim().strip_suffix("kB")?.trim().parse::<f64>().ok())
        .unwrap_or(0.0)
        / 1024.0
}

fn timed<T>(what: &str, work: impl FnOnce() -> T) -> T {
    let start = Instant::now();
    let result = work();
    println!("{what}: {:.1} ms", start.elapsed().as_secs_f64() * 1000.0);
    result
}

/// How many rules of a list the engine understands, and a few it does not.
fn count_rules(list: &ListFile) {
    let raw = String::from_utf8_lossy(&fs::read(&list.path).unwrap()).into_owned();
    let text = prepare(&raw);
    let options = ParseOptions {
        permissions: if list.trusted { TRUSTED } else { PermissionMask::default() },
        ..ParseOptions::default()
    };
    let is_rule = |line: &&str| !line.trim().is_empty() && !line.starts_with(['!', '[']) && !line.starts_with("# ");
    let refused: Vec<&str> = text
        .lines()
        .filter(is_rule)
        .filter(|line| parse_filter(line, false, options).is_err())
        .collect();
    println!(
        "{}: {} rules in the file, {} for us, {} refused",
        Path::new(&list.path).file_name().unwrap().to_string_lossy(),
        raw.lines().filter(is_rule).count(),
        text.lines().filter(is_rule).count(),
        refused.len(),
    );
    for line in refused.iter().step_by((refused.len() / 6).max(1)).take(6) {
        println!("      {}", line.chars().take(140).collect::<String>());
    }
}

/// Requests to hosts the lists name, and as many to ordinary ones.
fn requests(lists: &[ListFile]) -> Vec<(String, &'static str)> {
    let kinds = ["script", "image", "xmlhttprequest", "stylesheet", "font"];
    let mut urls = Vec::new();
    for list in lists {
        let text = String::from_utf8_lossy(&fs::read(&list.path).unwrap()).into_owned();
        let hosts = text.lines().filter_map(|line| line.strip_prefix("||")?.split_once('^').map(|(host, _)| host));
        for host in hosts.filter(|host| !host.contains(['/', '*'])).step_by(20).take(2_000) {
            urls.push(format!("https://{host}/static/v2/tag.js?id=12345&page=story"));
            urls.push(format!("https://cdn.{}.example/assets/main-4f2a.min.js?v={}", host.replace('.', "-"), host.len()));
        }
    }
    urls.into_iter().enumerate().map(|(i, url)| (url, kinds[i % kinds.len()])).collect()
}

#[test]
#[ignore = "a measurement: needs a folder of real lists in LISTS"]
fn measure() {
    let folder = std::env::var("LISTS").expect("LISTS names a folder with filter lists");
    let mut lists: Vec<ListFile> = fs::read_dir(folder)
        .unwrap()
        .map(|entry| entry.unwrap().path())
        .filter(|path| path.extension().is_some_and(|end| end == "txt"))
        .map(|path| ListFile {
            trusted: path.file_name().unwrap().to_string_lossy().starts_with("ubo-"),
            path: path.to_string_lossy().into_owned(),
        })
        .collect();
    lists.sort_by(|a, b| a.path.cmp(&b.path));
    let size: u64 = lists.iter().map(|list| fs::metadata(&list.path).unwrap().len()).sum();
    println!("{} lists, {:.1} MB", lists.len(), size as f64 / 1e6);
    lists.iter().for_each(count_rules);

    let urls = requests(&lists);
    let before = memory("VmRSS:");
    let built = timed("build", || PageEngine::build(&lists, Vec::new()).unwrap());
    println!("highest memory while building: {:.0} MB above the start", memory("VmHWM:") - before);
    let file = std::env::temp_dir().join(format!("measure-{}.dat", std::process::id()));
    let file = file.to_string_lossy().into_owned();
    timed("save", || built.save(&file).unwrap());
    println!("saved engine: {:.1} MB", fs::metadata(&file).unwrap().len() as f64 / 1e6);
    drop(built);
    let before = memory("VmRSS:");
    let engine = timed("load", || PageEngine::load(&file, Vec::new()).unwrap());
    println!("memory of the loaded engine: {:.1} MB", memory("VmRSS:") - before);

    for round in 1..=3 {
        let start = Instant::now();
        let stopped = urls.iter().filter(|(url, kind)| ask(&engine, url, PAGE, &[kind])).count();
        let each = start.elapsed().as_secs_f64() * 1e6 / urls.len() as f64;
        println!("round {round}: {} requests, {stopped} blocked, {each:.1} microseconds each", urls.len());
    }
    let start = Instant::now();
    urls.iter().for_each(|(url, _)| _ = ask(&engine, url, PAGE, &["script", "xmlhttprequest"]));
    println!("two guesses: {:.1} microseconds each", start.elapsed().as_secs_f64() * 1e6 / urls.len() as f64);
    println!("memory after the requests: {:.1} MB", memory("VmRSS:") - before);

    for page in [PAGE, "https://www.theguardian.com/world", "https://timesofindia.indiatimes.com/india", "https://www.reddit.com/r/android"] {
        let found = timed(page, || engine.cosmetics(page));
        println!(
            "      {} KB of styles in {} rules, {} KB of script, {} exceptions, general rules off: {}",
            found.css.len() / 1024,
            found.css.lines().count(),
            found.script.len() / 1024,
            found.exceptions.len(),
            found.skip_general,
        );
    }
    let classes: Vec<String> = (0..1_000).map(|i| format!("class-{i}")).chain(["ad-box".into(), "advertisement".into()]).collect();
    let css = timed("1002 class names", || engine.more_css(classes.iter().map(String::as_str), [], []));
    println!("      {css}");
    fs::remove_file(&file).unwrap();
}
