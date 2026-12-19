#!/usr/bin/env python3
"""Build the Android TV banner (640x360) with title and the launcher icon set.

Inputs:  assets-src/art/banner-raw.png  (1536x864, Z-Image Turbo)
         assets-src/art/icon-raw.png    (1024x1024, Z-Image Turbo)
Outputs: app/src/main/res/drawable-xhdpi/banner.png       640x360
         assets-src/art/icon-512.png                      512x512 RGBA
         app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent.parent
RES = PROJECT / "app" / "src" / "main" / "res"
BANNER_RAW = HERE / "banner-raw.png"
ICON_RAW = HERE / "icon-raw.png"

TITLE = "ЁЛКА-РАННЕР"
FONT_CANDIDATES = [
    "/System/Library/Fonts/Supplemental/Impact.ttf",
    "/System/Library/Fonts/Supplemental/Arial Black.ttf",
    "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
]

NAVY = (16, 22, 78)
SHADOW = (8, 10, 44)


def pick_font() -> str:
    for p in FONT_CANDIDATES:
        if Path(p).exists():
            return p
    raise FileNotFoundError("No bold font found")


def make_banner() -> Path:
    W, H = 640, 360
    SS = 4  # supersampling for crisp text
    src = Image.open(BANNER_RAW).convert("RGB")
    # center-crop to 16:9, then scale to 640x360 * SS
    sw, sh = src.size
    target_ratio = W / H
    if sw / sh > target_ratio:
        nw = int(round(sh * target_ratio))
        x0 = (sw - nw) // 2
        src = src.crop((x0, 0, x0 + nw, sh))
    elif sw / sh < target_ratio:
        nh = int(round(sw / target_ratio))
        y0 = (sh - nh) // 2
        src = src.crop((0, y0, sw, y0 + nh))
    canvas = src.resize((W * SS, H * SS), Image.Resampling.LANCZOS).convert("RGBA")

    font_path = pick_font()
    size = 66 * SS
    font = ImageFont.truetype(font_path, size)
    stroke = 5 * SS
    bbox = font.getbbox(TITLE)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    # Sky area to the right of the tree star, above the snowboarder's head.
    cx = 440 * SS
    top = 8 * SS
    tx = cx - (bbox[0] + bbox[2]) // 2
    ty = top - bbox[1]
    # Keep inside canvas with a margin.
    left = tx + bbox[0]
    right = tx + bbox[2]
    if right > W * SS - 8 * SS:
        tx -= right - (W * SS - 8 * SS)
    if left < 8 * SS:
        tx += 8 * SS - left

    # 1. Soft drop shadow (with stroke silhouette).
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ds = ImageDraw.Draw(shadow)
    off = 4 * SS
    ds.text((tx + off, ty + off + 1 * SS), TITLE, font=font,
            fill=SHADOW + (200,), stroke_width=stroke, stroke_fill=SHADOW + (200,))
    shadow = shadow.filter(ImageFilter.GaussianBlur(radius=3 * SS))
    canvas = Image.alpha_composite(canvas, shadow)

    # 2. Thick outline.
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    dl = ImageDraw.Draw(layer)
    dl.text((tx, ty), TITLE, font=font, fill=NAVY + (255,),
            stroke_width=stroke, stroke_fill=NAVY + (255,))
    canvas = Image.alpha_composite(canvas, layer)

    # 3. Gradient fill (white -> warm gold) clipped by glyph mask.
    mask = Image.new("L", canvas.size, 0)
    dm = ImageDraw.Draw(mask)
    dm.text((tx, ty), TITLE, font=font, fill=255)
    gy0 = ty + bbox[1]
    gy1 = ty + bbox[3]
    grad = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    gp = grad.load()
    stops = [(0.0, (255, 255, 255)), (0.45, (255, 244, 200)), (1.0, (255, 196, 52))]
    xs = canvas.size[0]
    for y in range(max(0, gy0), min(canvas.size[1], gy1 + 1)):
        t = (y - gy0) / max(1, gy1 - gy0)
        for i in range(len(stops) - 1):
            t0, c0 = stops[i]
            t1, c1 = stops[i + 1]
            if t0 <= t <= t1:
                u = (t - t0) / (t1 - t0)
                col = tuple(int(round(c0[k] + (c1[k] - c0[k]) * u)) for k in range(3)) + (255,)
                gp_row = col
                break
        for x in range(xs):
            gp[x, y] = gp_row
    canvas.paste(grad, (0, 0), mask)

    banner = canvas.convert("RGB").resize((W, H), Image.Resampling.LANCZOS)
    out = RES / "drawable-xhdpi" / "banner.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    banner.save(out, "PNG", optimize=True)
    return out


def rounded_mask(size: int, radius_frac: float, ss: int = 4) -> Image.Image:
    big = size * ss
    m = Image.new("L", (big, big), 0)
    d = ImageDraw.Draw(m)
    r = int(round(big * radius_frac))
    d.rounded_rectangle((0, 0, big - 1, big - 1), radius=r, fill=255)
    return m.resize((size, size), Image.Resampling.LANCZOS)


def make_icons() -> list[Path]:
    raw = Image.open(ICON_RAW).convert("RGB")
    if raw.size[0] != raw.size[1]:
        s = min(raw.size)
        x0 = (raw.size[0] - s) // 2
        y0 = (raw.size[1] - s) // 2
        raw = raw.crop((x0, y0, x0 + s, y0 + s))
    master = raw.resize((512, 512), Image.Resampling.LANCZOS).convert("RGBA")
    master.putalpha(rounded_mask(512, 0.22))
    icon512 = HERE / "icon-512.png"
    master.save(icon512, "PNG", optimize=True)

    outputs = [icon512]
    densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, px in densities.items():
        out = RES / folder / "ic_launcher.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        master.resize((px, px), Image.Resampling.LANCZOS).save(out, "PNG", optimize=True)
        outputs.append(out)
    return outputs


def main() -> None:
    banner = make_banner()
    print(f"banner: {banner} {Image.open(banner).size} {banner.stat().st_size} bytes")
    for p in make_icons():
        im = Image.open(p)
        print(f"icon: {p.relative_to(PROJECT)} {im.size} {im.mode} {p.stat().st_size} bytes")


if __name__ == "__main__":
    main()
