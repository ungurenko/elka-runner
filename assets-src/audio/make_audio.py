#!/usr/bin/env python3
import argparse
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import wave

import numpy as np

SR = 44100
HERE = os.path.dirname(os.path.abspath(__file__))
PROJECT = os.path.abspath(os.path.join(HERE, "..", ".."))
ASSETS_AUDIO = os.path.join(PROJECT, "app", "src", "main", "assets", "audio")
WAV_DIR = os.path.join(HERE, "wav")
RAW_MUSIC = os.path.join(HERE, "music-raw", "music-raw-seed71.wav")
LOOP_WAV = os.path.join(HERE, "music-loop.wav")
MUSIC_OGG = os.path.join(ASSETS_AUDIO, "music.ogg")

TARGET_LUFS = -14.0
TARGET_PEAK_DB = -1.0
SFX_PEAK_DB = -3.0
XFADE_S = 1.5
OGG_QUALITY = 4


def find_vorbis_ffmpeg():
    candidates = []
    if os.environ.get("FFMPEG_VORBIS"):
        candidates.append(os.environ["FFMPEG_VORBIS"])
    which = shutil.which("ffmpeg")
    if which:
        candidates.append(which)
    candidates.append("/opt/homebrew/bin/ffmpeg")
    home = os.path.expanduser("~")
    candidates += sorted(glob.glob(os.path.join(home, "Library", "Application Support", "*", "runtime", "venv", "lib", "python*", "site-packages", "imageio_ffmpeg", "binaries", "ffmpeg-*")))
    for c in candidates:
        if c and os.path.exists(c):
            try:
                out = subprocess.run([c, "-hide_banner", "-encoders"], capture_output=True, text=True).stdout
            except OSError:
                continue
            if re.search(r"\blibvorbis\b", out):
                return c
    raise RuntimeError("ffmpeg with libvorbis encoder not found; set FFMPEG_VORBIS")


FFMPEG = None


def ffmpeg():
    global FFMPEG
    if FFMPEG is None:
        FFMPEG = find_vorbis_ffmpeg()
    return FFMPEG


def read_f32(path, sr=SR, ch=2):
    raw = subprocess.run(
        [ffmpeg(), "-v", "error", "-i", path, "-f", "f32le", "-acodec", "pcm_f32le", "-ar", str(sr), "-ac", str(ch), "pipe:1"],
        check=True,
        capture_output=True,
    ).stdout
    return np.frombuffer(raw, dtype="<f4").reshape(-1, ch).astype(np.float64)


def encode_ogg(wav_path, ogg_path, channels, quality=OGG_QUALITY):
    os.makedirs(os.path.dirname(ogg_path), exist_ok=True)
    subprocess.run(
        [ffmpeg(), "-hide_banner", "-v", "error", "-y", "-i", wav_path, "-c:a", "libvorbis", "-q:a", str(quality), "-ar", str(SR), "-ac", str(channels), ogg_path],
        check=True,
    )


def write_wav(path, data, sr=SR):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = np.asarray(data, dtype=np.float64)
    pcm = np.round(np.clip(data, -1.0, 1.0) * 32767.0).astype("<i2")
    channels = 1 if pcm.ndim == 1 else pcm.shape[1]
    with wave.open(path, "wb") as w:
        w.setnchannels(channels)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(pcm.tobytes())


def rms_db(x):
    r = float(np.sqrt(np.mean(np.square(x))))
    return 20.0 * np.log10(r + 1e-12)


def measure_loudness(x, sr=SR):
    ch = 1 if x.ndim == 1 else x.shape[1]
    p = subprocess.run(
        [ffmpeg(), "-hide_banner", "-nostats", "-f", "f32le", "-ar", str(sr), "-ac", str(ch), "-i", "pipe:0", "-af", "loudnorm=print_format=json", "-f", "null", "-"],
        input=np.ascontiguousarray(x, dtype="<f4").tobytes(),
        capture_output=True,
    )
    text = p.stderr.decode("utf-8", "replace")
    blocks = re.findall(r"\{[^{}]*\"input_i\"[^{}]*\}", text, re.S)
    if not blocks:
        raise RuntimeError("loudnorm measurement failed: " + text[-400:])
    d = json.loads(blocks[-1])
    return {
        "lufs": float(d["input_i"]),
        "true_peak_db": float(d["input_tp"]),
        "lra": float(d["input_lra"]),
        "thresh": float(d["input_thresh"]),
    }


