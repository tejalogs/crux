#!/usr/bin/env python3
"""Builds the Crux store screenshots: a story of benefit-led frames around real phone captures.

Usage: python3 make.py            (renders every frame into out/)
       python3 make.py reader     (renders only the frames whose id contains "reader")

Needs Google Chrome (headless) and Pillow. Raw captures live in raw/ (1080x2340 phone screenshots).
"""

import html
import subprocess
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent
RAW = ROOT / "raw"
OUT = ROOT / "out"
BUILD = ROOT / ".build"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

WIDTH, HEIGHT = 1080, 1920
STATUS_BAR_PX = 96  # height of the phone's own status bar in a raw capture, masked out
PHONE_TOP = 590
PHONE_WIDTH = 780
BEZEL = 18
SCREEN_W = PHONE_WIDTH - 2 * BEZEL
SCALE = SCREEN_W / 1080  # raw capture pixels -> screen pixels
CALLOUT_ZOOM = 1.2

# One frame per benefit, in story order. `accent` is the part of the headline drawn in the accent colour.
FRAMES = [
    {
        "id": "1-home",
        "callout": (60, 355, 735, 470),
        "zoom": 1.55,
        "shot": "drawer.png",
        "kicker": "Crux for Android",
        "headline": "All your feeds. One calm app.",
        "accent": "One calm app.",
        "sub": "Instagram, X, Reddit, LinkedIn, Mastodon and your RSS feeds, side by side.",
        "glow": "20% 10%",
    },
    {
        "id": "2-noise",
        "callout": (60, 860, 1040, 960),
        "shot": "x_tweaks.png",
        "kicker": "Hide the noise",
        "headline": "No promoted posts. No trends.",
        "accent": "No trends.",
        "sub": "Switch off what the sites won't let you: Reels, upsells, “Who to follow” and more.",
        "glow": "80% 8%",
    },
    {
        "id": "3-trackers",
        "callout": (50, 690, 1030, 900),
        "shot": "privacy.png",
        "kicker": "Tracking, cut back",
        "headline": "Trackers blocked. Links cleaned.",
        "accent": "Links cleaned.",
        "sub": "Each site gets its own sealed profile, so one can't read another's cookies.",
        "glow": "25% 12%",
    },
    {
        "id": "4-reader",
        "shot": "reader.png",
        "kicker": "Read in peace",
        "headline": "Just the article. No ads, no pop-ups.",
        "accent": "No ads, no pop-ups.",
        "sub": "A paged reader that remembers your place, and saves articles for offline.",
        "glow": "75% 10%",
    },
    {
        "id": "5-best-reads",
        "callout": (40, 975, 1040, 1350),
        "shot": "bestreads.png",
        "kicker": "Best reads",
        "headline": "Writing worth your time.",
        "accent": "worth your time.",
        "sub": "Aeon, Quanta, Noema, Hacker News Best and Lobsters, one tap away.",
        "glow": "20% 8%",
    },
    {
        "id": "6-scroll-less",
        "callout": (40, 650, 1040, 975),
        "shot": "settings.png",
        "kicker": "Calm by design",
        "headline": "Scroll less, on purpose.",
        "accent": "on purpose.",
        "sub": "Grayscale and paper tint make your phone a little less compelling.",
        "glow": "80% 12%",
    },
    {
        "id": "7-private-ai",
        "callout": (60, 560, 1030, 790),
        "shot": "ai.png",
        "kicker": "On-device AI",
        "headline": "AI that stays on your phone.",
        "accent": "stays on your phone.",
        "sub": "Draft replies and summaries offline. No AI account, no API key.",
        "glow": "30% 10%",
    },
    {
        "id": "8-promise",
        "shot": None,
        "kicker": "Free and open source",
        "headline": "No account. No ads. No telemetry.",
        "accent": "No telemetry.",
        "sub": "Crux shows no ads of its own, runs no servers and sends nothing to its developer.",
        "glow": "50% 30%",
    },
]


def font_dir() -> Path:
    """Space Grotesk: a local fonts/ copy if present, else the user's installed fonts."""
    local = ROOT / "fonts"
    return local if (local / "SpaceGrotesk-Bold.otf").exists() else Path.home() / "Library/Fonts"

