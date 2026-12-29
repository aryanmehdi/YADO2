#!/usr/bin/env python3
"""Yado (یادو) asset & sound-effect pipeline.

Reads source assets from <source_dir> and builds optimized Android assets + resources into <app_main_dir>:
  - assets/catalog.json   : complete category, group, item, clip, color & shape metadata
  - assets/fonts/*.ttf    : Koodak Bold + Font Awesome Solid 900 (converted from woff2)
  - assets/c/*.webp       : 47 menu card PNGs converted to WebP (alpha preserved)
  - assets/i/*.webp       : 1:1 full images (max 900x900)
  - assets/t/*.webp       : 1:1 thumbnails (420x420)
  - assets/w/*.webp       : 16:9 wide images (1280x720)
  - assets/v/*.ogg        : sliced & faded Ogg Vorbis voice clips from category mp3 + txt
  - assets/sfx/*.ogg      : synthesized harmonious UI bubble clicks, chimes, wrong buzz & fanfare
  - res/mipmap-* & res/drawable-*/tv_banner.png : launcher icons and TV banners
"""
import json
import math
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unicodedata
import wave
from concurrent.futures import ThreadPoolExecutor

import imageio_ffmpeg
import numpy as np
from fontTools.ttLib import TTFont
from PIL import Image

FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()

SRC = sys.argv[1]
MAIN = sys.argv[2]
ASSETS = os.path.join(MAIN, "assets")
RES = os.path.join(MAIN, "res")


def norm(s: str) -> str:
    s = unicodedata.normalize("NFKC", s)
    for a, b in (
        ("\u200c", ""),
        ("\u200f", ""),
        ("\u200e", ""),
        (" ", ""),
        ("ي", "ی"),
        ("ك", "ک"),
        ("ـ", ""),
        ("آ", "ا"),
        ("ؤ", "و"),
        ("أ", "ا"),
        ("ة", "ه"),
    ):
        s = s.replace(a, b)
    return s


ALIASES = {
    "کوالا": "کوآلا",
    "لیمور": "لمور",
    "پلیزیوسوروس": "پلسیوسوروس",
    "موساسوروس": "موزاسوروس",
}


def parse_ts(ts: str) -> float:
    m, sec = ts.strip().split(":")
    return int(m) * 60 + float(sec)


def parse_txt(path: str):
    entries = []
    with open(path, "r", encoding="utf-8-sig") as fh:
        for line in fh:
            line = line.strip()
            if not line:
                continue
            parts = line.split(" - ", 2)
            if len(parts) != 3:
                continue
            entries.append((parse_ts(parts[0]), parse_ts(parts[1]), parts[2].strip()))
    return entries


def ensure_dirs():
    for sub in ("fonts", "c", "i", "t", "w", "v", "sfx"):
        os.makedirs(os.path.join(ASSETS, sub), exist_ok=True)
    for d in (
        "mipmap-mdpi",
        "mipmap-hdpi",
        "mipmap-xhdpi",
        "mipmap-xxhdpi",
        "mipmap-xxxhdpi",
        "mipmap-anydpi-v26",
        "drawable-mdpi",
        "drawable-hdpi",
        "drawable-xhdpi",
        "drawable-xxhdpi",
        "drawable-xxxhdpi",
        "values",
    ):
        os.makedirs(os.path.join(RES, d), exist_ok=True)


def build_fonts():
    f_dir = os.path.join(SRC, "منوی اصلی", "هویت بصری", "فونت ها")
    shutil.copy2(
        os.path.join(f_dir, "Koodak Bold.ttf"),
        os.path.join(ASSETS, "fonts", "koodak_bold.ttf"),
    )
    fa = TTFont(os.path.join(f_dir, "fa-solid-900.woff2"))
    fa.flavor = None
    fa.save(os.path.join(ASSETS, "fonts", "fa_solid_900.ttf"))


