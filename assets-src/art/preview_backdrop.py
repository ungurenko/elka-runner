#!/usr/bin/env python3
"""Offline preview of the layered backdrop shader (same math as Backdrop.java / Shaders.java).

Usage: preview_backdrop.py [pitch_deg] [out.png]
"""
import sys
from pathlib import Path

import cv2
import numpy as np

HERE = Path(__file__).resolve().parent
TEX = HERE.parent.parent / "app" / "src" / "main" / "assets" / "textures"

W, H = 960, 540
FOV_Y = 56.0
ARC = np.radians(140.0)
SUN_AZ = np.radians(-40.0)
SUN_EL = np.radians(9.5)
HAZE_COOL = np.array([0.62, 0.66, 0.96], np.float32)
HAZE_WARM = np.array([1.00, 0.78, 0.68], np.float32)
MIST_COOL = np.array([0.60, 0.62, 0.97], np.float32)
MIST_WARM = np.array([1.00, 0.80, 0.72], np.float32)

LAYERS = [
    # radius, elevMin, elevMax, sat, contrast, bright, mip, hazeBase, hazeLow, hazeWarm, alpha, lowStart, lowEnd, bottomFade, edgeFade, file
    (950.0, -16.0, 24.0, 0.70, 0.88, 1.10, 1.5, 0.24, 0.30, 0.50, 1.0, 0.30, 0.82, 0.12, 0.045, "bg_far.png"),
    (380.0, -15.0, 13.0, 0.90, 0.98, 1.04, 0.6, 0.12, 0.24, 0.40, 1.0, 0.36, 0.86, 0.14, 0.045, "bg_mid.png"),
    (135.0, -11.0,  8.0, 1.02, 1.04, 1.00, 0.0, 0.03, 0.16, 0.30, 1.0, 0.45, 0.95, 0.08, 0.045, "bg_near.png"),
]


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def load(name, blur=0.0):
    p = TEX / name
    im = cv2.imread(str(p), cv2.IMREAD_UNCHANGED)
    im = cv2.cvtColor(im, cv2.COLOR_BGRA2RGBA if im.shape[2] == 4 else cv2.COLOR_BGR2RGB)
    im = im.astype(np.float32) / 255.0
    if blur > 0:
        im = cv2.GaussianBlur(im, (0, 0), blur)
    return im