def status_bar_colour(shot: Path) -> str:
    """The app's own background just under the status bar, used to paint over the real status bar."""
    with Image.open(shot) as im:
        r, g, b = im.convert("RGB").getpixel((540, STATUS_BAR_PX + 6))
    return f"#{r:02x}{g:02x}{b:02x}"


def is_light(hex_colour: str) -> bool:
    r, g, b = (int(hex_colour[i : i + 2], 16) for i in (1, 3, 5))
    return (0.299 * r + 0.587 * g + 0.114 * b) > 150


def headline_html(frame: dict) -> str:
    text, accent = frame["headline"], frame["accent"]
    if accent and accent in text:
        before, after = text.split(accent, 1)
        return f"{html.escape(before)}<em>{html.escape(accent)}</em>{html.escape(after)}"
    return html.escape(text)


def phone_html(frame: dict) -> str:
    shot = RAW / frame["shot"]
    bar = status_bar_colour(shot)
    ink = "#1a1a1a" if is_light(bar) else "#f2f2f2"
    return f"""
    <div class="phone">
      <div class="screen">
        <img src="{shot.as_uri()}" alt="">
        <div class="status" style="background:{bar};color:{ink}">
          <span>9:41</span>
          <span class="icons"><i class="sig"></i><i class="bat"></i></span>
        </div>
      </div>
    </div>"""


def callout_html(frame: dict) -> str:
    """A magnified slice of the capture that pops out of the phone, over the same spot."""
    region = frame.get("callout")
    if not region:
        return ""
    x0, y0, x1, y1 = region
    zoom = SCALE * frame.get("zoom", CALLOUT_ZOOM)
    w, h = (x1 - x0) * zoom, (y1 - y0) * zoom
    screen_left = (WIDTH - SCREEN_W) / 2
    centre_x = screen_left + (x0 + x1) / 2 * SCALE
    centre_y = PHONE_TOP + BEZEL + (y0 + y1) / 2 * SCALE
    left = min(max(centre_x - w / 2, 48), WIDTH - 48 - w)
    top = centre_y - h / 2
    img = (RAW / frame["shot"]).as_uri()
    return f"""
    <div class="callout" style="left:{left:.0f}px;top:{top:.0f}px;width:{w:.0f}px;height:{h:.0f}px">
      <img src="{img}" style="width:{1080 * zoom:.0f}px;left:{-x0 * zoom:.0f}px;top:{-y0 * zoom:.0f}px" alt="">
    </div>"""


def promise_html() -> str:
    icon = (ROOT / "crux-icon.svg").as_uri()
    items = [
        ("No account", "Nothing to sign up for. Sign in to each site on its own page."),
        ("No Crux servers", "Feeds and sites load straight from your phone."),
        ("No telemetry", "No analytics, ad networks or crash reporters."),
        ("Open source", "AGPL-3.0. Read every line on GitHub."),
    ]
    rows = "".join(f"<li><b>{html.escape(t)}</b><span>{html.escape(d)}</span></li>" for t, d in items)
    return f"""
    <div class="promise">
      <img class="icon" src="{icon}" alt="">
      <ul>{rows}</ul>
      <p class="get">Get it on GitHub or Obtainium</p>
    </div>"""