def build_icons_and_banners():
    icon_dir = os.path.join(SRC, "منوی اصلی", "هویت بصری", "آیکون برنامه")
    fg = Image.open(os.path.join(icon_dir, "432.png")).convert("RGBA")
    sq = Image.open(os.path.join(icon_dir, "432.jpg")).convert("RGB")
    wide = Image.open(os.path.join(icon_dir, "16-9.jpg")).convert("RGB")

    # Launcher icons
    densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    fg_densities = {
        "mipmap-mdpi": 108,
        "mipmap-hdpi": 162,
        "mipmap-xhdpi": 216,
        "mipmap-xxhdpi": 324,
        "mipmap-xxxhdpi": 432,
    }
    for folder, sz in densities.items():
        sq.resize((sz, sz), Image.LANCZOS).save(os.path.join(RES, folder, "ic_launcher.png"))
        sq.resize((sz, sz), Image.LANCZOS).save(os.path.join(RES, folder, "ic_launcher_round.png"))
    for folder, sz in fg_densities.items():
        # Scale foreground slightly (90%) so emblem stays safely inside adaptive 66% mask
        canvas = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
        inner = int(sz * 0.90)
        off = (sz - inner) // 2
        canvas.alpha_composite(fg.resize((inner, inner), Image.LANCZOS), (off, off))
        canvas.save(os.path.join(RES, folder, "ic_launcher_foreground.png"))

    # Adaptive icon XML
    with open(os.path.join(RES, "mipmap-anydpi-v26", "ic_launcher.xml"), "w", encoding="utf-8") as fh:
        fh.write(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@color/ic_launcher_background"/>\n'
            '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
            '</adaptive-icon>\n'
        )
    with open(os.path.join(RES, "mipmap-anydpi-v26", "ic_launcher_round.xml"), "w", encoding="utf-8") as fh:
        fh.write(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@color/ic_launcher_background"/>\n'
            '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
            '</adaptive-icon>\n'
        )

    # TV banners across densities per colors and info.txt
    banner_sizes = {
        "drawable-mdpi": (160, 90),
        "drawable-hdpi": (240, 135),
        "drawable-xhdpi": (320, 180),
        "drawable-xxhdpi": (480, 270),
        "drawable-xxxhdpi": (640, 360),
    }
    for folder, (bw, bh) in banner_sizes.items():
        wide.resize((bw, bh), Image.LANCZOS).save(os.path.join(RES, folder, "tv_banner.png"))


def convert_menu_cards():
    card_dir = os.path.join(SRC, "منوی اصلی", "تصاویر دکمه منوها")
    # Normalized filename stem -> asset id
    card_map = {
        norm("آبزیان و حیوانات دریایی"): "animals_sea",
        norm("بازی آبزیان و حیوانات دریایی"): "quiz_animals_sea",
        norm("بازی حشرات و بندپایان کوچک"): "quiz_animals_insects",
        norm("بازی حیوانات جنگل"): "quiz_animals_forest",
        norm("بازی حیوانات خانگی وزینتی"): "quiz_animals_pets",
        norm("بازی حیوانات مزرعه و اهلی"): "quiz_animals_farm",
        norm("بازی حیوانات وحشی"): "quiz_animals_wild",
        norm("بازی حیوانات"): "quiz_animals",
        norm("بازی دایناسورها"): "quiz_animals_dino",
        norm("بازی رنگ ها"): "quiz_colors",
        norm("بازی سبزی ها و صیفی ها"): "quiz_veg",
        norm("بازی شغل ها"): "quiz_jobs",
        norm("بازی شکل ها"): "quiz_shapes",
        norm("بازی شکل ها و رنگ ها"): "quiz_shapes_colors",
        norm("بازی صدای حیوانات"): "quiz_mode_animal_sound",
        norm("بازی میوه ها"): "quiz_fruits",
        norm("بازی پرندگان"): "quiz_animals_birds",
        norm("بازی گیاهان"): "quiz_plants",
        norm("حشرات و بندپایان کوچک"): "animals_insects",
        norm("حیوانات"): "main_animals",
        norm("حیوانات جنگل"): "animals_forest",
        norm("حیوانات خانگی و زینتی"): "animals_pets",
        norm("حیوانات مزرعه و اهلی"): "animals_farm",
        norm("حیوانات وحشی"): "animals_wild",
        norm("خداحافظ"): "main_goodbye",
        norm("دایناسورها"): "animals_dino",
        norm("دسته اول"): "level_1",
        norm("دسته دوم"): "level_2",
        norm("دسته سوم"): "level_3",
        norm("دسته چهارم"): "level_4",
        norm("رنگ ها"): "main_colors",
        norm("رنگ ها  (دسته 3)"): "colors_3",
        norm("رنگ ها (دسته 1)"): "colors_1",
        norm("رنگ ها (دسته 2)"): "colors_2",
        norm("سبزی جات و صیفی جات"): "main_veg",
        norm("سبزی جات و صیفی جات (دسته 3)"): "veg_3",
        norm("سبزیجات و صیفی جات (دسته 2)"): "veg_2",
        norm("سبزیجات و صیفی جان (دسته 1)"): "veg_1",
        norm("سوال بازی"): "main_quiz",
        norm("شغل ها (دسته 2)"): "jobs_2",
        norm("شغل ها (دسته 3)"): "jobs_3",
        norm("شغل ها (دسته1)"): "jobs_1",
        norm("شغل ها (دسته4)"): "jobs_4",
        norm("شغل ها"): "main_jobs",
        norm("شکل ها"): "main_shapes",
        norm("شکل ها (دسته 1)"): "shapes_1",
        norm("شکل ها (دسته 2)"): "shapes_2",
        norm("شکل ها و رنگ ها"): "main_shapes_colors",
        norm("صدا به تصویر"): "quiz_mode_sound",
        norm("متن به تصویر"): "quiz_mode_text",
        norm("میوه ها"): "main_fruits",
        norm("میوه ها (دسته 1)"): "fruits_1",
        norm("میوه ها (دسته 2)"): "fruits_2",
        norm("میوه ها (دسته 3)"): "fruits_3",
        norm("وسایل کدوم شغله"): "quiz_mode_job_tools",
        norm("پرندگان"): "animals_birds",
        norm("گیاهان"): "main_plants",
    }
    tasks = []
    found_ids = set()
    for fname in os.listdir(card_dir):
        if not fname.lower().endswith(".png"):
            continue
        stem = os.path.splitext(fname)[0]
        cid = card_map.get(norm(stem))
        if not cid:
            raise RuntimeError(f"Unmapped menu card PNG: {fname}")
        found_ids.add(cid)
        tasks.append((os.path.join(card_dir, fname), os.path.join(ASSETS, "c", f"{cid}.webp")))

    def _conv(args):
        src_p, dst_p = args
        im = Image.open(src_p).convert("RGBA")
        if im.width > 520:
            nh = int(im.height * 520 / im.width)
            im = im.resize((520, nh), Image.LANCZOS)
        im.save(dst_p, "WEBP", quality=88, method=4)

    with ThreadPoolExecutor(max_workers=8) as ex:
        list(ex.map(_conv, tasks))
    print(f"Menu cards converted: {len(tasks)}")
    return found_ids


