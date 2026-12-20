#!/usr/bin/env python3
"""Build layered sunset backdrop assets from locally generated raw artwork.

Inputs (assets-src/art/layers/):
  far-raw.png        2048x768  distant snowy peaks
  mid-raw.png        2048x768  middle ridges, forest, rocks
  near-raw.png       2048x768  foothills, snowdrifts, firs, rocks, cabins
  sky-clouds-raw.png 2048x512  thin clouds on black
  mid-clouds-raw.png 2048x512  valley clouds on black

Outputs (app/src/main/assets/textures/):
  bg_far.png, bg_mid.png, bg_near.png   RGBA cutouts (sky removed)
  sky_clouds.png, mid_clouds.png        RGB cloud strips on black (luma = alpha)

Also writes review composites to assets-src/art/layers/cut-*.png.
"""
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent.parent
LAYERS = HERE / "layers"
TEX = PROJECT / "app" / "src" / "main" / "assets" / "textures"

W, H = 2048, 768


def read_bgr(name: str) -> np.ndarray:
    img = cv2.imread(str(LAYERS / name), cv2.IMREAD_COLOR)
    if img is None:
        raise FileNotFoundError(LAYERS / name)
    if img.shape[1] != W or img.shape[0] != H:
        img = cv2.resize(img, (W, H), interpolation=cv2.INTER_AREA)
    return img


def skyline_mask(img: np.ndarray, thr: float = 12.0, min_y: int = 30) -> np.ndarray:
    """Column-wise topmost strong vertical edge = mountain/treeline silhouette."""
    f = img.astype(np.float32)
    h, w = f.shape[:2]
    # edge strength centred at y: difference over +/-2 rows
    up = np.maximum(np.arange(h) - 2, 0)
    dn = np.minimum(np.arange(h) + 2, h - 1)
    e = np.max(np.abs(f[dn] - f[up]), axis=2)
    skyline = np.zeros(w, np.int32)
    for x in range(w):
        col = e[:, x]
        y = min_y
        while y < h - 4:
            if col[y] > thr and col[min(h - 1, y + 2)] > thr * 0.5:
                break
            y += 1
        skyline[x] = min(y, h - 1)
    skyline = cv2.medianBlur(skyline.reshape(1, -1).astype(np.float32), 3).ravel().astype(np.int32)
    mask = np.zeros((h, w), np.float32)
    for x in range(w):
        mask[skyline[x]:, x] = 1.0
    return mask


def grabcut_mask(img: np.ndarray, top_bgd: int = 100, bot_fgd: int = 470) -> np.ndarray:
    """Foreground mask for the near layer (handles sky gaps between fir branches)."""
    h, w = img.shape[:2]
    mask = np.full((h, w), cv2.GC_PR_BGD, np.uint8)
    mask[:top_bgd, :] = cv2.GC_BGD
    mask[bot_fgd:, :] = cv2.GC_FGD
    bgd = np.zeros((1, 65), np.float64)
    fgd = np.zeros((1, 65), np.float64)
    cv2.grabCut(img, mask, None, bgd, fgd, 5, cv2.GC_INIT_WITH_MASK)
    sky = ((mask == cv2.GC_BGD) | (mask == cv2.GC_PR_BGD)).astype(np.uint8)
    num, labels = cv2.connectedComponents(sky, connectivity=8)
    top_labels = set(np.unique(labels[0, :])) - {0}
    sky = np.isin(labels, list(top_labels))
    fg = (~sky).astype(np.float32)
    # Fill tiny pin-holes inside foreground (smaller than ~40 px).
    num, labels, stats, _ = cv2.connectedComponentsWithStats((1 - fg).astype(np.uint8), connectivity=8)
    for i in range(1, num):
        if stats[i, cv2.CC_STAT_AREA] < 40:
            fg[labels == i] = 1.0
    return fg


