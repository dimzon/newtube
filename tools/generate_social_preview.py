#!/usr/bin/env python3
"""Generate the social-preview card for NewTube / ТрубаДурь.

Outputs:
  .github/assets/social-preview.png           (1280x640, GitHub's recommended size)
  website/src/static/assets/og-image.jpg      (the same card for the site's og:image)
The logo is drawn directly on the dark background (no icon tile/frame), much
larger than inside the launcher icon, using the same source and minimum-circle
centring as tools/generate_app_icons.py.
Requires a Cyrillic-capable font (Segoe UI on Windows, DejaVu Sans elsewhere).

Usage:
    python tools/generate_social_preview.py
"""
from __future__ import annotations

from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from generate_app_icons import ROOT, load_source, render_art

OUTPUT = ROOT / ".github" / "assets" / "social-preview.png"
WEBSITE_OUTPUT = ROOT / "website" / "src" / "static" / "assets" / "og-image.jpg"
WIDTH, HEIGHT = 1280, 640

TITLE = "ТрубаДурь"
SUBTITLE_LINES = ("клиент YouTube,", "который просто работает!")
FOOTER = "github.com/dimzon/newtube"

TEXT_MAIN = (245, 241, 232)       # warm off-white (#F5F1E8)
TEXT_SOFT = (201, 198, 190)       # softer warm grey
ACCENT_RED = (199, 55, 47)        # pipe red
ACCENT_BRASS = (201, 164, 92)     # valve brass

LOGO_CENTER = (300, 320)
LOGO_RADIUS = 250  # visible radius of the artwork, direct on the background


def find_font(bold: bool, size: int) -> ImageFont.FreeTypeFont:
    candidates = [
        r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\segoeui.ttf",
        r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold
        else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/System/Library/Fonts/Supplemental/Arial Bold.ttf" if bold
        else "/System/Library/Fonts/Supplemental/Arial.ttf",
    ]
    for path in candidates:
        if Path(path).is_file():
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def make_background() -> Image.Image:
    """Dark graphite gradient with a subtle warm glow behind the logo."""
    y, x = np.mgrid[0:HEIGHT, 0:WIDTH].astype(np.float32)
    t = (x / WIDTH + y / HEIGHT) / 2.0
    top = np.array([25, 25, 29], dtype=np.float32)
    bottom = np.array([14, 14, 16], dtype=np.float32)
    rgb = top + (bottom - top) * t[..., None]

    glow_cx, glow_cy, glow_r = LOGO_CENTER[0], LOGO_CENTER[1], 500.0
    dist = np.sqrt(((x - glow_cx) ** 2 + (y - glow_cy) ** 2) / (glow_r ** 2))
    glow = np.clip(1.0 - dist, 0.0, 1.0) ** 2
    warm = np.array([86, 32, 27], dtype=np.float32) * 0.34
    rgb = rgb + glow[..., None] * warm

    return Image.fromarray(np.clip(rgb + 0.5, 0, 255).astype(np.uint8), "RGB")


def build() -> Image.Image:
    source, cx, cy, radius = load_source()
    canvas = make_background().convert("RGBA")
    draw = ImageDraw.Draw(canvas)

    # Logo directly on the background, no tile or frame.
    canvas_size = LOGO_RADIUS * 2 + 80
    logo = render_art(source, cx, cy, radius, canvas_size, LOGO_RADIUS)
    canvas.alpha_composite(
        logo,
        (LOGO_CENTER[0] - canvas_size // 2, LOGO_CENTER[1] - canvas_size // 2),
    )

    # Text block on the right.
    text_x = 604
    max_text_width = WIDTH - text_x - 64
    title_font = find_font(True, 124)
    title_bbox = draw.textbbox((0, 0), TITLE, font=title_font)
    title_w = title_bbox[2] - title_bbox[0]
    if title_w > max_text_width:
        size = int(title_font.size * max_text_width / title_w)
        title_font = find_font(True, size)
        title_bbox = draw.textbbox((0, 0), TITLE, font=title_font)
        title_w = title_bbox[2] - title_bbox[0]

    sub_font_size = 48
    sub_font = find_font(False, sub_font_size)
    for line in SUBTITLE_LINES:
        bbox = draw.textbbox((0, 0), line, font=sub_font)
        if bbox[2] - bbox[0] > max_text_width:
            sub_font_size = int(sub_font_size * max_text_width / (bbox[2] - bbox[0]))
            sub_font = find_font(False, sub_font_size)
            break
    sub_bboxes = [draw.textbbox((0, 0), line, font=sub_font) for line in SUBTITLE_LINES]
    sub_line_height = max(b[3] - b[1] for b in sub_bboxes)
    sub_line_gap = int(sub_font.size * 0.28)

    footer_font = find_font(False, 26)
    footer_bbox = draw.textbbox((0, 0), FOOTER, font=footer_font)
    footer_h = footer_bbox[3] - footer_bbox[1]

    accent_w, accent_h = 72, 6
    title_h = title_bbox[3] - title_bbox[1]
    gap_accent_title = 30
    gap_title_sub = 36
    gap_sub_footer = 52
    block_h = (
        accent_h
        + gap_accent_title
        + title_h
        + gap_title_sub
        + sub_line_height * len(SUBTITLE_LINES)
        + sub_line_gap
        + gap_sub_footer
        + footer_h
    )
    y = (HEIGHT - block_h) // 2

    draw.rounded_rectangle(
        [text_x, y, text_x + accent_w, y + accent_h],
        radius=accent_h // 2,
        fill=ACCENT_RED,
    )
    y += accent_h + gap_accent_title
    draw.text((text_x, y - title_bbox[1]), TITLE, font=title_font, fill=TEXT_MAIN)
    y += title_h + gap_title_sub
    for line, bbox in zip(SUBTITLE_LINES, sub_bboxes):
        draw.text((text_x, y - bbox[1]), line, font=sub_font, fill=TEXT_SOFT)
        y += sub_line_height + sub_line_gap
    y += gap_sub_footer - sub_line_gap
    draw.text((text_x, y - footer_bbox[1]), FOOTER, font=footer_font, fill=ACCENT_BRASS)

    return canvas.convert("RGB")


def main() -> None:
    image = build()
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUTPUT, "PNG", optimize=True)
    print(f"wrote {OUTPUT.relative_to(ROOT)}: {WIDTH}x{HEIGHT}, {OUTPUT.stat().st_size} bytes")
    WEBSITE_OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(WEBSITE_OUTPUT, "JPEG", quality=92, optimize=True)
    print(f"wrote {WEBSITE_OUTPUT.relative_to(ROOT)}: {WIDTH}x{HEIGHT}, {WEBSITE_OUTPUT.stat().st_size} bytes")


if __name__ == "__main__":
    main()