def slice_audio_jobs():
    jobs = []  # (mp3_path, start, end, out_path)

    def add_slice(mp3_path, start, end, clip_id):
        out_p = os.path.join(ASSETS, "v", f"{clip_id}.ogg")
        jobs.append((mp3_path, start, end, out_p))
        return f"v/{clip_id}.ogg"

    # Main menu phrases
    mm_dir = os.path.join(SRC, "منوی اصلی")
    mm_mp3 = os.path.join(mm_dir, "منوی اصلی.mp3")
    mm_entries = parse_txt(os.path.join(mm_dir, "منوی اصلی.txt"))
    phrases = {
        "welcome": add_slice(mm_mp3, mm_entries[0][0], mm_entries[0][1], "phrase_welcome"),
        "goodbye": add_slice(mm_mp3, mm_entries[1][0], mm_entries[1][1], "phrase_goodbye"),
        "quiz_menu": add_slice(mm_mp3, mm_entries[2][0], mm_entries[2][1], "phrase_quiz_menu"),
        "see_and_hear": add_slice(mm_mp3, mm_entries[3][0], mm_entries[3][1], "phrase_see_and_hear"),
    }

    # Quiz menu clips
    qm_dir = os.path.join(mm_dir, "منوی سوال بازی")
    qm_mp3 = os.path.join(qm_dir, "منوی سوال بازی.mp3")
    qm_entries = parse_txt(os.path.join(qm_dir, "منوی سوال بازی.txt"))
    qm_ids = [
        "qm_animals",
        "qm_jobs",
        "qm_shapes",
        "qm_colors",
        "qm_plants",
        "qm_fruits",
        "qm_veg",
        "qm_animals_pets",
        "qm_animals_farm",
        "qm_animals_wild",
        "qm_animals_sea",
        "qm_animals_birds",
        "qm_animals_insects",
        "qm_animals_dino",
        "qm_animals_forest",
        "qm_level_1",
        "qm_level_2",
        "qm_level_3",
        "qm_level_4",
    ]
    quiz_menu_clips = {}
    for cid, (s, e, _) in zip(qm_ids, qm_entries):
        quiz_menu_clips[cid] = add_slice(qm_mp3, s, e, cid)

    # Quiz questions & feedback
    q_dir = os.path.join(SRC, "سوال بازی")
    qg_dir = os.path.join(q_dir, "سوال", "سوال حیوانات و گیاهان")
    qg_mp3 = os.path.join(qg_dir, "حیوانات و گیاهان.mp3")
    qg_clips = [
        add_slice(qg_mp3, s, e, f"qg_{idx}")
        for idx, (s, e, _) in enumerate(parse_txt(os.path.join(qg_dir, "حیوانات و گیاهان.txt")))
    ]

    qj_dir = os.path.join(q_dir, "سوال", "سوال شغل ها")
    qj_mp3 = os.path.join(qj_dir, "سوال شغل ها.mp3")
    qj_clips = [
        add_slice(qj_mp3, s, e, f"qj_{idx}")
        for idx, (s, e, _) in enumerate(parse_txt(os.path.join(qj_dir, "سوال شغل ها.txt")))
    ]

    qc_dir = os.path.join(q_dir, "پاسخ صحیح")
    qc_mp3 = os.path.join(qc_dir, "پاسخ صحیح.mp3")
    qc_clips = [
        add_slice(qc_mp3, s, e, f"qc_{idx}")
        for idx, (s, e, _) in enumerate(parse_txt(os.path.join(qc_dir, "پاسخ صحیح.txt")))
    ]

    qw_dir = os.path.join(q_dir, "پاسخ غلط")
    qw_mp3 = os.path.join(qw_dir, "پاسخ غلط.mp3")
    qw_clips = [
        add_slice(qw_mp3, s, e, f"qw_{idx}")
        for idx, (s, e, _) in enumerate(parse_txt(os.path.join(qw_dir, "پاسخ غلط.txt")))
    ]

    return jobs, add_slice, phrases, quiz_menu_clips, qg_clips, qj_clips, qc_clips, qw_clips


