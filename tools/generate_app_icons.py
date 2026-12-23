#!/usr/bin/env python3
"""Generate NewTube's launcher, web and store icons from images/app_icon_source.png.

The source is a 1024x1024 RGBA illustration with a transparent background.  Its
opaque content is cropped tightly, centred on the smallest transparent square
that fits it (no extra artwork is added), and every target below is resampled
from that square with premultiplied alpha so transparent pixels do not bleed
into edges.

Usage:
    python tools/generate_app_icons.py
"""
from __future__ import annotations

import base64
import io
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "images" / "app_icon_source.png"

# Palette of the existing adaptive background (drawable/ic_launcher_background.xml).
NAVY = (30, 42, 120)
NAVY_DARK = (22, 32, 94)
BG_FLAT = (244, 245, 247)  # website background behind the OG-image mark

ALPHA_FLOOR = 4  # ignore invisible/near-zero alpha noise around the artwork
DENSITIES = {
    "mdpi": 1.0,
    "hdpi": 1.5,
    "xhdpi": 2.0,
    "xxhdpi": 3.0,
    "xxxhdpi": 4.0,
}

RES = ROOT / "smarttubetv" / "src" / "stmobile" / "res"
WEBSITE_ASSETS = ROOT / "website" / "src" / "static" / "assets"


def resize_rgba(image: Image.Image, size: int) -> Image.Image:
    """Resize RGBA with premultiplied alpha (Lanczos)."""
    image = image.convert("RGBA")
    if image.size == (size, size):
        return image.copy()
    arr = np.asarray(image, dtype=np.float32) / 255.0
    alpha = arr[..., 3]
    prem = arr[..., :3] * alpha[..., None]
    channels = [
        np.asarray(Image.fromarray(np.ascontiguousarray(prem[..., i]), mode="F")
                   .resize((size, size), Image.Resampling.LANCZOS), dtype=np.float32)
        for i in range(3)
    ]
    a = np.asarray(Image.fromarray(np.ascontiguousarray(alpha), mode="F")
                   .resize((size, size), Image.Resampling.LANCZOS), dtype=np.float32)
    a = np.clip(a, 0.0, 1.0)
    rgb = np.stack(channels, axis=2)
    rgb = np.where(a[..., None] > 1e-6, rgb / np.maximum(a[..., None], 1e-6), 0.0)
    out = np.concatenate([np.clip(rgb, 0.0, 1.0), a[..., None]], axis=2)
    return Image.fromarray((out * 255.0 + 0.5).astype(np.uint8), "RGBA")


def save_webp(image: Image.Image, path: Path, *, lossless: bool = False) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if lossless:
        image.save(path, "WEBP", lossless=True, method=6)
    else:
        image.save(path, "WEBP", quality=95, method=6, alpha_quality=100)


def save_png(image: Image.Image, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, "PNG", optimize=True)


def clean_transparent(image: Image.Image) -> Image.Image:
    """Zero RGB where alpha is zero so no hidden source colour can leak in tools."""
    arr = np.array(image.convert("RGBA"))
    arr[arr[..., 3] == 0, :3] = 0
    return Image.fromarray(arr, "RGBA")


