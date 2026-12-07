"""0.4.39: draws the drop card pictures (Common/UI/Custom/PogoJump/Drops/<id>.png, 168x56): the things each
drop leaves on the ground, standing on a strip of snow. Placeholders until DEL draws proper ones.

Run from the repo root:  python tools/make_drop_icons.py
"""
import math
import shutil

from PIL import Image, ImageDraw, ImageFilter

UI = "src/main/resources/Common/UI/Custom/PogoJump/"
OUT = UI + "Drops/"
W, H, S = 168, 56, 4          # drawn at 4x, then scaled down
BG = (16, 27, 40)
GROUND = 46                   # y of the ground line (1x)


def canvas():
    im = Image.new("RGBA", (W * S, H * S), BG + (255,))
    d = ImageDraw.Draw(im)
    d.rectangle([0, GROUND * S, W * S, H * S], fill=(42, 58, 74, 255))      # ground
    d.rectangle([0, GROUND * S, W * S, GROUND * S + S], fill=(70, 92, 112, 255))
    return im, d


def finish(im, name):
    im.resize((W, H), Image.LANCZOS).save(OUT + name + ".png")


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3]) + (255,)


def present(d, x, w, h, box, ribbon, dots=False):
    """A wrapped box standing on the ground, x = left edge (1x px)."""
    x0, y0, x1, y1 = x * S, (GROUND - h) * S, (x + w) * S, GROUND * S
    d.rectangle([x0, y0, x1, y1], fill=box)
    d.rectangle([x0, y0, x1, y0 + 3 * S], fill=shade(box, 1.18))                 # lid
    d.rectangle([x1 - 2 * S, y0, x1, y1], fill=shade(box, 0.75))                 # side shade
    if dots:
        for i in range(3):
            for j in range(3):
                cx, cy = x0 + (2 + i * (w - 4) / 2.5) * S, y0 + (5 + j * (h - 7) / 2.5) * S
                d.ellipse([cx - S, cy - S, cx + S, cy + S], fill=(250, 240, 230, 255))
    mx = (x0 + x1) // 2
    d.rectangle([mx - S, y0, mx + S, y1], fill=ribbon)                           # ribbon
    d.rectangle([x0, y0 + 4 * S, x1, y0 + 6 * S], fill=ribbon)
    bow = 3.5 * S
    d.ellipse([mx - 2 * bow, y0 - bow, mx, y0 + 0.4 * bow], fill=ribbon)          # bow
    d.ellipse([mx, y0 - bow, mx + 2 * bow, y0 + 0.4 * bow], fill=ribbon)
    d.ellipse([mx - S, y0 - S, mx + S, y0 + S], fill=shade(ribbon, 0.8))


def bauble(d, cx, r, colour):
    """A round ornament resting on the ground, cx = centre (1x px)."""
    cy = GROUND - r
    X, Y, R = cx * S, cy * S, r * S
    d.ellipse([X - R, Y - R, X + R, Y + R], fill=colour)
    d.ellipse([X - R * 0.8, Y - R * 0.55, X + R * 0.95, Y + R], fill=shade(colour, 0.78))
    d.ellipse([X - R * 0.85, Y - R * 0.9, X + R * 0.7, Y + R * 0.55], fill=colour)
    d.ellipse([X - R * 0.55, Y - R * 0.65, X - R * 0.15, Y - R * 0.25], fill=(255, 255, 255, 200))   # shine
    d.rectangle([X - R * 0.3, Y - R - 2.5 * S, X + R * 0.3, Y - R + S], fill=(214, 182, 92, 255))    # cap
    d.ellipse([X - 1.5 * S, Y - R - 5 * S, X + 1.5 * S, Y - R - 2 * S], outline=(214, 182, 92, 255), width=S)


