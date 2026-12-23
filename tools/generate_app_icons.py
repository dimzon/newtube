#!/usr/bin/env python3
"""Generate NewTube's launcher, web and store icons from images/app_icon_source.png.

The source is a 1024x1024 RGBA illustration on a transparent background.  The
artwork is centred on its *minimum enclosing circle* (not its bounding box: the
pipe loop is lopsided, so a bbox-centred circle leaves it visibly off-centre)
and scaled to 0.88 of the visible adaptive-icon radius.  That leaves a little
air inside Android's 66dp safe circle and stops circle masks from clipping the
pipes.  All tiles use a flat #1C1C1E background; there is no wedge and no
invented second brand colour.

The alternate colourful pipe illustration is kept in the repository as
images/app_icon_source_colorful.png; only images/app_icon_source.png is built.

Usage:
    python tools/generate_app_icons.py
"""
from __future__ import annotations

import base64
import io
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "images" / "app_icon_source.png"

BACKGROUND = (28, 28, 30)  # #1C1C1E — dark grey, almost black
WEBSITE_OG_BG = (244, 245, 247)  # flat website background behind the OG-image mark
ART_RADIUS_FRACTION = 0.88  # of the visible circle radius (72dp viewport -> 36dp)
TILE_CORNER_RADIUS = 0.225  # rounded-square mask radius, fraction of tile size
ALPHA_FLOOR = 8  # ignore faint alpha fringe when measuring the enclosing circle
DENSITIES = {
    "mdpi": 1.0,
    "hdpi": 1.5,
    "xhdpi": 2.0,
    "xxhdpi": 3.0,
    "xxxhdpi": 4.0,
}

RES = ROOT / "smarttubetv" / "src" / "stmobile" / "res"
WEBSITE_ASSETS = ROOT / "website" / "src" / "static" / "assets"
GITHUB_ASSETS = ROOT / ".github" / "assets"


# --------------------------------------------------------------------------
# Source geometry: minimum enclosing circle
# --------------------------------------------------------------------------
def _convex_hull(points: np.ndarray) -> list[tuple[float, float]]:
    pts = sorted(set((float(x), float(y)) for x, y in points))
    if len(pts) <= 1:
        return pts

    def cross(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])

    lower: list[tuple[float, float]] = []
    for p in pts:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], p) <= 0:
            lower.pop()
        lower.append(p)
    upper: list[tuple[float, float]] = []
    for p in reversed(pts):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], p) <= 0:
            upper.pop()
        upper.append(p)
    return lower[:-1] + upper[:-1]


def _in_circle(circle, point, eps: float = 1e-9) -> bool:
    return math.hypot(point[0] - circle[0], point[1] - circle[1]) <= circle[2] + eps


def _diameter_circle(a, b):
    return ((a[0] + b[0]) / 2.0, (a[1] + b[1]) / 2.0, math.hypot(a[0] - b[0], a[1] - b[1]) / 2.0)


def _circumcircle(a, b, c):
    ax, ay = a
    bx, by = b
    cx, cy = c
    d = 2.0 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
    if abs(d) < 1e-12:
        return None
    a2 = ax * ax + ay * ay
    b2 = bx * bx + by * by
    c2 = cx * cx + cy * cy
    ux = (a2 * (by - cy) + b2 * (cy - ay) + c2 * (ay - by)) / d
    uy = (a2 * (cx - bx) + b2 * (ax - cx) + c2 * (bx - ax)) / d
    return (ux, uy, math.hypot(ax - ux, ay - uy))


def _cross(a, b, c):
    return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])


def _circle_two_points(points, p, q):
    circ = _diameter_circle(p, q)
    left = right = None
    for r in points:
        if _in_circle(circ, r):
            continue
        c = _circumcircle(p, q, r)
        if c is None:
            continue
        side = _cross(p, q, r)
        if side > 0 and (left is None or _cross(p, q, (c[0], c[1])) > _cross(p, q, (left[0], left[1]))):
            left = c
        elif side < 0 and (right is None or _cross(p, q, (c[0], c[1])) < _cross(p, q, (right[0], right[1]))):
            right = c
    if left is None and right is None:
        return circ
    if left is None:
        return right
    if right is None:
        return left
    return left if left[2] <= right[2] else right


