# The ad-block engine's library

`libcruxadblock.so` is Brave's ad-block engine ([`adblock`](https://github.com/brave/adblock-rust) 0.14.0)
behind ten small native methods. Only Crux's own browser uses it. What it is for, where the lists come
from and how to update it: [`docs/ADBLOCK_ENGINE.md`](../../docs/ADBLOCK_ENGINE.md).

| File | What it does |
| --- | --- |
| `src/lib.rs` | The doorway: Java's values to Rust's and back. Whatever goes wrong in there, Java gets a harmless value. |
| `src/engine.rs` | One engine: built from lists or read from a file, asked about requests and pages. |
| `src/prepare.rs` | Takes out the parts of a list that are not for us (`!#if`), and rules that do nothing. |
| `src/style.rs` | Turns hiding rules into style sheets, and checks what a list wants to write into a page. |
| `src/resources.rs` | Reads uBlock Origin's scriptlets as the app hands them over. |
| `src/stand_ins.rs` | Harmless answers for stopped requests (`$redirect`): an empty script, a clear picture. |
| `src/registry.rs` | Engines by number, so one can be replaced while others still ask it. |
| `src/failure.rs` | Why the last call failed. |
| `src/engine_tests.rs`, `src/measure.rs` | Tests, and a measurement on real lists. |

## Building

Gradle does it, from the last part of `app/build.gradle.kts`:

- `buildReleaseAdblock` and `buildDebugAdblock` build it for `arm64-v8a` and `armeabi-v7a`. They need Rust with both
  Android targets and an NDK (r25 or later), found in `ANDROID_NDK_HOME` or the SDK's `ndk` folder:

      rustup target add aarch64-linux-android armv7-linux-androideabi

  Without them a debug build warns and goes on, and a release build stops. `-Pcrux.withoutAdblock=true` lets a release
  through; its browser then blocks with the built-in host list only.
- `buildAdblockForTests` builds it for this computer, for the JVM tests in `org.crux.data.adblock`. It needs only Rust.

There is no C code in the tree, so of the NDK only the linker and its small start-up files are used.

By hand, on this computer:

    cargo test                      # the tests
    cargo build --release           # target/release/libcruxadblock.so (or .dylib)
    LISTS=/folder/of/lists cargo test --release measure -- --ignored --nocapture

`build.rs` always asks the linker for 16 KB pages, which phones with Android 15 and later can have. CI checks it
in the finished APK.

### The same bytes everywhere

`Cargo.lock` pins every crate, CI pins the compiler, and Gradle replaces local folders in the library with
neutral names (`--remap-path-prefix`). Two builds for Linux from different folders and different cargo homes came
out byte for byte the same (December 2026, Rust 1.100.1). For Android the linker matters too: use the NDK version that
CI's log names. That comparison has not been made yet.

## Size

Release build for x86-64 Linux: 3.1 MB, 1.3 MB compressed. The parts of an APK for Android are built only on CI; expect
the same order of size for each of the two processor types. `opt-level = "z"` saves only 3 % and is slower, so it stays `"s"`.

## What it links

Dynamically, the system's own `libc`, `libm` and `libdl`. Statically, Rust's standard library (MIT or Apache-2.0), LLVM's
unwinder from the NDK (Apache-2.0 with LLVM exception) and these 65 crates, read with `cargo metadata` for the Android
targets. All may be combined with Crux's AGPL-3.0.

- **MPL-2.0**: adblock 0.14.0, cssparser 0.35.0, dtoa-short 0.3.5, selectors 0.32.0. Used unchanged; their source is on
  [crates.io](https://crates.io).
- **MIT or Apache-2.0**: addr 0.15.6, android_system_properties 0.1.7, arrayvec 0.7.9, base64 0.23.1, bitflags 2.13.2,
  cfg-if 1.0.5, dtoa 1.0.11, either 1.19.0, idna 1.1.0, idna_adapter 1.2.2, itertools 0.14.0, itoa 1.0.19, jni 0.22.5,
  jni-sys 0.4.1, libc 0.2.192, log 0.4.35, percent-encoding 2.3.2, psl 2.1.284, psl-types 2.0.11, regex 1.13.2,
  regex-automata 0.4.19, regex-syntax 0.8.12, rustc-hash 2.1.5, serde 1.0.230, serde_core 1.0.230, serde_json 1.0.157,
  servo_arc 0.4.3, simd_cesu8 1.2.1, simdutf8 0.1.5, siphasher 1.0.6, smallvec 1.16.7, stable_deref_trait 1.2.1,
  thiserror 1.0.69 and 2.0.24, utf8_iter 1.1.0, utf_types 1.0.0.
- **Unicode-3.0**: icu_collections 2.4.0, icu_locale_core 2.4.0, icu_normalizer 2.4.0, icu_normalizer_data 2.4.0,
  icu_properties 2.4.0, icu_properties_data 2.4.0, icu_provider 2.4.0, litemap 0.8.3, potential_utf 0.1.6, tinystr 0.8.5,
  writeable 0.6.4, yoke 0.8.4, zerofrom 0.1.8, zerotrie 0.2.5, zerovec 0.11.9.
- **MIT**: derive_more 2.1.1, new_debug_unreachable 1.0.6, phf 0.11.3, phf_shared 0.11.3, precomputed-hash 0.1.1,
  seahash 4.1.0, zmij 1.0.23.
- **Unlicense or MIT**: aho-corasick 1.1.5, memchr 2.8.4.
- **Apache-2.0**: flatbuffers 25.12.19.

After an update, read them anew: `cargo metadata --locked --filter-platform aarch64-linux-android` (count a crate
only when a `normal` dependency leads to it and it is no `proc-macro`).