def save_rgba_cutout(img: np.ndarray, fg: np.ndarray, out_name: str, preview_name: str) -> None:
    """Feather alpha, soften edges slightly and write an RGBA PNG.

    RGB is kept intact under the transparent area (the raw sky gradient), so
    mipmapping never bleeds a hard background colour into the silhouette.
    """
    # Trim one pixel of sky-blended fringe before feathering: removes the pale
    # outline without touching the soft painterly edge.
    eroded = cv2.erode((fg > 0.5).astype(np.uint8), np.ones((3, 3), np.uint8), iterations=1)
    alpha = cv2.GaussianBlur(eroded.astype(np.float32), (0, 0), 0.95)
    alpha = np.clip((alpha - 0.04) / 0.92, 0.0, 1.0)
    rgba = np.dstack([img, (alpha * 255.0 + 0.5).astype(np.uint8)])
    out = TEX / out_name
    out.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(cv2.cvtColor(rgba, cv2.COLOR_BGRA2RGBA)).save(out, "PNG", optimize=True, compress_level=9)

    # Review composite on a neutral violet sky.
    bg = np.zeros_like(img)
    bg[:] = (196, 140, 168)  # BGR
    a = alpha[..., None]
    comp = (img * a + bg * (1 - a)).astype(np.uint8)
    cv2.imwrite(str(LAYERS / preview_name), cv2.resize(comp, (1024, 384), interpolation=cv2.INTER_AREA))
    print(f"{out_name}: {out.stat().st_size / 1e6:.2f} MB, alpha mean {alpha.mean():.3f}")


def make_seamless_h(img: np.ndarray, overlap_frac: float = 0.14) -> np.ndarray:
    """Crossfade the right tail into the left head so the strip tiles horizontally."""
    h, w = img.shape[:2]
    o = max(2, int(round(w * overlap_frac)))
    left = img[:, :o].astype(np.float32)
    right = img[:, w - o:].astype(np.float32)
    middle = img[:, o:w - o]
    t = np.linspace(0.0, 1.0, o, dtype=np.float32)
    s = t * t * (3.0 - 2.0 * t)
    blended = right * (1.0 - s[None, :, None]) + left * s[None, :, None]
    out = np.concatenate([blended, middle], axis=1)
    return cv2.resize(out.astype(np.uint8), (w, h), interpolation=cv2.INTER_AREA)


def process_clouds(raw_name: str, out_name: str, out_h: int, crop_band: bool) -> None:
    img = cv2.imread(str(LAYERS / raw_name), cv2.IMREAD_COLOR)
    if img is None:
        raise FileNotFoundError(LAYERS / raw_name)
    if crop_band:
        luma = img.astype(np.float32).max(axis=2) / 255.0
        rows = np.where(luma.mean(axis=1) > 0.035)[0]
        if len(rows):
            y0 = max(0, rows[0] - 18)
            y1 = min(img.shape[0], rows[-1] + 26)
            img = img[y0:y1]
    img = cv2.resize(img, (2048, out_h), interpolation=cv2.INTER_AREA)
    # fade top/bottom rows to black so the shader's luma-alpha closes smoothly
    luma = img.astype(np.float32) / 255.0
    grad = np.ones(out_h, np.float32)
    edge = max(8, out_h // 10)
    ramp = np.linspace(0.0, 1.0, edge, dtype=np.float32)
    ramp = ramp * ramp * (3 - 2 * ramp)
    grad[:edge] *= ramp
    grad[-edge:] *= ramp[::-1]
    img = np.clip(luma * grad[:, None, None] * 255.0 + 0.5, 0, 255).astype(np.uint8)
    img = make_seamless_h(img, 0.12)
    out = TEX / out_name
    Image.fromarray(cv2.cvtColor(img, cv2.COLOR_BGR2RGB)).save(out, "PNG", optimize=True, compress_level=9)
    prev = cv2.resize(img, (1024, max(1, out_h // 2)), interpolation=cv2.INTER_AREA)
    cv2.imwrite(str(LAYERS / ("preview-" + out_name)), prev)
    print(f"{out_name}: {img.shape[1]}x{img.shape[0]}, {out.stat().st_size / 1e6:.2f} MB")


def main() -> None:
    TEX.mkdir(parents=True, exist_ok=True)

    far = read_bgr("far-raw.png")
    save_rgba_cutout(far, skyline_mask(far, 12.0), "bg_far.png", "cut-far.png")

    mid = read_bgr("mid-raw.png")
    save_rgba_cutout(mid, skyline_mask(mid, 12.0), "bg_mid.png", "cut-mid.png")

    near = read_bgr("near-raw.png")
    save_rgba_cutout(near, grabcut_mask(near), "bg_near.png", "cut-near.png")

    process_clouds("sky-clouds-raw.png", "sky_clouds.png", 512, crop_band=False)
    process_clouds("mid-clouds-raw.png", "mid_clouds.png", 384, crop_band=True)


if __name__ == "__main__":
    main()