def _circle_one_point(points, p):
    c = (p[0], p[1], 0.0)
    for i, q in enumerate(points):
        if not _in_circle(c, q):
            if c[2] == 0.0:
                c = _diameter_circle(p, q)
            else:
                c = _circle_two_points(points[: i + 1], p, q)
    return c


def minimum_enclosing_circle(points: np.ndarray) -> tuple[float, float, float]:
    """Smallest circle covering all boundary points (deterministic Welzl)."""
    hull = _convex_hull(points)
    shuffled = list(hull)
    random.Random(0).shuffle(shuffled)
    circle = None
    for i, p in enumerate(shuffled):
        if circle is None or not _in_circle(circle, p):
            circle = _circle_one_point(shuffled[: i + 1], p)
    if circle is None:
        raise SystemExit("source has no visible pixels")
    return circle


def load_source() -> tuple[Image.Image, float, float, float]:
    """Return clean source image and its minimum enclosing circle (cx, cy, r)."""
    source = Image.open(SOURCE).convert("RGBA")
    arr = np.array(source)
    arr[arr[..., 3] <= ALPHA_FLOOR] = 0
    source = Image.fromarray(arr, "RGBA")

    mask = arr[..., 3] > ALPHA_FLOOR
    padded = np.pad(mask, 1, constant_values=False)
    interior = (
        padded[1:-1, 1:-1]
        & padded[:-2, 1:-1]
        & padded[2:, 1:-1]
        & padded[1:-1, :-2]
        & padded[1:-1, 2:]
    )
    ys, xs = np.where(mask & ~interior)
    if len(xs) == 0:
        raise SystemExit("source has no visible pixels")
    points = np.column_stack([xs + 0.5, ys + 0.5])
    cx, cy, radius = minimum_enclosing_circle(points)
    return source, cx, cy, radius


# --------------------------------------------------------------------------
# Rendering helpers
# --------------------------------------------------------------------------
def resize_rgba(image: Image.Image, size: int) -> Image.Image:
    """Resize RGBA with premultiplied alpha (Lanczos)."""
    image = image.convert("RGBA")
    if image.size == (size, size):
        return image.copy()
    arr = np.asarray(image, dtype=np.float32) / 255.0
    alpha = arr[..., 3]
    prem = arr[..., :3] * alpha[..., None]
    channels = [
        np.asarray(
            Image.fromarray(np.ascontiguousarray(prem[..., i]), mode="F").resize(
                (size, size), Image.Resampling.LANCZOS
            ),
            dtype=np.float32,
        )
        for i in range(3)
    ]
    a = np.asarray(
        Image.fromarray(np.ascontiguousarray(alpha), mode="F").resize(
            (size, size), Image.Resampling.LANCZOS
        ),
        dtype=np.float32,
    )
    a = np.clip(a, 0.0, 1.0)
    rgb = np.stack(channels, axis=2)
    rgb = np.where(a[..., None] > 1e-6, rgb / np.maximum(a[..., None], 1e-6), 0.0)
    out = np.concatenate([np.clip(rgb, 0.0, 1.0), a[..., None]], axis=2)
    return Image.fromarray((out * 255.0 + 0.5).astype(np.uint8), "RGBA")


def render_art(source: Image.Image, cx: float, cy: float, radius: float,
               canvas_size: int, art_radius: float) -> Image.Image:
    """Render the artwork onto a transparent square, centred on its enclosing circle."""
    scale = art_radius / radius
    scaled_size = max(1, round(source.width * scale))
    art = resize_rgba(source, scaled_size)
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    ox = round(canvas_size / 2.0 - cx * scale)
    oy = round(canvas_size / 2.0 - cy * scale)
    canvas.alpha_composite(art, (ox, oy))
    return canvas


def shape_mask(size: int, circle: bool) -> Image.Image:
    ss = 4
    big = size * ss
    mask = Image.new("L", (big, big), 0)
    draw = ImageDraw.Draw(mask)
    if circle:
        draw.ellipse([0, 0, big - 1, big - 1], fill=255)
    else:
        draw.rounded_rectangle(
            [0, 0, big - 1, big - 1],
            radius=round(big * TILE_CORNER_RADIUS),
            fill=255,
        )
    return mask.resize((size, size), Image.Resampling.LANCZOS)