def run_audio_slices(jobs):
    def _slice(job):
        mp3_p, start, end, out_p = job
        s = max(0.0, start - 0.025)
        dur = max(0.15, (end - s) + 0.03)
        fade_out_st = max(0.02, dur - 0.015)
        af = f"afade=t=in:st=0:d=0.010,afade=t=out:st={fade_out_st:.3f}:d=0.015,loudnorm=I=-16:TP=-1.5:LRA=11"
        cmd = [
            FFMPEG,
            "-y",
            "-hide_banner",
            "-loglevel",
            "error",
            "-ss",
            f"{s:.3f}",
            "-t",
            f"{dur:.3f}",
            "-i",
            mp3_p,
            "-vn",
            "-ac",
            "1",
            "-ar",
            "44100",
            "-af",
            af,
            "-c:a",
            "libvorbis",
            "-q:a",
            "4",
            out_p,
        ]
        subprocess.run(cmd, check=True)

    with ThreadPoolExecutor(max_workers=8) as ex:
        list(ex.map(_slice, jobs))
    print(f"Voice clips encoded: {len(jobs)}")


def write_wav_and_ogg(samples: np.ndarray, sr: int, out_ogg: str):
    peak = np.max(np.abs(samples))
    if peak > 0:
        samples = samples / peak * 0.85
    pcm = np.int16(np.clip(samples, -1.0, 1.0) * 32767)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = tf.name
    try:
        with wave.open(wav_path, "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(sr)
            wf.writeframes(pcm.tobytes())
        subprocess.run(
            [
                FFMPEG,
                "-y",
                "-hide_banner",
                "-loglevel",
                "error",
                "-i",
                wav_path,
                "-c:a",
                "libvorbis",
                "-q:a",
                "5",
                out_ogg,
            ],
            check=True,
        )
    finally:
        if os.path.exists(wav_path):
            os.remove(wav_path)


def generate_sfx():
    sr = 44100

    # 1. Five harmonious pastel bubble / marimba clicks (C5 pentatonic: C5, D5, E5, G5, A5)
    pentatonic = [523.25, 587.33, 659.25, 783.99, 880.00]
    for idx, f0 in enumerate(pentatonic, start=1):
        dur = 0.14
        t = np.linspace(0, dur, int(sr * dur), endpoint=False)
        # Gentle upward-then-soft pitch sweep for cute pastel bubble pop
        freq = f0 * (1.0 + 0.18 * np.exp(-t * 38.0))
        phase = 2 * np.pi * np.cumsum(freq) / sr
        env = np.sin(np.pi * np.minimum(t / 0.012, 1.0)) * np.exp(-t * 28.0)
        sig = (0.78 * np.sin(phase) + 0.22 * np.sin(2.0 * phase)) * env
        write_wav_and_ogg(sig, sr, os.path.join(ASSETS, "sfx", f"click_{idx}.ogg"))

    # 2. Gentle wrong buzz ("did-diiid" playful two-note low marimba drop)
    dur = 0.42
    t = np.linspace(0, dur, int(sr * dur), endpoint=False)
    sig = np.zeros_like(t)
    for start, d, f_start, f_end in ((0.0, 0.12, 240.0, 210.0), (0.14, 0.26, 196.0, 155.0)):
        mask = (t >= start) & (t < start + d)
        lt = t[mask] - start
        freq = f_start + (f_end - f_start) * (lt / d)
        ph = 2 * np.pi * np.cumsum(freq) / sr
        env = np.minimum(lt / 0.008, 1.0) * np.exp(-lt * 11.0)
        sig[mask] += (0.75 * np.sin(ph) + 0.25 * np.sin(2.0 * ph)) * env
    write_wav_and_ogg(sig, sr, os.path.join(ASSETS, "sfx", "wrong_buzz.ogg"))

    # 3. Correct answer ascending chime (E5 -> G5 -> C6)
    dur = 0.48
    t = np.linspace(0, dur, int(sr * dur), endpoint=False)
    sig = np.zeros_like(t)
    for start, f in ((0.0, 659.25), (0.08, 783.99), (0.16, 1046.50)):
        mask = t >= start
        lt = t[mask] - start
        env = np.minimum(lt / 0.008, 1.0) * np.exp(-lt * 11.0)
        sig[mask] += (0.8 * np.sin(2 * np.pi * f * lt) + 0.2 * np.sin(4 * np.pi * f * lt)) * env
    write_wav_and_ogg(sig, sr, os.path.join(ASSETS, "sfx", "correct_chime.ogg"))

    # 4. Soft pastel transition whoosh
    dur = 0.20
    t = np.linspace(0, dur, int(sr * dur), endpoint=False)
    rng = np.random.default_rng(42)
    noise = rng.normal(0, 1, len(t))
    # Simple moving-average lowpass for soft breeze + sine shimmer
    kernel = np.ones(18) / 18.0
    breeze = np.convolve(noise, kernel, mode="same")
    env = np.sin(np.pi * t / dur) ** 1.4
    shimmer = 0.35 * np.sin(2 * np.pi * (440 + 220 * (t / dur)) * t) * np.exp(-t * 14.0)
    sig = (0.35 * breeze + shimmer) * env
    write_wav_and_ogg(sig, sr, os.path.join(ASSETS, "sfx", "transition_whoosh.ogg"))

    # 5. End-of-quiz cheerful ~2.0s celebration fanfare
    dur = 2.0
    t = np.linspace(0, dur, int(sr * dur), endpoint=False)
    sig = np.zeros_like(t)
    notes = [
        (0.00, 523.25, 0.25),   # C5
        (0.13, 659.25, 0.25),   # E5
        (0.26, 783.99, 0.25),   # G5
        (0.40, 1046.50, 0.55),  # C6
        (0.62, 783.99, 0.25),   # G5
        (0.76, 1046.50, 1.10),  # C6 hold
        (0.76, 659.25, 1.00),   # E5 harmony
        (0.76, 523.25, 1.00),   # C5 harmony
        (1.05, 1318.51, 0.70),  # E6 sparkle
        (1.22, 1567.98, 0.65),  # G6 sparkle
    ]
    for start, f, nd in notes:
        mask = (t >= start) & (t < min(dur, start + nd))
        lt = t[mask] - start
        env = np.minimum(lt / 0.012, 1.0) * np.exp(-lt * (4.5 / max(nd, 0.25)))
        tone = (
            0.72 * np.sin(2 * np.pi * f * lt)
            + 0.20 * np.sin(4 * np.pi * f * lt)
            + 0.08 * np.sin(6 * np.pi * f * lt)
        )
        sig[mask] += tone * env
    write_wav_and_ogg(sig, sr, os.path.join(ASSETS, "sfx", "quiz_fanfare.ogg"))
    print("SFX generated: 9 clips")


# Color definitions for the 36 colors (matching exact txt order across 3 levels)
COLOR_DEFS = {
    # Level 1
    "قرمز": ("#E53935", None, "red"),
    "آبی": ("#1E88E5", None, "blue"),
    "زرد": ("#FDD835", None, "yellow"),
    "سبز": ("#43A047", None, "green"),
    "نارنجی": ("#FB8C00", None, "orange"),
    "بنفش": ("#8E24AA", None, "purple"),
    "صورتی": ("#F48FB1", None, "pink"),
    "قهوه‌ای": ("#795548", None, "brown"),
    "سفید": ("#FFFFFF", None, "white"),
    "مشکی": ("#212121", None, "black"),
    "طوسی": ("#9E9E9E", None, "gray"),
    "طلایی": ("#FFD54F", "#C69214", "gold"),
    # Level 2
    "نقره‌ای": ("#E0E5EC", "#9EA7B3", "silver"),
    "سرمه‌ای": ("#1A237E", None, "blue_dark"),
    "آبی آسمانی": ("#4FC3F7", None, "blue_light"),
    "فیروزه‌ای": ("#00BCD4", None, "cyan"),
    "سبز روشن": ("#81C784", None, "green_light"),
    "سبز تیره": ("#1B5E20", None, "green_dark"),
    "زرشکی": ("#880E4F", None, "red_dark"),
    "سرخابی": ("#D81B60", None, "magenta"),
    "یاسی": ("#B39DDB", None, "lavender"),
    "کرم": ("#FFF3D6", None, "cream"),
    "لیمویی": ("#E6EE33", None, "lime"),
    "هلویی": ("#FFAB91", None, "peach"),
    # Level 3
    "برنزی": ("#CD853F", "#7E4B1E", "bronze"),
    "نیلی": ("#3949AB", None, "indigo"),
    "زیتونی": ("#827717", None, "olive"),
    "یشمی": ("#2E7D6B", None, "jade"),
    "خردلی": ("#D4A017", None, "mustard"),
    "مرجانی": ("#FF6F61", None, "coral"),
    "گلبهی": ("#F8BBD0", None, "blush"),
    "عنابی": ("#6D1B2B", None, "red_dark"),
    "ارغوانی": ("#6A1B9A", None, "purple_deep"),
    "بادمجانی": ("#4A235A", None, "eggplant"),
    "آجری": ("#C6412A", None, "red_brick"),
    "نوک‌مدادی": ("#455A64", None, "charcoal"),
}

SHAPE_DEFS = {
    # Level 1
    "گردی": "circle",
    "سه‌گوش": "triangle",
    "چهارگوش": "square",
    "تخم‌مرغی": "egg",
    "ستاره": "star",
    "قلب": "heart",
    "ماه": "moon",
    "قطره": "drop",
    "ابر": "cloud",
    "حلقه": "ring",
    "الماس": "diamond_cut",
    "فلش": "arrow",
    # Level 2
    "دایره": "circle",
    "مربع": "square",
    "مستطیل": "rectangle",
    "مثلث": "triangle",
    "بیضی": "oval",
    "لوزی": "rhombus",
    "نیم‌دایره": "semicircle",
    "ذوزنقه": "trapezoid",
    "متوازی‌الاضلاع": "parallelogram",
    "پنج‌ضلعی": "pentagon",
    "شش‌ضلعی": "hexagon",
    "هشت‌ضلعی": "octagon",
}


def build_content_and_images(add_slice):
    img_tasks = []  # (kind, src, dst)
    groups = []

    def process_group(group_id, title, domain, level, folder_rel, card_asset, quiz_card_asset, quiz_voice_clip, has_subdirs, has_wide):
        g_dir = os.path.join(SRC, folder_rel)
        txts = [f for f in os.listdir(g_dir) if f.endswith(".txt")]
        mp3s = [f for f in os.listdir(g_dir) if f.endswith(".mp3")]
        entries = parse_txt(os.path.join(g_dir, txts[0]))
        mp3_path = os.path.join(g_dir, mp3s[0])

        # First entry is header voice
        header_voice = add_slice(mp3_path, entries[0][0], entries[0][1], f"{group_id}_hdr")
        items = []

        if has_subdirs:
            sub_map = {norm(d): d for d in os.listdir(g_dir) if os.path.isdir(os.path.join(g_dir, d))}
        else:
            file_map = {norm(f): f for f in os.listdir(g_dir) if f.lower().endswith((".jpg", ".jpeg", ".png"))}

        for idx, (s, e, name) in enumerate(entries[1:]):
            item_id = f"{group_id}_{idx:02d}"
            voice_clip = add_slice(mp3_path, s, e, item_id)
            lookup_name = ALIASES.get(name, name)
            k = norm(lookup_name)

            thumb_rel = None
            image_rel = None
            wide_rel = None

            if domain in ("animals", "jobs", "fruits", "veg"):
                if has_subdirs:
                    dname = sub_map[k]
                    dpath = os.path.join(g_dir, dname)
                    files = os.listdir(dpath)
                    sq_src = next(os.path.join(dpath, f) for f in files if "1-1" in f)
                    wd_src = next((os.path.join(dpath, f) for f in files if "16-9" in f), None)
                else:
                    if has_wide:
                        sq_file = next(
                            v for fk, v in file_map.items() if fk.startswith(k) and "1-1" in fk
                        )
                        wd_file = next(
                            v for fk, v in file_map.items() if fk.startswith(k) and "16-9" in fk
                        )
                        sq_src = os.path.join(g_dir, sq_file)
                        wd_src = os.path.join(g_dir, wd_file)
                    else:
                        sq_file = next(
                            v for fk, v in file_map.items() if os.path.splitext(fk)[0] == k
                        )
                        sq_src = os.path.join(g_dir, sq_file)
                        wd_src = None

                thumb_rel = f"t/{item_id}.webp"
                image_rel = f"i/{item_id}.webp"
                img_tasks.append(("thumb", sq_src, os.path.join(ASSETS, thumb_rel)))
                img_tasks.append(("square", sq_src, os.path.join(ASSETS, image_rel)))
                if wd_src:
                    wide_rel = f"w/{item_id}.webp"
                    img_tasks.append(("wide", wd_src, os.path.join(ASSETS, wide_rel)))

                items.append({
                    "id": item_id,
                    "name": name,
                    "voiceClip": voice_clip,
                    "thumbAsset": thumb_rel,
                    "imageAsset": image_rel,
                    "wideAsset": wide_rel,
                })
            elif domain == "colors":
                c1, c2, fam = COLOR_DEFS[name]
                items.append({
                    "id": item_id,
                    "name": name,
                    "voiceClip": voice_clip,
                    "colorHex": c1,
                    "colorHex2": c2,
                    "colorFamily": fam,
                })
            elif domain == "shapes":
                sk = SHAPE_DEFS[name]
                items.append({
                    "id": item_id,
                    "name": name,
                    "voiceClip": voice_clip,
                    "shapeKind": sk,
                })

        groups.append({
            "id": group_id,
            "title": title,
            "domain": domain,
            "level": level,
            "cardAsset": f"c/{card_asset}.webp",
            "quizCardAsset": f"c/{quiz_card_asset}.webp",
            "voiceClip": header_voice,
            "quizVoiceClip": quiz_voice_clip,
            "items": items,
        })

    # Animals (8 subcategories, level=0 means non-leveled)
    animal_specs = [
        ("animals_pets", "حیوانات خانگی و زینتی", os.path.join("حیوانات", "حیوانات خانگی و زینتی"), "animals_pets", "quiz_animals_pets", "qm_animals_pets"),
        ("animals_farm", "حیوانات مزرعه و اهلی", os.path.join("حیوانات", "حیوانات مزرعه و اهلی"), "animals_farm", "quiz_animals_farm", "qm_animals_farm"),
        ("animals_wild", "حیوانات وحشی", os.path.join("حیوانات", "حیوانات وحشی"), "animals_wild", "quiz_animals_wild", "qm_animals_wild"),
        ("animals_forest", "حیوانات جنگل", os.path.join("حیوانات", "حیوانات جنگل"), "animals_forest", "quiz_animals_forest", "qm_animals_forest"),
        ("animals_sea", "آبزیان و حیوانات دریایی", os.path.join("حیوانات", "آبزیان و حیوانات دریایی"), "animals_sea", "quiz_animals_sea", "qm_animals_sea"),
        ("animals_birds", "پرندگان", os.path.join("حیوانات", "پرندگان"), "animals_birds", "quiz_animals_birds", "qm_animals_birds"),
        ("animals_insects", "حشرات و بندپایان کوچک", os.path.join("حیوانات", "حشرات و بندپایان کوچک"), "animals_insects", "quiz_animals_insects", "qm_animals_insects"),
        ("animals_dino", "دایناسورها", os.path.join("حیوانات", "دایناسورها"), "animals_dino", "quiz_animals_dino", "qm_animals_dino"),
    ]
    for gid, title, rel, ca, qca, qvc in animal_specs:
        process_group(gid, title, "animals", 0, rel, ca, qca, qvc, has_subdirs=True, has_wide=True)

    # Jobs (4 levels)
    job_specs = [
        ("jobs_1", "دسته اول", 1, os.path.join("شغل ها", "دسته اول شغل ها"), "jobs_1", "level_1", "qm_level_1"),
        ("jobs_2", "دسته دوم", 2, os.path.join("شغل ها", "دسته دوم شغل ها"), "jobs_2", "level_2", "qm_level_2"),
        ("jobs_3", "دسته سوم", 3, os.path.join("شغل ها", "دسته سوم شغل ها"), "jobs_3", "level_3", "qm_level_3"),
        ("jobs_4", "دسته چهارم", 4, os.path.join("شغل ها", "دسته چهارم شغل ها"), "jobs_4", "level_4", "qm_level_4"),
    ]
    for gid, title, lvl, rel, ca, qca, qvc in job_specs:
        process_group(gid, title, "jobs", lvl, rel, ca, qca, qvc, has_subdirs=False, has_wide=True)

    # Fruits (3 levels)
    for lvl, name_f, qvc in (
        (1, "میوه ها دسته 1", "qm_level_1"),
        (2, "میوه ها دسته 2", "qm_level_2"),
        (3, "میوه ها دسته 3", "qm_level_3"),
    ):
        process_group(
            f"fruits_{lvl}",
            f"دسته {['اول','دوم','سوم'][lvl-1]}",
            "fruits",
            lvl,
            os.path.join("گیاهان", name_f),
            f"fruits_{lvl}",
            f"level_{lvl}",
            qvc,
            has_subdirs=False,
            has_wide=False,
        )

    # Vegetables (3 levels)
    for lvl, name_f, qvc in (
        (1, "سبزیجات و صیفی جات دسته 1", "qm_level_1"),
        (2, "سبزیجات و صیفی جات دسته 2", "qm_level_2"),
        (3, "سبزیجات و صیفی جات دسته 3", "qm_level_3"),
    ):
        process_group(
            f"veg_{lvl}",
            f"دسته {['اول','دوم','سوم'][lvl-1]}",
            "veg",
            lvl,
            os.path.join("گیاهان", name_f),
            f"veg_{lvl}",
            f"level_{lvl}",
            qvc,
            has_subdirs=False,
            has_wide=False,
        )

    # Colors (3 levels)
    for lvl, qvc in ((1, "qm_level_1"), (2, "qm_level_2"), (3, "qm_level_3")):
        process_group(
            f"colors_{lvl}",
            f"دسته {['اول','دوم','سوم'][lvl-1]}",
            "colors",
            lvl,
            os.path.join("شکل ها و رنگ ها", "رنگ ها", f"رنگ ها سطح {lvl}"),
            f"colors_{lvl}",
            f"level_{lvl}",
            qvc,
            has_subdirs=False,
            has_wide=False,
        )

    # Shapes (2 levels)
    for lvl, qvc in ((1, "qm_level_1"), (2, "qm_level_2")):
        process_group(
            f"shapes_{lvl}",
            f"دسته {['اول','دوم'][lvl-1]}",
            "shapes",
            lvl,
            os.path.join("شکل ها و رنگ ها", "شکل ها", f"شکل ها سطح {lvl}"),
            f"shapes_{lvl}",
            f"level_{lvl}",
            qvc,
            has_subdirs=False,
            has_wide=False,
        )

    return groups, img_tasks


def run_image_tasks(img_tasks):
    def _proc(task):
        kind, src_p, dst_p = task
        im = Image.open(src_p).convert("RGB")
        if kind == "thumb":
            im = im.resize((380, 380), Image.LANCZOS)
            im.save(dst_p, "WEBP", quality=80, method=4)
        elif kind == "square":
            if im.width > 900 or im.height > 900:
                im.thumbnail((900, 900), Image.LANCZOS)
            im.save(dst_p, "WEBP", quality=84, method=4)
        elif kind == "wide":
            if im.width > 1280 or im.height > 720:
                im.thumbnail((1280, 720), Image.LANCZOS)
            im.save(dst_p, "WEBP", quality=84, method=4)

    with ThreadPoolExecutor(max_workers=8) as ex:
        list(ex.map(_proc, img_tasks))
    print(f"Images processed: {len(img_tasks)}")


def main():
    ensure_dirs()
    build_fonts()
    build_icons_and_banners()
    convert_menu_cards()
    jobs, add_slice, phrases, quiz_menu_clips, qg_clips, qj_clips, qc_clips, qw_clips = slice_audio_jobs()
    groups, img_tasks = build_content_and_images(add_slice)

    # Resolve quizVoiceClip path inside each group
    for g in groups:
        g["quizVoiceClip"] = quiz_menu_clips[g["quizVoiceClip"]]

    run_audio_slices(jobs)
    run_image_tasks(img_tasks)
    generate_sfx()

    # Build catalog.json
    catalog = {
        "phrases": phrases,
        "quizMenuClips": quiz_menu_clips,
        "quizQuestions": {
            "general": qg_clips,
            "jobs": qj_clips,
        },
        "quizFeedback": {
            "correct": qc_clips,
            "wrong": qw_clips,
        },
        "sfx": {
            "clicks": [f"sfx/click_{i}.ogg" for i in range(1, 6)],
            "wrong": "sfx/wrong_buzz.ogg",
            "correct": "sfx/correct_chime.ogg",
            "transition": "sfx/transition_whoosh.ogg",
            "fanfare": "sfx/quiz_fanfare.ogg",
        },
        "groups": groups,
    }
    with open(os.path.join(ASSETS, "catalog.json"), "w", encoding="utf-8") as fh:
        json.dump(catalog, fh, ensure_ascii=False, indent=2)

    total_items = sum(len(g["items"]) for g in groups)
    total_bytes = sum(
        os.path.getsize(os.path.join(dp, f))
        for dp, _, fn in os.walk(ASSETS)
        for f in fn
    )
    print(f"Catalog ready: {len(groups)} groups, {total_items} items, assets={total_bytes/1048576:.2f} MB")


if __name__ == "__main__":
    main()