def wrap_crossfade(x, sr=SR, cut_s=None, xfade_s=XFADE_S):
    n = len(x)
    L = int(round(xfade_s * sr))
    p = n - L if cut_s is None else int(round(cut_s * sr))
    y = x[:p].copy()
    theta = np.linspace(0.0, np.pi / 2.0, L, endpoint=False)
    fade_in = np.sin(theta)[:, None] if y.ndim == 2 else np.sin(theta)
    fade_out = np.cos(theta)[:, None] if y.ndim == 2 else np.cos(theta)
    y[:L] = x[p:p + L] * fade_out + x[:L] * fade_in
    return y


def seam_jump(x):
    d = np.abs(np.diff(x, axis=0))
    typical = float(np.percentile(d, 99.9))
    jump = float(np.max(np.abs(x[0] - x[-1])))
    return jump, typical


def estimate_beat(x, sr=SR):
    mono = x.mean(axis=1)
    hop = 256
    win = 1024
    nf = 1 + (len(mono) - win) // hop
    idx = np.arange(win)[None, :] + hop * np.arange(nf)[:, None]
    frames = mono[idx] * np.hanning(win)[None, :]
    mag = np.abs(np.fft.rfft(frames, axis=1))
    flux = np.maximum(0.0, np.diff(np.log1p(20.0 * mag), axis=0)).sum(axis=1)
    flux = flux - flux.mean()
    ac = np.correlate(flux, flux, "full")[len(flux) - 1:]
    fps = sr / hop
    lo = int(fps * 60.0 / 140.0)
    hi = int(fps * 60.0 / 95.0)
    lag = lo + int(np.argmax(ac[lo:hi]))
    return 60.0 * fps / lag


def flux_onset_peak(flux, t_flux, near_s, window_s=0.07):
    sel = np.where(np.abs(t_flux - near_s) <= window_s)[0]
    if len(sel) == 0:
        return None
    i = sel[int(np.argmax(flux[sel]))]
    if flux[i] <= 0:
        return None
    return float(t_flux[i])


def detect_fade_cut(x, sr=SR):
    mono = x.mean(axis=1)
    hop = int(0.01 * sr)
    win = int(0.03 * sr)
    nf = 1 + (len(mono) - win) // hop
    idx = np.arange(win)[None, :] + hop * np.arange(nf)[:, None]
    env = 20.0 * np.log10(np.sqrt(np.mean(mono[idx] ** 2, axis=1)) + 1e-12)
    t = (np.arange(nf) * hop + win / 2.0) / sr
    end_t = len(mono) / sr
    end_level = float(np.median(env[t > end_t - 0.25]))
    ref_sel = (t >= end_t - 3.0) & (t <= end_t - 2.3)
    ref = float(np.median(env[ref_sel]))
    above = np.where(env >= ref - 1.5)[0]
    if len(above) == 0:
        return None
    fade_t = float(t[above[-1]])
    fades = (end_level < ref - 12.0) and (fade_t < end_t - 0.5) and (fade_t > end_t * 0.5)
    return {
        "reference_level_db": round(ref, 2),
        "end_level_db": round(end_level, 2),
        "fade_start_s": round(fade_t, 3),
        "fades": bool(fades),
    }


def apply_alimiter(x, sr=SR, limit_db=TARGET_PEAK_DB):
    channels = 1 if x.ndim == 1 else x.shape[1]
    limit = 10.0 ** (limit_db / 20.0)
    p = subprocess.run(
        [ffmpeg(), "-hide_banner", "-v", "error", "-f", "f32le", "-ar", str(sr), "-ac", str(channels), "-i", "pipe:0",
         "-af", f"alimiter=limit={limit:.6f}:attack=5:release=50:level=false:latency=true",
         "-f", "f32le", "-ar", str(sr), "-ac", str(channels), "pipe:1"],
        input=np.ascontiguousarray(x, dtype="<f4").tobytes(),
        capture_output=True,
        check=True,
    )
    y = np.frombuffer(p.stdout, dtype="<f4").reshape(-1, channels).astype(np.float64)
    if len(y) < len(x):
        y = np.vstack([y, np.zeros((len(x) - len(y), channels))])
    return y[:len(x)]