def icon_tile(source, cx, cy, radius, size: int, *, rounded: bool = True) -> Image.Image:
    """Static launcher/store icon: flat dark tile + art fitted to the circle radius."""
    art = render_art(source, cx, cy, radius, size, ART_RADIUS_FRACTION * size / 2.0)
    tile = Image.new("RGBA", (size, size), BACKGROUND + (255,))
    tile.alpha_composite(art)
    if rounded:
        mask = shape_mask(size, circle=False)
        arr = np.array(tile)
        arr[..., 3] = np.asarray(mask)
        tile = Image.fromarray(arr, "RGBA")
    return tile


def save_png(image: Image.Image, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, "PNG", optimize=True)


def save_webp(image: Image.Image, path: Path, *, lossless: bool = False) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if lossless:
        image.save(path, "WEBP", lossless=True, method=6)
    else:
        image.save(path, "WEBP", quality=95, method=6, alpha_quality=100)


def save_svg_wrapper(webp: Image.Image, path: Path) -> None:
    buf = io.BytesIO()
    webp.save(buf, "WEBP", quality=95, method=6, alpha_quality=100)
    data = base64.b64encode(buf.getvalue()).decode("ascii")
    svg = (
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" '
        'width="512" height="512">\n'
        '  <image width="512" height="512" href="data:image/webp;base64,' + data + '"/>\n'
        "</svg>\n"
    )
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(svg, encoding="utf-8")


def main() -> None:
    if not SOURCE.is_file():
        raise SystemExit(f"missing source: {SOURCE}")
    source, cx, cy, radius = load_source()
    print(f"source {SOURCE.relative_to(ROOT)}: {source.size[0]}x{source.size[1]}, "
          f"enclosing circle cx={cx:.2f} cy={cy:.2f} r={radius:.2f}, "
          f"art radius={ART_RADIUS_FRACTION:.2f} of visible radius")

    # Static tile icons (512px master).
    tile512 = icon_tile(source, cx, cy, radius, 512)
    tile320 = icon_tile(source, cx, cy, radius, 320)
    save_png(tile512, ROOT / "images" / "app_icon.png")
    save_png(tile320, ROOT / "images" / "app_icon_downscaled.png")
    save_webp(tile512, ROOT / "images" / "app_icon.webp")

    for directory in (GITHUB_ASSETS, WEBSITE_ASSETS):
        save_png(tile512, directory / "icon.png")
        save_webp(tile512, directory / "icon.webp")
        save_svg_wrapper(tile512, directory / "icon.svg")

    save_png(tile512, WEBSITE_ASSETS / "icon-512.png")
    save_png(
        icon_tile(source, cx, cy, radius, 180, rounded=False).convert("RGB"),
        WEBSITE_ASSETS / "apple-touch-icon.png",
    )
    save_png(tile512, ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "icon.png")

    # Android legacy launcher PNGs (API < 26).
    android_sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for density, px in android_sizes.items():
        save_png(icon_tile(source, cx, cy, radius, px), RES / f"mipmap-{density}" / "app_icon.png")

    # Adaptive icon foreground: 108dp layer, art inside 0.88 of the visible
    # 72dp circle radius (layer_size / 3), transparent background.  The launcher
    # applies @drawable/ic_launcher_background (#1C1C1E) and its own mask.
    for density, scale_factor in DENSITIES.items():
        layer_size = round(108 * scale_factor)
        fg = render_art(
            source, cx, cy, radius,
            layer_size,
            ART_RADIUS_FRACTION * layer_size / 3.0,
        )
        save_webp(fg, RES / f"mipmap-{density}" / "ic_launcher_foreground.webp")

    # Patch the icon mark in the social previews with the new tile.
    for og in (WEBSITE_ASSETS / "og-image.jpg", WEBSITE_ASSETS / "og-image-es.jpg"):
        if not og.is_file():
            continue
        image = Image.open(og).convert("RGB")
        draw = ImageDraw.Draw(image)
        draw.rectangle([75, 63, 122, 111], fill=WEBSITE_OG_BG)
        mark = tile512.resize((46, 46), Image.Resampling.LANCZOS)
        image.paste(mark, (76, 64), mark)
        image.save(og, "JPEG", quality=92, optimize=True)

    for path in sorted(
        list(ROOT.glob("images/app_icon*"))
        + [ROOT / ".github/assets/icon.webp", WEBSITE_ASSETS / "icon.webp"]
    ):
        print(f"{path.relative_to(ROOT)}: {path.stat().st_size} bytes")


if __name__ == "__main__":
    main()
