#!/usr/bin/env python3
"""The TV home-screen banner and the app icon. Needs Pillow and rsvg-convert."""
import io
import os
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import art  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app/src/main/res")


def logo(size):
    svg = art.to_svg("logo").encode()
    png = subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size)], input=svg, stdout=subprocess.PIPE, check=True).stdout
    return Image.open(io.BytesIO(png)).convert("RGBA")


def backdrop(w, h):
    top, bottom = (38, 16, 92), (10, 7, 34)
    strip = Image.new("RGB", (1, h))
    for y in range(h):
        f = y / (h - 1)
        strip.putpixel((0, y), tuple(int(a + (b - a) * f) for a, b in zip(top, bottom)))
    im = strip.resize((w, h)).convert("RGBA")
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    d.ellipse((-w * 0.2, -h * 0.5, w * 0.5, h * 0.6), fill=(0, 190, 255, 90))
    d.ellipse((w * 0.55, h * 0.45, w * 1.2, h * 1.5), fill=(255, 60, 170, 90))
    return Image.alpha_composite(im, glow.filter(ImageFilter.GaussianBlur(h // 7)))


def banner():
    w, h = 640, 360
    im = backdrop(w, h)
    mark = logo(190)
    im.alpha_composite(mark, ((w - 190) // 2, 8))
    d = ImageDraw.Draw(im)
    title = ImageFont.truetype(os.path.join(RES, "font/anton.ttf"), 108)
    line = ImageFont.truetype(os.path.join(RES, "font/poppins_bold.ttf"), 26)
    d.text((w / 2, 250), "BRAINSTORM", font=title, anchor="mm", fill=(255, 255, 255), stroke_width=4, stroke_fill=(60, 30, 140))
    d.text((w / 2, 326), "Everyone has a chance to win.", font=line, anchor="mm", fill=(255, 221, 90))
    os.makedirs(os.path.join(RES, "drawable-xhdpi"), exist_ok=True)
    im.convert("RGB").save(os.path.join(RES, "drawable-xhdpi/banner.png"))


def icons():
    for folder, size in (("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)):
        big = size * 4
        im = backdrop(big, big)
        mark = logo(int(big * 0.8))
        im.alpha_composite(mark, ((big - mark.width) // 2, (big - mark.height) // 2))
        mask = Image.new("L", (big, big), 0)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, big - 1, big - 1), big // 5, fill=255)
        im.putalpha(mask)
        os.makedirs(os.path.join(RES, folder), exist_ok=True)
        im.resize((size, size), Image.LANCZOS).save(os.path.join(RES, folder, "ic_launcher.png"))
    # Android 8 and later build the icon from two layers.
    vector = art.to_vector("logo")
    inner = vector[vector.index("    <path"):vector.index("</vector>")]
    head = vector[:vector.index("    android:width")]
    fg = (head + '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
          '    <group android:translateX="21" android:translateY="21" android:scaleX="0.66" android:scaleY="0.66">\n'
          + inner + "    </group>\n</vector>\n")
    with open(os.path.join(RES, "drawable/ic_launcher_foreground.xml"), "w") as f:
        f.write(fg)
    with open(os.path.join(RES, "drawable/ic_launcher_background.xml"), "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                '<shape xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <gradient android:angle="270" android:startColor="#2E1470" android:endColor="#0C0826" />\n'
                '</shape>\n')
    os.makedirs(os.path.join(RES, "mipmap-anydpi-v26"), exist_ok=True)
    with open(os.path.join(RES, "mipmap-anydpi-v26/ic_launcher.xml"), "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@drawable/ic_launcher_background" />\n'
                '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
                '</adaptive-icon>\n')


if __name__ == "__main__":
    banner()
    icons()
    print("banner and icons written")
