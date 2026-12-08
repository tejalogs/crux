#!/usr/bin/env python3
"""Copies rendered frames and clean captures to where the app listing, README and website use them.

Run after make.py:
  out/<n>-*.png      -> fastlane/.../phoneScreenshots/<n>.png   (store listing and README)
  out/<n>-*.png      -> web/images/story-<n>.webp               (website gallery, 720x1280)
  raw/<name>.png     -> web/images/screen-<name>.webp           (website phones, 720x1504, status bar masked)
"""

from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent
REPO = ROOT.parents[2]
RAW, OUT = ROOT / "raw", ROOT / "out"
FASTLANE = REPO / "fastlane/metadata/android/en-US/images/phoneScreenshots"
WEB = REPO / "web/images"

STATUS_BAR_PX = 96
SITE_SCREENS = ["drawer", "reader", "x_tweaks", "bestreads"]


def export_frames() -> None:
    frames = sorted(OUT.glob("*.png"))
    if not frames:
        raise SystemExit("No frames in out/. Run make.py first.")
    for old in FASTLANE.glob("*.png"):
        old.unlink()
    for frame in frames:
        number = frame.name.split("-", 1)[0]
        with Image.open(frame) as im:
            rgb = im.convert("RGB")
            rgb.save(FASTLANE / f"{number}.png", optimize=True)
            rgb.resize((720, 1280), Image.LANCZOS).save(WEB / f"story-{number}.webp", quality=86, method=6)
        print(f"{frame.name} -> {number}.png, story-{number}.webp")


def export_screens() -> None:
    for name in SITE_SCREENS:
        with Image.open(RAW / f"{name}.png") as im:
            rgb = im.convert("RGB")
        fill = rgb.getpixel((540, STATUS_BAR_PX + 6))
        rgb.paste(fill, (0, 0, rgb.width, STATUS_BAR_PX))
        # 1080x2256 keeps the site's 720:1504 frame and drops the gesture bar at the bottom.
        cropped = rgb.crop((0, 0, 1080, 2256)).resize((720, 1504), Image.LANCZOS)
        cropped.save(WEB / f"screen-{name.replace('_', '-')}.webp", quality=84, method=6)
        print(f"{name}.png -> screen-{name.replace('_', '-')}.webp")


if __name__ == "__main__":
    export_frames()
    export_screens()
