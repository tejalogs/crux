# Store screenshots

Builds the captioned screenshots for the app listing, the README and the website from real phone captures.

- `raw/`: 1080×2340 captures from Crux on a phone. Use screens that show no personal account content.
- `make.py`: renders one 1080×1920 frame per benefit into `out/` (headline, phone frame, magnified callout). Edit `FRAMES` to change copy, shots or callouts. Needs Google Chrome and Pillow.
- `export.py`: copies the frames to `fastlane/.../phoneScreenshots/1.png`–`8.png` and `web/images/story-*.webp`, and writes the clean site captures `web/images/screen-*.webp`.
- `og.py`: renders the 1200×630 social preview to `web/images/og-card.jpg`. Upload the same file as the GitHub repo's social preview.

```bash
python3 make.py && python3 export.py && python3 og.py
```

Fonts: install Space Grotesk (SIL Open Font License) or put the OTF files in `fonts/` (git-ignored).
