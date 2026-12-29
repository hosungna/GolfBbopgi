#!/usr/bin/env python3
"""Generate Play Store + Android launcher icons for 골프 뽑기 (Golf Bbopgi).

Design: red / green / black draw sticks fanning out over a rich dark-emerald
gradient with brushed-gold rings (Masters Emerald #0B4D31 & Brushed Gold #D8B86A).

Outputs:
  downloads/golfbbopgi-icon-512.png            (512x512)
  downloads/golfbbopgi-feature-1024x500.png    (1024x500)
  golfbbopgi-repo/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/
      ic_launcher.png, ic_launcher_round.png, ic_launcher_foreground.png
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WS = os.path.dirname(REPO)
DOWNLOADS = os.path.join(WS, "downloads")
RES = os.path.join(REPO, "app", "src", "main", "res")
FONT = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

# Masters Emerald & Brushed Gold palette
EMERALD_CENTER = (0x1C, 0x77, 0x4C)
EMERALD_MID = (0x0B, 0x4D, 0x31)
EMERALD_EDGE = (0x04, 0x26, 0x17)
GOLD = (0xD8, 0xB8, 0x6A)
GOLD_HI = (0xF3, 0xE0, 0xAB)
GOLD_DEEP = (0x8C, 0x6D, 0x2F)
RED = (0xD8, 0x3A, 0x30)
RED_HI = (0xFF, 0xA0, 0x96)
RED_DARK = (0x8E, 0x1B, 0x1B)
GREEN = (0x2F, 0x9E, 0x4F)
GREEN_HI = (0xA8, 0xEC, 0xB6)
GREEN_DARK = (0x14, 0x5A, 0x2C)
JOKER = (0x17, 0x18, 0x1A)
JOKER_HI = (0x6A, 0x70, 0x78)
JOKER_DARK = (0x00, 0x00, 0x00)


def blend(c1, c2, t):
    return tuple(int(round(c1[i] + (c2[i] - c1[i]) * t)) for i in range(3))


def radial_emerald(w, h, cx_frac=0.5, cy_frac=0.42, rx=0.60, ry=0.60):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    cx, cy = cx_frac * w, cy_frac * h
    r = np.sqrt(((x - cx) / (w * rx)) ** 2 + ((y - cy) / (h * ry)) ** 2)
    t = np.clip(r, 0, 1)[..., None]
    c0 = np.array(EMERALD_CENTER, np.float32)
    c1 = np.array(EMERALD_MID, np.float32)
    c2 = np.array(EMERALD_EDGE, np.float32)
    lo = np.clip(t / 0.55, 0, 1)
    hi = np.clip((t - 0.55) / 0.45, 0, 1)
    col = c0 + (c1 - c0) * lo
    col = col + (c2 - col) * hi
    return np.clip(col, 0, 255).astype(np.uint8)


def draw_star(d, cx, cy, r_out, r_in, fill, points=5):
    coords = []
    for i in range(points * 2):
        ang = math.radians(-90 + i * 180.0 / points)
        r = r_out if i % 2 == 0 else r_in
        coords.append((cx + r * math.cos(ang), cy + r * math.sin(ang)))
    d.polygon(coords, fill=fill)


def make_stick_layer(angle_deg, length, width, head_r, color, hi, dark, is_joker, k, canvas_px, pivot):
    """Draws one stick upright with its pivot at `pivot`, then rotates it by angle_deg around the pivot."""
    px, py = pivot
    layer = Image.new("RGBA", (canvas_px, canvas_px), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    cx = px
    hy = py - length + head_r          # head centre
    tail = py + 6 * k                  # stick end slightly below the pivot
    hi_shaft = blend(color, hi, 0.55) + (255,)
    hi_head = blend(color, hi, 0.55) + (255,)

    # dark backing / outline
    d.rounded_rectangle([cx - width / 2 - 1.3 * k, hy, cx + width / 2 + 1.3 * k, tail + 1.3 * k], radius=width / 2 + 1.3 * k, fill=dark + (255,))
    d.ellipse([cx - head_r - 1.3 * k, hy - head_r - 1.3 * k, cx + head_r + 1.3 * k, hy + head_r + 1.3 * k], fill=dark + (255,))
    # shaft + head
    d.rounded_rectangle([cx - width / 2, hy, cx + width / 2, tail], radius=width / 2, fill=color + (255,))
    d.ellipse([cx - head_r, hy - head_r, cx + head_r, hy + head_r], fill=color + (255,))
    # glossy shaft highlight (left side)
    hx = cx - width * 0.30
    d.rounded_rectangle([hx, hy + head_r * 0.55, hx + width * 0.22, tail - width * 1.0], radius=width * 0.11, fill=hi_shaft)
    # head highlight
    d.ellipse([cx - head_r * 0.58, hy - head_r * 0.66, cx + head_r * 0.02, hy - head_r * 0.06], fill=hi_head)
    # gold ferrule band near the base
    band_y = py - 20 * k
    band_h = 5.2 * k
    bw = width / 2 + 1.8 * k
    d.rounded_rectangle([cx - bw, band_y, cx + bw, band_y + band_h], radius=band_h / 2, fill=GOLD + (255,))
    d.rounded_rectangle([cx - bw + 0.9 * k, band_y + 0.9 * k, cx + bw - 0.9 * k, band_y + band_h * 0.46], radius=band_h * 0.23, fill=GOLD_HI + (255,))
    if is_joker:
        r1 = head_r * 0.84
        d.ellipse([cx - r1, hy - r1, cx + r1, hy + r1], outline=GOLD + (255,), width=int(max(2, round(2.4 * k))))
        draw_star(d, cx, hy, head_r * 0.56, head_r * 0.24, GOLD_HI + (255,))
    return layer.rotate(angle_deg, resample=Image.BICUBIC, center=(cx, py))


def add_ring(img, radius, thickness, inner_radius, inner_thickness):
    """Alpha-composites a brushed-gold double ring onto an RGBA image using numpy for smooth edges."""
    m = img.width
    k = m / 512.0
    arr = np.array(img).astype(np.float32)
    y, x = np.mgrid[0:m, 0:m].astype(np.float32)
    cx = cy = (m - 1) / 2.0
    dist = np.sqrt((x - cx) ** 2 + (y - cy) ** 2)

    def band(r, t):
        return np.clip((t / 2.0) + 0.8 - np.abs(dist - r), 0, 1.6) / 1.6

    a = np.clip(band(radius, thickness) + band(inner_radius, inner_thickness) * 0.75, 0, 1)[..., None]
    # brushed gold gradient: bright top-left → deep gold bottom-right, plus a fine highlight band
    g = np.clip(((x - cx) + (y - cy)) / (2.0 * m) + 0.5, 0, 1)[..., None]
    col = np.array(GOLD_HI, np.float32) * (1 - g) + np.array(GOLD, np.float32) * g
    shine = np.clip(1.0 - np.abs((x - cx) * 0.707 + (y - cy) * 0.707) / (0.06 * m), 0, 1)[..., None] * 0.35
    col = col + (np.array([255, 250, 235], np.float32) - col) * shine

    rgb = arr[..., :3]
    al = arr[..., 3:4] / 255.0
    out_a = a + al * (1 - a)
    out_rgb = np.where(out_a > 1e-4, (col * a + rgb * al * (1 - a)) / np.maximum(out_a, 1e-4), 0.0)
    out = np.concatenate([np.clip(out_rgb, 0, 255), np.clip(out_a * 255.0, 0, 255)], axis=-1)
    return Image.fromarray(out.astype(np.uint8), "RGBA")


def build_emblem(m=2048):
    """Gold double ring + 5-stick fan (Red, Green, Black Joker, Red, Green) in a 512-unit design space."""
    k = m / 512.0
    pivot = (256 * k, 452 * k)

    emblem = Image.new("RGBA", (m, m), (0, 0, 0, 0))
    # soft base shadow
    base = Image.new("RGBA", (m, m), (0, 0, 0, 0))
    ImageDraw.Draw(base).ellipse(
        [pivot[0] - 122 * k, pivot[1] - 24 * k, pivot[0] + 122 * k, pivot[1] + 34 * k],
        fill=(1, 18, 10, 170),
    )
    emblem.alpha_composite(base.filter(ImageFilter.GaussianBlur(11 * k)))

    # stick specs: (angle, length, width, head_r, colour, highlight, dark, is_joker)
    specs = [
        (-34, 336, 30, 24, RED, RED_HI, RED_DARK, False),
        (34, 336, 30, 24, RED, RED_HI, RED_DARK, False),
        (-17, 340, 30, 24, GREEN, GREEN_HI, GREEN_DARK, False),
        (17, 340, 30, 24, GREEN, GREEN_HI, GREEN_DARK, False),
        (0, 354, 33, 27, JOKER, JOKER_HI, JOKER_DARK, True),
    ]
    fan = Image.new("RGBA", (m, m), (0, 0, 0, 0))
    for angle, length, width, head_r, color, hi, dark, is_joker in specs:
        layer = make_stick_layer(angle, length * k, width * k, head_r * k, color, hi, dark, is_joker, k, m, pivot)
        fan.alpha_composite(layer)
    # drop shadow of the fan, then the fan itself
    shadow_alpha = fan.split()[3].filter(ImageFilter.GaussianBlur(9 * k))
    shadow = Image.new("RGBA", (m, m), (1, 20, 12, 0))
    shadow.putalpha(shadow_alpha.point(lambda v: int(v * 0.42)))
    emblem.alpha_composite(shadow, (int(5 * k), int(9 * k)))
    emblem.alpha_composite(fan)

    # brushed-gold outer ring + thin inner ring
    emblem = add_ring(emblem, radius=238 * k, thickness=5.6 * k, inner_radius=225 * k, inner_thickness=2.0 * k)
    return emblem


def make_icon_master(n=1024):
    bg = radial_emerald(n, n, 0.5, 0.40, 0.62, 0.62)
    img = Image.fromarray(bg, "RGB").convert("RGBA")
    emblem = build_emblem(2048).resize((n, n), Image.LANCZOS)
    img.alpha_composite(emblem)
    return img.convert("RGB")


def circle_alpha(rgba_img):
    n = rgba_img.width
    arr = np.array(rgba_img).astype(np.float32)
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    dist = np.sqrt((x - (n - 1) / 2.0) ** 2 + (y - (n - 1) / 2.0) ** 2)
    mask = np.clip((n / 2.0 - 1.0) + 0.5 - dist, 0, 1)
    arr[..., 3] = arr[..., 3] * mask
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")


def make_foreground_master(n=1080, scale=0.64):
    canvas = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    size = int(round(n * scale))
    emb = build_emblem(2048).resize((size, size), Image.LANCZOS)
    canvas.alpha_composite(emb, ((n - size) // 2, (n - size) // 2))
    return canvas


def fit_font(draw, text, max_width, start_size, stroke_ratio=0.035):
    size = start_size
    while size > 12:
        font = ImageFont.truetype(FONT, size)
        sw = max(1, int(round(size * stroke_ratio)))
        box = draw.textbbox((0, 0), text, font=font, stroke_width=sw)
        if box[2] - box[0] <= max_width:
            return font, sw
        size -= 2
    font = ImageFont.truetype(FONT, 12)
    return font, 1


def make_feature_master(w=2048, h=1000):
    bg = radial_emerald(w, h, 0.235, 0.50, 0.36, 0.72)
    img = Image.fromarray(bg, "RGB").convert("RGBA")
    # emblem on the left
    emb_px = 910
    emb = build_emblem(2048).resize((emb_px, emb_px), Image.LANCZOS)
    img.alpha_composite(emb, (int(w * 0.235) - emb_px // 2, (h - emb_px) // 2))
    d = ImageDraw.Draw(img)

    right_x = int(w * 0.475)
    max_text_w = int(w * 0.965) - right_x

    # Title: 골프 뽑기 (gold, bold-ish via stroke)
    title = "골프 뽑기"
    font, sw = fit_font(d, title, max_text_w, 190, 0.04)
    tb = d.textbbox((0, 0), title, font=font, stroke_width=sw)
    th = tb[3] - tb[1]
    title_y = int(h * 0.115)
    d.text((right_x, title_y), title, font=font, fill=GOLD_HI + (255,), stroke_width=sw, stroke_fill=GOLD_HI + (255,))

    # English name
    sub = "Golf Bbopgi"
    font2, sw2 = fit_font(d, sub, max_text_w, 96, 0.025)
    sub_y = title_y + th + int(h * 0.035)
    d.text((right_x + 4, sub_y), sub, font=font2, fill=(255, 255, 255, 235), stroke_width=sw2, stroke_fill=(255, 255, 255, 235))
    sb = d.textbbox((0, 0), sub, font=font2, stroke_width=sw2)
    sub_h = sb[3] - sb[1]

    # Gold divider
    line_y = sub_y + sub_h + int(h * 0.055)
    d.rounded_rectangle([right_x + 4, line_y, right_x + 4 + int(max_text_w * 0.42), line_y + 7], radius=4, fill=GOLD + (255,))

    # Tagline (Korean)
    tag = "색깔 뽑기 · 배판 · OECD · 오빠시리즈"
    font3, sw3 = fit_font(d, tag, max_text_w, 74, 0.02)
    tag_y = line_y + int(h * 0.06)
    d.text((right_x + 4, tag_y), tag, font=font3, fill=(190, 222, 203, 255), stroke_width=sw3, stroke_fill=(190, 222, 203, 255))

    # Second tagline (English)
    tag2 = "18-Hole Draw Golf Betting"
    font4, sw4 = fit_font(d, tag2, max_text_w, 58, 0.02)
    tag2_y = tag_y + int(h * 0.105)
    d.text((right_x + 4, tag2_y), tag2, font=font4, fill=GOLD + (235,), stroke_width=sw4, stroke_fill=GOLD + (235,))

    return img.convert("RGB")


def main():
    os.makedirs(DOWNLOADS, exist_ok=True)
    icon_master = make_icon_master(1024)

    # Play Store icon 512 + legacy square mipmaps
    icon_master.resize((512, 512), Image.LANCZOS).save(os.path.join(DOWNLOADS, "golfbbopgi-icon-512.png"), "PNG", optimize=True)

    densities = {"mdpi": (48, 108), "hdpi": (72, 162), "xhdpi": (96, 216), "xxhdpi": (144, 324), "xxxhdpi": (192, 432)}
    round_master = circle_alpha(icon_master.convert("RGBA"))
    fg_master = make_foreground_master(1080, 0.64)

    for name, (legacy_px, fg_px) in densities.items():
        d = os.path.join(RES, f"mipmap-{name}")
        os.makedirs(d, exist_ok=True)
        icon_master.resize((legacy_px, legacy_px), Image.LANCZOS).convert("RGB").save(os.path.join(d, "ic_launcher.png"), "PNG", optimize=True)
        round_master.resize((legacy_px, legacy_px), Image.LANCZOS).save(os.path.join(d, "ic_launcher_round.png"), "PNG", optimize=True)
        fg_master.resize((fg_px, fg_px), Image.LANCZOS).save(os.path.join(d, "ic_launcher_foreground.png"), "PNG", optimize=True)
        print(f"mipmap-{name}: ic_launcher {legacy_px}px, round {legacy_px}px, foreground {fg_px}px")

    # Feature graphic 1024x500
    feature_master = make_feature_master(2048, 1000)
    feature_master.resize((1024, 500), Image.LANCZOS).save(os.path.join(DOWNLOADS, "golfbbopgi-feature-1024x500.png"), "PNG", optimize=True)
    print("downloads/golfbbopgi-icon-512.png (512x512)")
    print("downloads/golfbbopgi-feature-1024x500.png (1024x500)")


if __name__ == "__main__":
    main()
