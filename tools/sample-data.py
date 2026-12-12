#!/usr/bin/env python3
"""
Generates a sessions folder to try the application with: sessions.xml, pictures (one with a GPS position per
session, a few stored rotated or very large), videos, thumb.txt files, days with two sessions and sessions without
any picture. The content is always the same for the same options.

Usage: python3 tools/sample-data.py <folder> [--large]

Needs Pillow (pip install pillow) and ffmpeg. The folder is replaced if it exists.
"""
import math
import os
import random
import shutil
import subprocess
import sys
from datetime import date, timedelta

from PIL import ExifTags, Image, ImageDraw

if len(sys.argv) < 2 or sys.argv[1].startswith("-"):
    sys.exit(__doc__)
out = sys.argv[1]
large = "--large" in sys.argv[2:]

random.seed(7)
shutil.rmtree(out, ignore_errors=True)
os.makedirs(out)


def lerp(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))

def scene(w, h, seed):
    r = random.Random(seed)
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    skies = [((90, 170, 235), (200, 230, 250)), ((250, 160, 90), (255, 220, 170)), ((120, 140, 170), (200, 205, 215)), ((40, 110, 200), (150, 210, 245))]
    seas = [((10, 90, 130), (30, 160, 180)), ((20, 70, 110), (60, 140, 160)), ((0, 110, 140), (70, 190, 190))]
    top, bot = r.choice(skies); s1, s2 = r.choice(seas)
    hz = int(h * r.uniform(0.3, 0.5))
    for y in range(h):
        c = lerp(top, bot, y / hz) if y < hz else lerp(s1, s2, (y - hz) / (h - hz))
        d.line([(0, y), (w, y)], fill=c)
    sx, sy, sr = r.uniform(0.15, 0.85) * w, hz * r.uniform(0.3, 0.7), h * 0.05
    d.ellipse([sx - sr, sy - sr, sx + sr, sy + sr], fill=(255, 245, 210))
    # waves
    for i in range(r.randint(3, 6)):
        y0 = hz + (h - hz) * (i + 1) / 7 + r.uniform(-10, 10)
        amp = h * r.uniform(0.01, 0.04) * (1 + i * 0.5); ph = r.uniform(0, 6.28); k = r.uniform(1, 3)
        pts = [(x, y0 + amp * math.sin(ph + k * x / w * 6.28)) for x in range(0, w + 20, 20)]
        d.line(pts, fill=(235, 250, 255), width=max(2, int(h * 0.008 * (1 + i * 0.6))))
    # surfer
    bx, by = r.uniform(0.2, 0.8) * w, hz + (h - hz) * r.uniform(0.35, 0.7); s = h * 0.035
    d.polygon([(bx - 2.2 * s, by), (bx, by - 0.35 * s), (bx + 2.2 * s, by), (bx, by + 0.35 * s)], fill=(250, 235, 140))
    d.line([(bx, by), (bx - 0.2 * s, by - 1.6 * s)], fill=(20, 20, 30), width=max(2, int(s * 0.35)))
    d.ellipse([bx - 0.55 * s, by - 2.3 * s, bx + 0.15 * s, by - 1.6 * s], fill=(20, 20, 30))
    return img

def save(img, path, gps=None, orientation=None):
    exif = Image.Exif()
    if orientation: exif[0x0112] = orientation
    if gps:
        lat, lon = gps
        def dms(v):
            v = abs(v); d = int(v); m = int((v - d) * 60); s = round(((v - d) * 60 - m) * 60, 2)
            return (float(d), float(m), float(s))
        exif[ExifTags.IFD.GPSInfo] = {1: "N" if lat >= 0 else "S", 2: dms(lat), 3: "E" if lon >= 0 else "W", 4: dms(lon)}
    img.save(path, quality=82, exif=exif)

subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=30:duration=4", "-f", "lavfi", "-i", "sine=frequency=440:duration=4",
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", "-shortest", os.path.join(out, "_video.mp4")], check=True)

# Sessions per year.
years = {2022: 55, 2023: 80, 2024: 120, 2025: 140, 2026: 90} if large else {2024: 14, 2025: 30, 2026: 22}
dirs = ["_N", "NO", "NE", "_S", "SO", "SE", "_E", "_O"]
xml = ['<?xml version="1.0" encoding="UTF-8"?>', "<sessions>"]
total = 0
for year, count in years.items():
    xml.append(f"  <_{year}>")
    last = 365 if year < 2026 else 340
    days = sorted(random.sample(range(1, last), count))
    doubles = set(random.sample(days, 4 if large else 2))  # days with two sessions
    for dn in days:
        dt = date(year, 1, 1) + timedelta(days=dn - 1)
        n = 2 if dn in doubles else 1
        for i in range(1, n + 1):
            hm = round(random.uniform(0.3, 1.2), 1); hM = round(hm + random.uniform(0.1, 0.8), 1)
            start = f"{random.randint(7, 18):02d}:{random.choice([0, 15, 30, 45]):02d}"
            dur = f"{random.randint(0, 2)}:{random.choice([0, 15, 30, 45]):02d}"
            if dur == "0:00": dur = "1:00"
            xml.append(f'    <session date="{dt.month:02d}-{dt.day:02d}" start="{start}" time="{dur}" Md="{random.uniform(0.5, 4):.1f}" Mf="{random.uniform(0.5, 4):.1f}" '
                       f'coef="{random.randint(30, 115)}" Hm="{hm}" HM="{hM}" P="{random.randint(6, 15)}" Hdir="{random.choice(dirs)}" Vdir="{random.choice(dirs)}" '
                       f'Bft="{random.randint(0, 5)}" S="{random.randint(0, 3)}" Vp="{random.randint(2, 25)}"/>')
            folder = os.path.join(out, str(year), f"{dt.month:02d}", f"{dt.day:02d}" + (f"-{i}" if n > 1 else ""))
            if random.random() < 0.04: continue  # session without media
            os.makedirs(folder)
            pics = random.randint(2, 6)
            for p in range(pics):
                big = random.random() < 0.03
                w, h = (4000, 3000) if big else (1280, 960)
                img = scene(w, h, f"{year}-{dn}-{i}-{p}")
                orientation = None
                if random.random() < 0.08:
                    img = img.rotate(90, expand=True); orientation = 6  # stored rotated, shown upright thanks to EXIF
                save(img, os.path.join(folder, f"IMG_{p + 1:04d}.jpg"), gps=(43.6617 + random.uniform(-0.02, 0.02), -1.4447) if p == 0 else None, orientation=orientation)
                total += 1
            if random.random() < 0.25:
                shutil.copy(os.path.join(out, "_video.mp4"), os.path.join(folder, "VID_0001.mp4"))
            if random.random() < 0.3:
                open(os.path.join(folder, "thumb.txt"), "w").write(f"IMG_{pics:04d}.jpg\n")
    xml.append(f"  </_{year}>")
xml.append("</sessions>")
os.remove(os.path.join(out, "_video.mp4"))
open(os.path.join(out, "sessions.xml"), "w").write("\n".join(xml) + "\n")
print(f"{out}: {sum(years.values()) + len(years) * (4 if large else 2)} sessions, {total} pictures")