def normalize_music(x, sr=SR, target_lufs=TARGET_LUFS, peak_db=TARGET_PEAK_DB):
    before = measure_loudness(x, sr)
    y = x
    limited = False
    for _ in range(4):
        m = measure_loudness(y, sr)
        gain_db = target_lufs - m["lufs"]
        if abs(gain_db) < 0.02 and m["true_peak_db"] <= peak_db + 0.05:
            break
        y = y * (10.0 ** (gain_db / 20.0))
        if 20.0 * np.log10(np.max(np.abs(y)) + 1e-12) > peak_db:
            y = apply_alimiter(y, sr, peak_db)
            limited = True
    after = measure_loudness(y, sr)
    return y, before, after, limited


def process_music(raw_path=RAW_MUSIC):
    os.makedirs(ASSETS_AUDIO, exist_ok=True)
    x = read_f32(raw_path, SR, 2)
    n = len(x)
    overall = rms_db(x)
    tail = {f"{w}s": round(rms_db(x[-int(w * SR):]), 2) for w in (1.5, 0.5, 0.2, 0.1, 0.05)}
    head = {f"{w}s": round(rms_db(x[:int(w * SR)]), 2) for w in (1.5, 0.5, 0.1)}
    raw_jump, raw_typ = seam_jump(x)

    bpm = estimate_beat(x, SR)
    beat_s = 60.0 / bpm
    fade = detect_fade_cut(x, SR)

    info = {
        "raw_path": raw_path,
        "raw_duration_s": round(n / SR, 3),
        "raw_peak_db": round(20 * np.log10(np.max(np.abs(x)) + 1e-12), 2),
        "raw_rms_db": round(overall, 2),
        "raw_head_rms_db": head,
        "raw_tail_rms_db": tail,
        "raw_seam_jump": round(raw_jump, 5),
        "raw_typical_sample_step_p999": round(raw_typ, 5),
        "estimated_bpm": round(float(bpm), 1),
        "fade_analysis": fade,
    }

    if fade and fade["fades"]:
        L = float(min(0.35, max(0.20, 0.5 * beat_s)))
        cut_s = fade["fade_start_s"] - 0.06
        mono = x.mean(axis=1)
        hop = 256
        win = 1024
        nf = 1 + (len(mono) - win) // hop
        idx = np.arange(win)[None, :] + hop * np.arange(nf)[:, None]
        frames = mono[idx] * np.hanning(win)[None, :]
        mag = np.abs(np.fft.rfft(frames, axis=1))
        flux = np.maximum(0.0, np.diff(np.log1p(20.0 * mag), axis=0)).sum(axis=1)
        t_flux = (np.arange(len(flux)) * hop + win / 2.0) / SR
        snapped = flux_onset_peak(flux, t_flux, cut_s, 0.07)
        if snapped is not None and snapped < fade["fade_start_s"] - 0.02:
            cut_s = snapped
        cut_s = float(round(cut_s, 3))
        y = wrap_crossfade(x, SR, cut_s=cut_s, xfade_s=round(L, 3))
        info["loop_mode"] = f"equal-power wrap crossfade {round(L, 3)}s of ring-out into head, cut at {cut_s}s (last beat before fade-out; faded tail discarded)"
        info["cut_s"] = cut_s
        info["xfade_seconds"] = round(L, 3)
    else:
        y = x.copy()
        fade_n = int(0.012 * SR)
        ramp = 0.5 + 0.5 * np.cos(np.pi * np.arange(fade_n) / fade_n)
        y[-fade_n:] *= ramp[:, None]
        info["loop_mode"] = "kept as is (steady tail), 12 ms safety fade-out"
        info["xfade_seconds"] = 0.0

    info["loop_duration_s"] = round(len(y) / SR, 3)
    y, before, after, limited = normalize_music(y, SR, TARGET_LUFS, TARGET_PEAK_DB)
    info["loudness_before_normalize"] = {k: round(v, 2) for k, v in before.items()}
    info["limiter_used"] = bool(limited)
    info["loudness_after"] = {k: round(v, 2) for k, v in after.items()}
    info["loop_peak_db"] = round(float(20 * np.log10(np.max(np.abs(y)) + 1e-12)), 2)
    info["loop_rms_db"] = round(rms_db(y), 2)
    seam_after, typ_after = seam_jump(y)
    info["loop_seam_jump"] = round(seam_after, 5)
    info["loop_typical_sample_step_p999"] = round(typ_after, 5)

    write_wav(LOOP_WAV, y, SR)
    encode_ogg(LOOP_WAV, MUSIC_OGG, 2, OGG_QUALITY)
    info["loop_wav"] = LOOP_WAV
    info["music_ogg"] = MUSIC_OGG
    return info


