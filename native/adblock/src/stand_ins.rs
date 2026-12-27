//! Harmless answers for stopped requests.
//!
//! Some pages look whether an advert's script or picture arrived, and stop working when it did not.
//! For those the lists name a stand-in, as in `||ads.example/a.js$redirect=noopjs`: an empty script, a
//! clear picture, a moment of silence. uBlock Origin ships them as files. The ones here are so small
//! that they are written down instead, made anew for Crux under the names the lists use; they answer
//! about seven in ten of today's redirect rules. The rest imitate one ad company's script or are
//! films: those requests are stopped with an empty answer.

use adblock::resources::{MimeType, Resource, ResourceType};
use base64::Engine;
use base64::prelude::BASE64_STANDARD;

/// The smallest clear pictures: one pixel (GIF), then 2 by 2, 3 by 2 and 32 by 32 pixels (PNG).
const GIF: &str = "R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAICRAEAOw==";
const PNG_2X2: &str = "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACAQAAAABazTCJAAAAAnRSTlMAAHaTzTgAAAAMSURBVHjaY2BgYAAAAAQAAcjq6/kAAAAASUVORK5CYII=";
const PNG_3X2: &str = "iVBORw0KGgoAAAANSUhEUgAAAAMAAAACAQAAAAC1D1u3AAAAAnRSTlMAAHaTzTgAAAAMSURBVHjaY2BgYAAAAAQAAcjq6/kAAAAASUVORK5CYII=";
const PNG_32X32: &str = "iVBORw0KGgoAAAANSUhEUgAAACAAAAAgAQAAAABbAUdZAAAAAnRSTlMAAHaTzTgAAAAMSURBVHjaY2AY3AAAAKAAAY77sbQAAAAASUVORK5CYII=";

const HTML: &str = "<!DOCTYPE html><html><head></head><body></body></html>";
const VMAP: &str = "<vmap:VMAP xmlns:vmap=\"http://www.iab.net/videosuite/vmap\" version=\"1.0\"></vmap:VMAP>";

/// One moment of silence: MPEG audio frames (one channel, 32 kbit/s, 44.1 kHz) that hold no sound.
/// Each is 104 bytes and lasts 26 milliseconds.
fn silence() -> Vec<u8> {
    const FRAMES: usize = 5;
    let mut frame = [0u8; 104];
    frame[..4].copy_from_slice(&[0xFF, 0xFB, 0x10, 0xC4]);
    frame.repeat(FRAMES)
}

fn stand_in(name: &str, aliases: &[&str], kind: MimeType, base64: String) -> Resource {
    Resource {
        name: name.to_string(),
        aliases: aliases.iter().map(|alias| alias.to_string()).collect(),
        kind: ResourceType::Mime(kind),
        content: base64,
        dependencies: Vec::new(),
        permission: Default::default(),
    }
}

/// Every stand-in, for the engine to find by the name a list gives.
pub fn all() -> Vec<Resource> {
    let text = |name, aliases: &[&str], kind, body: &str| stand_in(name, aliases, kind, BASE64_STANDARD.encode(body));
    let picture = |name, aliases: &[&str], kind, base64: &str| stand_in(name, aliases, kind, base64.to_string());
    vec![
        text("noop.js", &["noopjs", "abp-resource:blank-js"], MimeType::ApplicationJavascript, "(function(){})();"),
        text("noop.txt", &["nooptext", "abp-resource:blank-text"], MimeType::TextPlain, ""),
        text("empty", &[], MimeType::TextPlain, ""),
        text("noop.html", &["noopframe", "abp-resource:blank-html"], MimeType::TextHtml, HTML),
        text("noop.css", &["noopcss", "abp-resource:blank-css"], MimeType::TextCss, ""),
        text("noop.json", &["noopjson"], MimeType::ApplicationJson, "{}"),
        text("noop-vast2.xml", &["noopvast-2.0"], MimeType::TextXml, "<VAST version=\"2.0\"></VAST>"),
        text("noop-vast3.xml", &["noopvast-3.0"], MimeType::TextXml, "<VAST version=\"3.0\"></VAST>"),
        text("noop-vast4.xml", &["noopvast-4.0"], MimeType::TextXml, "<VAST version=\"4.0\"></VAST>"),
        text("noop-vmap1.xml", &["noopvmap-1.0"], MimeType::TextXml, VMAP),
        picture("1x1.gif", &["1x1-transparent.gif", "abp-resource:1x1-transparent-gif"], MimeType::ImageGif, GIF),
        picture("2x2.png", &["2x2-transparent.png", "abp-resource:2x2-transparent-png"], MimeType::ImagePng, PNG_2X2),
        picture("3x2.png", &["3x2-transparent.png", "abp-resource:3x2-transparent-png"], MimeType::ImagePng, PNG_3X2),
        picture("32x32.png", &["32x32-transparent.png", "abp-resource:32x32-transparent-png"], MimeType::ImagePng, PNG_32X32),
        stand_in(
            "noop-0.1s.mp3",
            &["noopmp3-0.1s", "abp-resource:blank-mp3"],
            MimeType::AudioMp3,
            BASE64_STANDARD.encode(silence()),
        ),
    ]
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashSet;

    #[test]
    fn every_name_is_there_once() {
        let mut names = HashSet::new();
        for resource in all() {
            for name in std::iter::once(&resource.name).chain(&resource.aliases) {
                assert!(names.insert(name.clone()), "{name} is there twice, so the engine would drop it");
            }
        }
    }

    #[test]
    fn the_pictures_and_the_sound_begin_like_their_kind() {
        for resource in all() {
            let body = BASE64_STANDARD.decode(&resource.content).unwrap();
            let start: &[u8] = match resource.kind {
                ResourceType::Mime(MimeType::ImageGif) => b"GIF89a",
                ResourceType::Mime(MimeType::ImagePng) => b"\x89PNG\r\n\x1a\n",
                ResourceType::Mime(MimeType::AudioMp3) => b"\xff\xfb",
                _ => b"",
            };
            assert!(body.starts_with(start), "{}", resource.name);
            assert!(body.len() < 1024, "{} is meant to be tiny", resource.name);
        }
    }
}