def candy_cane(d, x):
    """A standing candy cane, x = stick centre (1x px)."""
    top, bottom, w = GROUND - 22, GROUND, 3
    stripes = [(235, 60, 60, 255), (250, 246, 240, 255)]
    for i, y in enumerate(range(top, bottom, 3)):
        d.rectangle([(x - w / 2) * S, y * S, (x + w / 2) * S, min(bottom, y + 3) * S], fill=stripes[i % 2])
    # hook
    cx, cy, r = x + 4, top, 4
    for a in range(180, 361, 15):
        ang = math.radians(a)
        px, py = cx + r * math.cos(ang), cy + r * math.sin(ang)
        col = stripes[(a // 30) % 2]
        d.ellipse([(px - w / 2) * S, (py - w / 2) * S, (px + w / 2) * S, (py + w / 2) * S], fill=col)


def winter_roll(d, x):
    """A rolled pastry on its side, x = left edge."""
    w, h = 18, 11
    y0 = GROUND - h
    d.rounded_rectangle([x * S, y0 * S, (x + w) * S, GROUND * S], radius=5 * S, fill=(176, 112, 62, 255))
    d.rounded_rectangle([x * S, y0 * S, (x + w) * S, (y0 + 3) * S], radius=2 * S, fill=(214, 150, 92, 255))
    cx, cy = (x + w - 4) * S, (y0 + h / 2) * S
    d.ellipse([cx - 5 * S, cy - 5.5 * S, cx + 5 * S, cy + 5.5 * S], fill=(240, 222, 196, 255))
    for k, r in enumerate((4.2, 2.8, 1.4)):
        d.ellipse([cx - r * S, cy - r * 1.1 * S, cx + r * S, cy + r * 1.1 * S],
                  outline=(150, 82, 46, 255), width=S)
    d.ellipse([(x + 4) * S, (y0 - 1) * S, (x + 9) * S, (y0 + 1.5) * S], fill=(255, 255, 255, 255))   # icing


def stocking(d, x):
    """A red stocking standing on its foot, x = left edge."""
    red, white = (204, 44, 52, 255), (245, 245, 245, 255)
    top = GROUND - 24
    d.rectangle([x * S, (top + 5) * S, (x + 9) * S, (GROUND - 6) * S], fill=red)               # leg
    d.rounded_rectangle([x * S, (GROUND - 9) * S, (x + 16) * S, GROUND * S], radius=4 * S, fill=red)   # foot
    d.rounded_rectangle([(x + 11) * S, (GROUND - 9) * S, (x + 16) * S, GROUND * S], radius=3 * S, fill=(150, 30, 36, 255))
    d.rounded_rectangle([(x - 1) * S, top * S, (x + 10) * S, (top + 6) * S], radius=2 * S, fill=white)   # cuff
    d.rectangle([x * S, (top + 9) * S, (x + 9) * S, (top + 11) * S], fill=(46, 150, 72, 255))   # band


def snow_patch(d, x, w, h):
    """A low mound of snow on the ground."""
    d.ellipse([x * S, (GROUND - h) * S, (x + w) * S, (GROUND + h * 0.6) * S], fill=(236, 244, 252, 255))
    d.ellipse([(x + w * 0.15) * S, (GROUND - h * 0.95) * S, (x + w * 0.55) * S, (GROUND - h * 0.4) * S],
              fill=(255, 255, 255, 255))
    d.ellipse([(x + w * 0.55) * S, (GROUND - h * 0.2) * S, (x + w * 0.98) * S, (GROUND + h * 0.6) * S],
              fill=(196, 212, 232, 255))


def sparkles(d, pts):
    for x, y, r in pts:
        d.line([(x - r) * S, y * S, (x + r) * S, y * S], fill=(255, 255, 255, 230), width=S)
        d.line([x * S, (y - r) * S, x * S, (y + r) * S], fill=(255, 255, 255, 230), width=S)


RED, GREEN, GOLD, BLUE, WHITE = (210, 52, 52, 255), (52, 168, 84, 255), (232, 182, 60, 255), (70, 130, 222, 255), (240, 240, 236, 255)


def main():
    import os
    os.makedirs(OUT, exist_ok=True)
    shutil.copy(UI + "Trails/none.png", OUT + "none.png")

    im, d = canvas()
    present(d, 14, 22, 18, (226, 128, 40, 255), (250, 230, 120, 255))
    present(d, 48, 18, 14, GREEN, (220, 40, 40, 255))
    present(d, 76, 24, 22, RED, (245, 245, 245, 255), dots=True)
    present(d, 112, 18, 15, WHITE, (46, 150, 72, 255))
    present(d, 138, 16, 12, RED, (250, 214, 90, 255))
    finish(im, "presents")

    im, d = canvas()
    candy_cane(d, 22)
    winter_roll(d, 40)
    stocking(d, 72)
    candy_cane(d, 104)
    winter_roll(d, 118)
    stocking(d, 146)
    finish(im, "holiday")

    im, d = canvas()
    for cx, r, c in ((22, 8, RED), (48, 6, GOLD), (72, 9, BLUE), (98, 7, GREEN), (122, 8, GOLD), (146, 6, RED)):
        bauble(d, cx, r, c)
    finish(im, "baubles")

    im, d = canvas()
    bauble(d, 18, 7, RED)
    present(d, 32, 18, 15, GREEN, (220, 40, 40, 255))
    bauble(d, 64, 6, GOLD)
    present(d, 78, 20, 19, RED, (245, 245, 245, 255), dots=True)
    bauble(d, 114, 8, BLUE)
    present(d, 128, 18, 13, (226, 128, 40, 255), (250, 230, 120, 255))
    bauble(d, 156, 5, GREEN)
    finish(im, "tree")

    im, d = canvas()
    for x, w, h in ((6, 34, 9), (44, 26, 7), (74, 40, 11), (118, 24, 6), (138, 28, 9)):
        snow_patch(d, x, w, h)
    sparkles(d, ((26, 30, 2), (90, 28, 2.5), (150, 32, 2), (60, 36, 1.5), (128, 38, 1.5)))
    finish(im, "snow")
    print("drop pictures written")


if __name__ == "__main__":
    main()