def phase_from_freq(freq):
    return 2.0 * np.pi * np.cumsum(freq) / SR


def triangle(phase):
    out = np.zeros_like(phase)
    for k, sign in ((1, 1.0), (3, -1.0), (5, 1.0), (7, -1.0)):
        out += sign * np.sin(k * phase) / (k * k)
    return out * (8.0 / np.pi ** 2)


def attack_env(n, attack_s):
    env = np.ones(n, dtype=np.float64)
    na = max(1, min(n, int(round(attack_s * SR))))
    env[:na] = 0.5 - 0.5 * np.cos(np.pi * np.arange(na) / na)
    return env


def fade_tail(env, fade_s):
    nf = max(1, min(len(env), int(round(fade_s * SR))))
    env[-nf:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(nf) / nf)
    env[-1] = 0.0
    return env


def exp_env(n, attack_s, tau_s, fade_s):
    t = np.arange(n) / SR
    env = np.exp(-t / tau_s)
    env *= attack_env(n, attack_s)
    return fade_tail(env, fade_s)


def band_noise(rng, n, f_lo, f_hi, slope=4):
    x = rng.standard_normal(n)
    spec = np.fft.rfft(x)
    f = np.maximum(np.fft.rfftfreq(n, 1.0 / SR), 1e-6)
    h = 1.0 / np.sqrt((1.0 + (f_lo / f) ** slope) * (1.0 + (f / f_hi) ** slope))
    y = np.fft.irfft(spec * h, n)
    return y / (np.max(np.abs(y)) + 1e-12)


BELL_PARTIALS = ((1.0, 1.0, 1.0), (2.0, 0.28, 0.55), (3.0, 0.09, 0.35))


def bell_seg(freq, n, tau_s, attack_s=0.002, fade_s=0.02, partials=BELL_PARTIALS):
    t = np.arange(n) / SR
    x = np.zeros(n, dtype=np.float64)
    for ratio, amp, tau_scale in partials:
        x += amp * np.exp(-t / (tau_s * tau_scale)) * np.sin(2.0 * np.pi * freq * ratio * t)
    x *= attack_env(n, attack_s)
    return fade_tail(x, fade_s)


def make_jump():
    dur = 0.28
    n = int(round(dur * SR))
    t = np.arange(n) / SR
    f0, f1 = 200.0, 660.0
    freq = f0 * (f1 / f0) ** (t / dur)
    freq *= 1.0 + 0.012 * np.sin(2.0 * np.pi * 22.0 * t)
    ph = phase_from_freq(freq)
    tone = triangle(ph) + 0.35 * np.sin(ph)
    boing = tone * exp_env(n, 0.010, 0.17, 0.045)
    rng = np.random.default_rng(101)
    whoosh = band_noise(rng, n, 900.0, 5200.0, 2)
    w_env = (t / 0.085) * np.exp(1.0 - t / 0.085)
    w_env *= attack_env(n, 0.006)
    w_env = fade_tail(w_env, 0.05)
    return boing + 0.30 * whoosh * w_env


def make_star():
    dur = 0.30
    n = int(round(dur * SR))
    x = np.zeros(n, dtype=np.float64)
    for onset, freq, amp, tau in ((0.0, 1318.51, 1.0, 0.075), (0.055, 1975.53, 0.55, 0.06)):
        o = int(round(onset * SR))
        x[o:] += amp * bell_seg(freq, n - o, tau, attack_s=0.0015, fade_s=0.02)
    return x


