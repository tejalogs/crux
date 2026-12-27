//! Linker settings that must hold however the library is built: from Gradle, on CI, by F-Droid or by hand.

fn main() {
    println!("cargo::rerun-if-changed=build.rs");
    let system = std::env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    if system == "android" || system == "linux" {
        // Newer Android phones use memory pages of 16 KB and refuse a library laid out for 4 KB.
        // Older NDKs still default to 4 KB, so the size is always given.
        println!("cargo::rustc-cdylib-link-arg=-Wl,-z,max-page-size=16384");
    }
}