def load_square() -> tuple[Image.Image, tuple[int, int, int, int], int]:
    """Tight-crop the transparent margin and centre on the smallest square canvas."""
    source = Image.open(SOURCE).convert("RGBA")
    alpha = np.asarray(source)[:, :, 3]
    ys, xs = np.where(alpha > ALPHA_FLOOR)
    if len(xs) == 0:
        raise SystemExit("source has no visible pixels")
    x0, y0, x1, y1 = int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1
    crop = clean_transparent(source.crop((x0, y0, x1, y1)))
    # The source leaves a few stray alpha 1-4 pixels in the empty corners; they are
    # outside the artwork (alpha>4 bbox) and show up as specks once resized.
    crop_arr = np.array(crop)
    crop_arr[crop_arr[..., 3] <= ALPHA_FLOOR] = 0
    crop = Image.fromarray(crop_arr, "RGBA")
    w, h = crop.size
    side = max(w, h)
    square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    square.alpha_composite(crop, ((side - w) // 2, (side - h) // 2))
    return square, (x0, y0, x1, y1), side


def make_foreground(square: Image.Image) -> tuple[Image.Image, float, float]:
    """108dp adaptive foreground at 4x (432px): artwork inside the 66dp safe circle."""
    layer = 432
    alpha = np.asarray(square)[:, :, 3]
    ys, xs = np.where(alpha > 8)
    cx = cy = (square.width - 1) / 2.0
    max_radius = float(np.sqrt((xs - cx) ** 2 + (ys - cy) ** 2).max())
    safe_radius = 33.0 / 108.0 * layer  # 132px at 4x
    scale = safe_radius / max_radius
    content = max(1, round(square.width * scale))
    fg = Image.new("RGBA", (layer, layer), (0, 0, 0, 0))
    art = resize_rgba(square, content)
    fg.alpha_composite(art, ((layer - art.width) // 2, (layer - art.height) // 2))
    return fg, max_radius, scale


def rounded_mask(size: int, radius: float) -> Image.Image:
    ss = 4
    big = Image.new("L", (size * ss, size * ss), 0)
    ImageDraw.Draw(big).rounded_rectangle(
        [0, 0, size * ss - 1, size * ss - 1], radius=round(size * ss * radius), fill=255)
    return big.resize((size, size), Image.Resampling.LANCZOS)


def navy_background(size: int, rounded: bool = True, radius: float = 0.225) -> Image.Image:
    """Adaptive-icon background (navy + lower-right wedge), optionally squircle-masked."""
    ss = 4
    w = size * ss
    bg = Image.new("RGBA", (w, w), NAVY + (255,))
    ImageDraw.Draw(bg).polygon([(w, 0), (w, w), (0, w)], fill=NAVY_DARK + (255,))
    if rounded:
        bg.putalpha(Image.new("L", (w, w), 0))
        mask = Image.new("L", (w, w), 0)
        ImageDraw.Draw(mask).rounded_rectangle(
            [0, 0, w - 1, w - 1], radius=round(w * radius), fill=255)
        bg.putalpha(mask)
    return resize_rgba(bg, size)


def fg_visible(fg432: Image.Image) -> Image.Image:
    """The central 72dp of the 108dp adaptive layer (what a launcher shows)."""
    side = 432 * 2 // 3  # 288
    off = (432 - side) // 2
    return fg432.crop((off, off, off + side, off + side))


def tile_icon(fg432: Image.Image, size: int, *, rounded: bool = True) -> Image.Image:
    """Launcher/store icon: navy background tile with the adaptive foreground."""
    tile = navy_background(size, rounded=rounded)
    tile.alpha_composite(resize_rgba(fg_visible(fg432), size))
    return tile


def main() -> None:
    if not SOURCE.is_file():
        raise SystemExit(f"missing source: {SOURCE}")
    square, bbox, side = load_square()
    fg432, max_radius, scale = make_foreground(square)
    print(f"source {SOURCE.relative_to(ROOT)}: content bbox={bbox} square={side}x{side}")
    print(f"adaptive scale={scale:.4f} max_radius={max_radius:.1f}px safe=132px "
          f"content={round(side * scale)}px")

    # Transparent masters: cropped artwork exactly as-is (no added background).
    master512_png = clean_transparent(resize_rgba(square, 512))
    master512_webp = master512_png
    transparent_targets = {
        ROOT / "images" / "app_icon.png": (master512_png, 512),
        ROOT / "images" / "app_icon_downscaled.png": (square, 320),
        ROOT / ".github" / "assets" / "icon.png": (master512_png, 512),
        WEBSITE_ASSETS / "icon.png": (master512_png, 512),
    }
    for path, (image, size) in transparent_targets.items():
        save_png(clean_transparent(resize_rgba(image, size)), path)
    webp_targets = {
        ROOT / "images" / "app_icon.webp": master512_webp,
        ROOT / ".github" / "assets" / "icon.webp": master512_webp,
        WEBSITE_ASSETS / "icon.webp": master512_webp,
    }
    for path, image in webp_targets.items():
        save_webp(clean_transparent(image), path)

    # SVG wrapper around the transparent WebP for any legacy icon.svg references.
    buf = io.BytesIO()
    master512_webp.save(buf, "WEBP", quality=95, method=6, alpha_quality=100)
    data = base64.b64encode(buf.getvalue()).decode("ascii")
    svg = ("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 512 512\" width=\"512\" height=\"512\">\n"
           "  <image width=\"512\" height=\"512\" href=\"data:image/webp;base64," + data + "\"/>\n"
           "</svg>\n")
    for path in [ROOT / ".github" / "assets" / "icon.svg", WEBSITE_ASSETS / "icon.svg"]:
        path.write_text(svg, encoding="utf-8")

    # Launcher icon (Android 7 legacy PNGs + fastlane/store icon + structured data).
    android_sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    mipmap = RES
    for density, px in android_sizes.items():
        tile = tile_icon(fg432, px)
        for name in ("app_icon.png", "app_icon_alt.png"):
            save_png(tile, mipmap / f"mipmap-{density}" / name)

    tile512 = tile_icon(fg432, 512)
    save_png(tile512, WEBSITE_ASSETS / "icon-512.png")
    save_png(tile512, ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "icon.png")
    apple = tile_icon(fg432, 180, rounded=False)
    save_png(apple.convert("RGB"), WEBSITE_ASSETS / "apple-touch-icon.png")

    # Adaptive icon layers: transparent foreground + monochrome silhouette.
    mono432 = Image.new("RGBA", (432, 432), (255, 255, 255, 0))
    mono_alpha = np.asarray(fg432)[:, :, 3]
    mono_arr = np.zeros((432, 432, 4), dtype=np.uint8)
    mono_arr[..., 0:3] = 255
    mono_arr[..., 3] = mono_alpha
    mono432 = Image.fromarray(mono_arr, "RGBA")
    for density, scale_factor in DENSITIES.items():
        px = round(108 * scale_factor)
        fg = clean_transparent(resize_rgba(fg432, px))
        mono = clean_transparent(resize_rgba(mono432, px))
        save_webp(fg, mipmap / f"mipmap-{density}" / "ic_launcher_foreground.webp")
        save_webp(mono, mipmap / f"mipmap-{density}" / "ic_launcher_monochrome.webp", lossless=True)

    # Patch the old mark (46x46 at 76,64) in the social previews with the new tile.
    for og in [WEBSITE_ASSETS / "og-image.jpg", WEBSITE_ASSETS / "og-image-es.jpg"]:
        if not og.is_file():
            continue
        image = Image.open(og).convert("RGB")
        draw = ImageDraw.Draw(image)
        draw.rectangle([75, 63, 122, 111], fill=BG_FLAT)
        mark = resize_rgba(tile_icon(fg432, 512), 46)
        image.paste(mark, (76, 64), mark)
        image.save(og, "JPEG", quality=92, optimize=True)

    # Report sizes for the transparent outputs.
    for path in sorted(list(ROOT.glob("images/app_icon*")) + [ROOT / ".github/assets/icon.webp",
                                                               WEBSITE_ASSETS / "icon.webp"]):
        print(f"{path.relative_to(ROOT)}: {path.stat().st_size} bytes")


if __name__ == "__main__":
    main()