def make_hit():
    dur = 0.40
    n = int(round(dur * SR))
    t = np.arange(n) / SR
    rng = np.random.default_rng(202)
    freq = 46.0 + 120.0 * np.exp(-t / 0.05)
    boom = np.sin(phase_from_freq(freq)) * exp_env(n, 0.002, 0.085, 0.06)
    boom = np.tanh(1.5 * boom) / np.tanh(1.5)
    boom_low = band_noise(rng, n, 40.0, 220.0, 2) * exp_env(n, 0.003, 0.06, 0.05)
    crunch = np.zeros(n, dtype=np.float64)
    for onset, amp in ((0.0, 1.0), (0.04, 0.65), (0.09, 0.4), (0.15, 0.22)):
        o = int(round(onset * SR))
        m = n - o
        tl = np.arange(m) / SR
        grain = band_noise(rng, m, 700.0, 4200.0, 3)
        genv = np.exp(-tl / 0.028) * attack_env(m, 0.002)
        genv = fade_tail(genv, 0.015)
        crunch[o:] += amp * grain * genv
    return boom + 0.30 * boom_low + 0.45 * crunch


def make_ui():
    dur = 0.08
    n = int(round(dur * SR))
    t = np.arange(n) / SR
    freq = 880.0 * (1.0 + 0.10 * (t / dur))
    ph = phase_from_freq(freq)
    x = np.sin(ph) + 0.22 * np.sin(2.0 * ph) * np.exp(-t / 0.02)
    x *= exp_env(n, 0.004, 0.024, 0.02)
    return x


def make_over():
    dur = 1.30
    n = int(round(dur * SR))
    x = np.zeros(n, dtype=np.float64)
    notes = (
        (0.00, 1318.51, 1.00, 0.13),
        (0.24, 1046.50, 0.95, 0.13),
        (0.48, 880.00, 0.90, 0.14),
        (0.74, 698.46, 0.95, 0.26),
    )
    for onset, freq, amp, tau in notes:
        o = int(round(onset * SR))
        fade = 0.03 if onset < 0.7 else 0.08
        x[o:] += amp * bell_seg(freq, n - o, tau, attack_s=0.004, fade_s=fade)
    return x


def make_go():
    dur = 0.50
    n = int(round(dur * SR))
    x = np.zeros(n, dtype=np.float64)
    for onset, freq, amp in ((0.00, 523.25, 0.85), (0.055, 659.25, 0.90), (0.11, 783.99, 0.95), (0.165, 1046.50, 1.0)):
        o = int(round(onset * SR))
        x[o:] += amp * bell_seg(freq, n - o, 0.16, attack_s=0.002, fade_s=0.05)
    o = int(round(0.205 * SR))
    x[o:] += 0.35 * bell_seg(1567.98, n - o, 0.14, attack_s=0.002, fade_s=0.05)
    return x


SFX = {
    "jump": make_jump,
    "star": make_star,
    "hit": make_hit,
    "ui": make_ui,
    "over": make_over,
    "go": make_go,
}


def normalize_peak_db(x, peak_db=SFX_PEAK_DB):
    peak = float(np.max(np.abs(x)))
    return x * (10.0 ** (peak_db / 20.0) / (peak + 1e-12))


def build_sfx():
    os.makedirs(WAV_DIR, exist_ok=True)
    os.makedirs(ASSETS_AUDIO, exist_ok=True)
    out = {}
    for name, fn in SFX.items():
        x = np.asarray(fn(), dtype=np.float64)
        x = normalize_peak_db(x, SFX_PEAK_DB)
        x[0] = 0.0
        x[-1] = 0.0
        wav_path = os.path.join(WAV_DIR, name + ".wav")
        ogg_path = os.path.join(ASSETS_AUDIO, name + ".ogg")
        write_wav(wav_path, x, SR)
        encode_ogg(wav_path, ogg_path, 1, OGG_QUALITY)
        out[name] = {
            "duration_s": round(len(x) / SR, 4),
            "wav": wav_path,
            "ogg": ogg_path,
            "peak_db": round(float(20 * np.log10(np.max(np.abs(x)) + 1e-12)), 2),
        }
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("target", nargs="?", default="all", choices=["all", "music", "sfx"])
    ap.add_argument("--raw", default=RAW_MUSIC)
    args = ap.parse_args()
    result = {}
    if args.target in ("all", "music"):
        result["music"] = process_music(args.raw)
    if args.target in ("all", "sfx"):
        result["sfx"] = build_sfx()
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