def sample(tex, u, v, wrap_s=False, blur_mip=0.0):
    h, w = tex.shape[:2]
    if wrap_s:
        u = np.mod(u, 1.0)
    else:
        u = np.clip(u, 0.0, 1.0)
    v = np.clip(v, 0.0, 1.0)
    mx = (u * (w - 1)).astype(np.float32)
    my = (v * (h - 1)).astype(np.float32)
    if blur_mip > 0:
        k = max(1, int(round(2 ** blur_mip)))
        if k > 1:
            tex = cv2.resize(tex, (max(1, w // k), max(1, h // k)), interpolation=cv2.INTER_AREA)
            h, w = tex.shape[:2]
            mx = (u * (w - 1)).astype(np.float32)
            my = (v * (h - 1)).astype(np.float32)
    out = cv2.remap(tex, mx, my, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
    if out.ndim == 2:
        out = out[..., None]
    return out


def make_rays(pitch_deg, yaw_deg=0.0, roll_deg=0.0, aspect=W / H):
    xs = (np.arange(W) + 0.5) / W * 2.0 - 1.0
    ys = 1.0 - (np.arange(H) + 0.5) / H * 2.0
    nx, ny = np.meshgrid(xs, ys)
    p = np.radians(pitch_deg)
    yaw = np.radians(yaw_deg)
    # forward along -Z pitched by p and yawed around Y
    fwd = np.array([np.sin(yaw) * np.cos(p), np.sin(p), -np.cos(yaw) * np.cos(p)], np.float32)
    right = np.cross(fwd, np.array([0.0, 1.0, 0.0], np.float32))
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd)
    up /= np.linalg.norm(up)
    if roll_deg:
        r = np.radians(roll_deg)
        right, up = right * np.cos(r) + up * np.sin(r), up * np.cos(r) - right * np.sin(r)
    tan_y = np.tan(np.radians(FOV_Y * 0.5))
    tan_x = tan_y * aspect
    d = fwd[None, None, :] + right[None, None, :] * (nx * tan_x)[..., None] + up[None, None, :] * (ny * tan_y)[..., None]
    d /= np.linalg.norm(d, axis=2, keepdims=True)
    bg_right = np.array([np.cos(yaw), 0.0, np.sin(yaw)], np.float32)
    bg_fwd = np.array([np.sin(yaw), 0.0, -np.cos(yaw)], np.float32)
    dl = np.stack([np.einsum('ijk,k->ij', d, bg_right), d[..., 1], np.einsum('ijk,k->ij', d, bg_fwd)], axis=2).astype(np.float32)
    az = np.arctan2(dl[..., 0], dl[..., 2])
    elev = np.arcsin(np.clip(dl[..., 1], -1, 1))
    return d, dl, az, elev


def sun_local():
    return np.array([np.sin(SUN_AZ) * np.cos(SUN_EL), np.sin(SUN_EL), np.cos(SUN_AZ) * np.cos(SUN_EL)], np.float32)


def render(pitch_deg=-10.26, p_lat=0.0, p_vert=0.0, yaw_deg=0.0, time=0.0):
    d, dl, az, elev = make_rays(pitch_deg, yaw_deg)
    sl = sun_local()
    dAz = np.arctan2(np.sin(az - SUN_AZ), np.cos(az - SUN_AZ))
    sun_wide = np.exp(-(dAz * dAz) / (2 * 0.95 ** 2))

    # sky
    hor = np.array([0.87, 0.64, 0.69]) * (1 - sun_wide[..., None]) + np.array([1.00, 0.73, 0.55]) * sun_wide[..., None]
    mid = np.array([0.70, 0.59, 0.81]) * (1 - sun_wide[..., None]) + np.array([0.87, 0.67, 0.72]) * sun_wide[..., None]
    zen = np.array([0.40, 0.40, 0.74]) * (1 - sun_wide[..., None]) + np.array([0.48, 0.44, 0.76]) * sun_wide[..., None]
    u = np.clip(elev / 0.45, -0.2, 1.4)
    s_mid = smoothstep(0.0, 0.62, u)[..., None]
    s_zen = smoothstep(0.48, 1.15, u)[..., None]
    col = hor * (1 - s_mid) + mid * s_mid
    col = col * (1 - s_zen) + zen * s_zen

    cloud = load("sky_clouds.png")
    cu = 0.5 + az / np.pi
    cv = (0.2967 - elev) / 0.3665
    c_edge = smoothstep(-0.04, 0.10, cv) * (1 - smoothstep(0.90, 1.04, cv))
    c1 = sample(cloud, cu + time * 0.0030, cv, wrap_s=True)
    a1 = smoothstep(0.22, 0.62, c1.max(axis=2)) * c_edge
    c2 = sample(cloud, 0.5 - az / np.pi * 0.72 + 0.23 - time * 0.0017, cv * 0.9 + 0.06, wrap_s=True)
    a2 = smoothstep(0.24, 0.64, c2.max(axis=2)) * c_edge
    col = col * (1 - np.clip(a1 * 0.36, 0, 0.74))[..., None] + c1[..., :3] * np.clip(a1 * 0.36, 0, 0.74)[..., None]
    col = col * (1 - np.clip(a2 * 0.19, 0, 0.50))[..., None] + c2[..., :3] * 0.94 * np.clip(a2 * 0.19, 0, 0.50)[..., None]

    dot_sun = np.clip(np.einsum('ijk,k->ij', dl, sl), -1, 1)
    ang = np.arccos(dot_sun)
    core = 1 - smoothstep(0.0055, 0.0125, ang)
    g1 = np.exp(-(ang ** 2) / (2 * 0.055 ** 2))
    g2 = np.exp(-(ang ** 2) / (2 * 0.20 ** 2))
    g3 = np.exp(-(ang ** 2) / (2 * 0.50 ** 2))
    band = np.exp(-(ang ** 2) / (2 * 0.75 ** 2)) * np.exp(-np.maximum(elev, 0) * 2.2)
    col += np.array([1.00, 0.94, 0.80]) * (core * 1.35)[..., None]
    col += np.array([1.00, 0.80, 0.56]) * (g1 * 0.40)[..., None]
    col += np.array([1.00, 0.65, 0.44]) * (g2 * 0.22)[..., None]
    col += np.array([1.00, 0.56, 0.40]) * ((g3 * 0.11 + band * 0.12))[..., None]
    col = np.clip(col, 0, 1)

    # layers
    for L in LAYERS:
        radius, emin, emax, sat, con, bri, mip, hb, hl, hw, alpha, ls, le, bf, ef, name = L
        tex = load(name)
        laz = az + p_lat / radius
        lel = elev + p_vert / radius
        uu = 0.5 + laz / ARC
        vv = (np.radians(emax) - lel) / (np.radians(emax) - np.radians(emin))
        edge = smoothstep(0.0, ef, uu) * (1 - smoothstep(1 - ef, 1.0, uu))
        bottom = 1 - smoothstep(1 - bf, 1.0, vv)
        smp = sample(tex, uu, vv, blur_mip=mip if mip >= 0.5 else 0.0)
        rgb = smp[..., :3]
        l = np.einsum('ijk,k->ij', rgb, np.array([0.2126, 0.7152, 0.0722], np.float32))
        rgb = l[..., None] * (1 - sat) + rgb * sat
        rgb = np.maximum((rgb - 0.5) * con + 0.5, 0.0) * bri
        low = smoothstep(ls, le, vv)
        haze = np.clip(hb + hl * low, 0, 0.92)
        sun_prox = np.exp(-(dAz ** 2) / (2 * 0.62 ** 2)) * hw
        hz = HAZE_COOL * (1 - sun_prox[..., None]) + HAZE_WARM * sun_prox[..., None]
        rgb = rgb * (1 - haze[..., None]) + hz * haze[..., None]
        a = smp[..., 3] * edge * bottom * alpha
        col = rgb * a[..., None] + col * (1 - a[..., None])

        if name == "bg_far.png":
            # clouds between peaks
            mc = load("mid_clouds.png")
            for (rad, emn, emx, drift, off, op, lo, hi, tint) in [
                (560.0, -5.0, 9.0, 0.0030, 0.0, 0.60, 0.22, 0.62, (1.00, 0.95, 0.96)),
                (460.0, -4.0, 8.0, -0.0018, 0.37, 0.34, 0.26, 0.65, (0.96, 0.94, 1.04)),
            ]:
                caz = az + p_lat / rad
                cel = elev + p_vert / rad
                cuu = 0.5 + caz / ARC + drift + off
                cvv = (np.radians(emx) - cel) / (np.radians(emx) - np.radians(emn))
                c = sample(mc, cuu, cvv, wrap_s=True)[..., :3]
                lum = c.max(axis=2)
                ca = smoothstep(lo, hi, lum) * op
                fade = smoothstep(0.0, 0.14, cvv) * (1 - smoothstep(0.84, 1.0, cvv))
                ca *= fade
                col = c * np.array(tint) * ca[..., None] + col * (1 - ca[..., None])

        if name == "bg_mid.png":
            # valley mist
            noise = load_noise()
            bandv = np.exp(-(((elev + 0.030) / 0.050) ** 2))
            fill = np.exp(-(((elev + 0.015) / 0.115) ** 2)) * 0.42
            mask = np.clip(bandv + fill, 0, 1)
            n1 = sample(noise, az * 0.90 + time * 0.012, (elev + 0.35) * 2.1, wrap_s=True)[..., 0]
            n2 = sample(noise, az * 1.55 - time * 0.008 + 0.31, (elev + 0.35) * 3.4 + 0.43, wrap_s=True)[..., 1]
            wisps = smoothstep(0.22, 0.78, n1 * 0.72 + n2 * 0.42)
            ma = np.clip(mask * (0.30 + 0.70 * wisps) * 0.68, 0, 0.85)
            mprox = np.exp(-(dAz ** 2) / (2 * 0.80 ** 2)) * 0.40
            mcol = MIST_COOL * (1 - mprox[..., None]) + MIST_WARM * mprox[..., None]
            col = mcol * ma[..., None] + col * (1 - ma[..., None])

    # sun bloom
    g1 = np.exp(-(ang ** 2) / (2 * 0.018 ** 2))
    g2 = np.exp(-(ang ** 2) / (2 * 0.075 ** 2))
    g3 = np.exp(-(ang ** 2) / (2 * 0.22 ** 2))
    g4 = np.exp(-(ang ** 2) / (2 * 0.52 ** 2))
    col += np.array([1.00, 0.86, 0.64]) * (g1 * 0.34)[..., None]
    col += np.array([1.00, 0.72, 0.46]) * (g2 * 0.24)[..., None]
    col += np.array([1.00, 0.56, 0.36]) * (g3 * 0.17)[..., None]
    col += np.array([0.96, 0.50, 0.40]) * (g4 * 0.075)[..., None]
    return np.clip(col, 0, 1)


_NOISE = None


def load_noise():
    global _NOISE
    if _NOISE is None:
        # match Texture.makeMistNoiseTexture
        h, w = 128, 256
        rng = np.random.default_rng(1)
        img = np.zeros((h, w, 4), np.float32)
        # quick tileable value noise via low-res random upsampled smoothly
        def tile_noise(n, seed):
            g = np.random.default_rng(seed).random((n, n)).astype(np.float32)
            g = np.tile(g, (3, 3))
            big = cv2.resize(g, (w * 3, h * 3), interpolation=cv2.INTER_CUBIC)
            return big[h:2 * h, w:2 * w]
        def vn(n, seed):
            g = np.random.default_rng(seed).random((n + 1, n + 1)).astype(np.float32)
            g[:, -1] = g[:, 0]
            g[-1, :] = g[0, :]
            return cv2.resize(g, (w, h), interpolation=cv2.INTER_CUBIC)
        r = 0.55 * vn(4, 71) + 0.30 * vn(8, 13) + 0.15 * vn(16, 97)
        g = 0.50 * vn(6, 5) + 0.30 * vn(12, 23) + 0.20 * vn(24, 41)
        b = vn(3, 19)
        img[..., 0] = np.clip(r, 0, 1)
        img[..., 1] = np.clip(g, 0, 1)
        img[..., 2] = np.clip(b, 0, 1)
        _NOISE = img
    return _NOISE


def main():
    pitch = float(sys.argv[1]) if len(sys.argv) > 1 else -10.26
    out = sys.argv[2] if len(sys.argv) > 2 else "/tmp/backdrop_preview.png"
    img = render(pitch)
    cv2.imwrite(out, cv2.cvtColor((img * 255).astype(np.uint8), cv2.COLOR_RGB2BGR))
    print("saved", out)


if __name__ == "__main__":
    main()
