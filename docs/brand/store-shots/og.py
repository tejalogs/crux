#!/usr/bin/env python3
"""Renders the 1200x630 social preview card into web/images/og-card.jpg (also the GitHub social preview)."""

import subprocess
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent
REPO = ROOT.parents[2]
BUILD = ROOT / ".build"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
W, H = 1200, 630


def font_dir() -> Path:
    """Space Grotesk: a local fonts/ copy if present, else the user's installed fonts."""
    local = ROOT / "fonts"
    return local if (local / "SpaceGrotesk-Bold.otf").exists() else Path.home() / "Library/Fonts"

def screen(name: str) -> str:
    return (REPO / "web/images" / f"screen-{name}.webp").as_uri()


def page() -> str:
    fonts = font_dir().as_uri()
    icon = (ROOT / "crux-icon.svg").as_uri()
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
@font-face {{ font-family: SG; src: url({fonts}/SpaceGrotesk-Bold.otf); font-weight: 700; }}
@font-face {{ font-family: SG; src: url({fonts}/SpaceGrotesk-Medium.otf); font-weight: 500; }}
* {{ margin: 0; padding: 0; box-sizing: border-box; }}
html, body {{ width: {W}px; height: {H}px; overflow: hidden; }}
body {{
  font-family: SG, sans-serif; color: #eceef3; position: relative;
  background: radial-gradient(700px 520px at 78% 40%, rgba(75, 59, 255, .6), transparent 70%),
              radial-gradient(500px 400px at 0% 100%, rgba(174, 191, 255, .12), transparent 70%), #0c0e14;
}}
.copy {{ position: absolute; left: 72px; top: 92px; width: 600px; }}
.brand {{ display: flex; align-items: center; gap: 18px; font-size: 34px; font-weight: 700; }}
.brand img {{ width: 64px; height: 64px; border-radius: 15px; }}
h1 {{ margin-top: 40px; font-size: 68px; line-height: 1.02; letter-spacing: -.035em; font-weight: 700; }}
h1 em {{ font-style: normal; color: #aebfff; }}
p {{ margin-top: 26px; font-size: 26px; line-height: 1.35; color: #a9b0bd; }}
.chips {{ margin-top: 30px; display: flex; gap: 10px; flex-wrap: wrap; }}
.chips span {{ font-size: 19px; font-weight: 500; padding: 8px 15px; border-radius: 999px; border: 1px solid #343b4a; color: #cfd5e2; }}
.phone {{ position: absolute; width: 270px; aspect-ratio: 720 / 1504; padding: 8px; border-radius: 40px;
  background: linear-gradient(160deg, #3a3f4b, #16181e 45%, #262a33);
  box-shadow: 0 0 0 1.5px #4a505d inset, 0 30px 70px rgba(10, 8, 50, .7); }}
.phone img {{ width: 100%; height: 100%; object-fit: cover; border-radius: 33px; display: block; }}
.front {{ left: 760px; top: 70px; transform: rotate(-4deg); z-index: 2; }}
.back {{ left: 930px; top: 120px; transform: rotate(6deg); opacity: .95; }}
</style></head><body>
<div class="copy">
  <div class="brand"><img src="{icon}" alt="">Crux for Android</div>
  <h1>All your feeds.<br><em>One calm app.</em></h1>
  <p>Private tabs for Instagram, X, Reddit, LinkedIn and Mastodon, plus an RSS reader.</p>
  <div class="chips"><span>Hide Reels</span><span>Links cleaned</span><span>No telemetry</span><span>Open source</span></div>
</div>
<div class="phone back"><img src="{screen('reader')}" alt=""></div>
<div class="phone front"><img src="{screen('drawer')}" alt=""></div>
</body></html>"""


def main() -> None:
    BUILD.mkdir(exist_ok=True)
    src = BUILD / "og.html"
    src.write_text(page(), encoding="utf-8")
    png = BUILD / "og.png"
    subprocess.run(
        [CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
         f"--window-size={W},{H}", "--force-device-scale-factor=1", "--virtual-time-budget=3000",
         f"--screenshot={png}", src.as_uri()],
        check=True, capture_output=True, timeout=120,
    )
    dest = REPO / "web/images/og-card.jpg"
    with Image.open(png) as im:
        im.convert("RGB").save(dest, quality=88, optimize=True, progressive=True)
    print(dest.relative_to(REPO))


if __name__ == "__main__":
    main()