def page(frame: dict) -> str:
    fonts = font_dir().as_uri()
    body = promise_html() if frame["shot"] is None else phone_html(frame) + callout_html(frame)
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
@font-face {{ font-family: SG; src: url({fonts}/SpaceGrotesk-Bold.otf); font-weight: 700; }}
@font-face {{ font-family: SG; src: url({fonts}/SpaceGrotesk-Medium.otf); font-weight: 500; }}
@font-face {{ font-family: SG; src: url({fonts}/SpaceGrotesk-Regular.otf); font-weight: 400; }}
* {{ margin: 0; padding: 0; box-sizing: border-box; }}
html, body {{ width: {WIDTH}px; height: {HEIGHT}px; overflow: hidden; }}
body {{
  font-family: SG, -apple-system, sans-serif; color: #eceef3;
  background:
    radial-gradient(900px 700px at {frame["glow"]}, rgba(75, 59, 255, .55), transparent 70%),
    radial-gradient(700px 600px at 50% 110%, rgba(174, 191, 255, .14), transparent 70%),
    #0c0e14;
  position: relative;
}}
.copy {{ position: absolute; left: 84px; right: 84px; top: 112px; }}
.kicker {{ font-size: 30px; font-weight: 500; letter-spacing: .14em; text-transform: uppercase; color: #aebfff; }}
h1 {{ margin-top: 22px; font-size: 92px; line-height: 1.02; font-weight: 700; letter-spacing: -.035em; }}
h1 em {{ font-style: normal; color: #aebfff; }}
.sub {{ margin-top: 28px; font-size: 36px; line-height: 1.32; color: #a9b0bd; max-width: 880px; }}
.phone {{
  position: absolute; left: 50%; top: {PHONE_TOP}px; transform: translateX(-50%);
  width: {PHONE_WIDTH}px; height: 1800px; padding: {BEZEL}px; border-radius: 96px;
  background: linear-gradient(160deg, #3a3f4b, #16181e 40%, #262a33);
  box-shadow: 0 0 0 2px #4a505d inset, 0 50px 120px rgba(20, 16, 80, .65), 0 0 0 1px rgba(255,255,255,.04);
}}
.screen {{ position: relative; width: 100%; height: 100%; border-radius: 80px; overflow: hidden; background: #000; }}
.screen img {{ width: 100%; display: block; }}
.status {{
  position: absolute; left: 0; right: 0; top: 0; height: {STATUS_BAR_PX * 744 / 1080:.0f}px;
  display: flex; align-items: center; justify-content: space-between; padding: 6px 64px 0;
  font: 600 27px -apple-system, sans-serif;
}}
.icons {{ display: flex; gap: 12px; align-items: center; }}
.sig {{ width: 30px; height: 20px; background: currentColor; clip-path: polygon(0 100%, 100% 0, 100% 100%); opacity: .9; }}
.bat {{ width: 40px; height: 20px; border: 2.5px solid currentColor; border-radius: 6px; position: relative; opacity: .9; }}
.bat::after {{ content: ""; position: absolute; inset: 2.5px; width: 70%; background: currentColor; border-radius: 2px; }}
.promise {{ position: absolute; left: 84px; right: 84px; top: 640px; }}
.callout {{
  position: absolute; overflow: hidden; border-radius: 30px;
  box-shadow: 0 0 0 3px #aebfff, 0 40px 90px rgba(0, 0, 0, .7), 0 0 120px rgba(75, 59, 255, .45);
}}
.callout img {{ position: absolute; max-width: none; }}
.promise .icon {{ width: 176px; height: 176px; border-radius: 40px; box-shadow: 0 30px 80px rgba(75, 59, 255, .55); }}
.promise ul {{ list-style: none; margin-top: 64px; border-top: 1px solid #2a303c; }}
.promise li {{ padding: 30px 0; border-bottom: 1px solid #2a303c; display: grid; gap: 8px; }}
.promise li b {{ font-size: 44px; font-weight: 700; letter-spacing: -.02em; }}
.promise li span {{ font-size: 32px; color: #a9b0bd; line-height: 1.3; }}
.promise .get {{ margin-top: 56px; font-size: 34px; font-weight: 500; color: #aebfff; }}
</style></head><body>
<div class="copy">
  <div class="kicker">{html.escape(frame["kicker"])}</div>
  <h1>{headline_html(frame)}</h1>
  <p class="sub">{html.escape(frame["sub"])}</p>
</div>
{body}
</body></html>"""


def render(frame: dict) -> Path:
    BUILD.mkdir(exist_ok=True)
    OUT.mkdir(exist_ok=True)
    src = BUILD / f"{frame['id']}.html"
    src.write_text(page(frame), encoding="utf-8")
    dest = OUT / f"{frame['id']}.png"
    result = subprocess.run(
        [
            CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
            f"--window-size={WIDTH},{HEIGHT}", "--force-device-scale-factor=1",
            "--virtual-time-budget=3000", f"--screenshot={dest}", src.as_uri(),
        ],
        capture_output=True, text=True, timeout=120,
    )
    if result.returncode != 0 or not dest.exists():
        raise RuntimeError(f"Chrome failed for {frame['id']}: {result.stderr[-600:]}")
    return dest


def main() -> None:
    wanted = sys.argv[1] if len(sys.argv) > 1 else ""
    frames = [f for f in FRAMES if wanted in f["id"]]
    if not frames:
        sys.exit(f"No frame id contains {wanted!r}")
    for frame in frames:
        print(render(frame).relative_to(ROOT))


if __name__ == "__main__":
    main()
