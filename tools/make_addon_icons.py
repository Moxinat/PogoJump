"""0.4.52: builds the addon card pictures (Common/UI/Custom/PogoJump/Addons/<id>.png) from DEL's art.

Addon cards are 253 wide (two per row), so the picture area is 249x54. The picture is saved at 2x (672x108),
on the card's dark blue, with the art centred in the part left of the price tag (top-right, 72 wide).

Run from the repo root:  python tools/make_addon_icons.py
"""
import os

from PIL import Image

UI = "src/main/resources/Common/UI/Custom/PogoJump/"
OUT = UI + "Addons/"
W, H = 498, 108               # 2x the 249x54 picture area (253-wide card)
TAG = 144                     # 2x the price tag's width
BG = (16, 27, 40)

# addon id -> DEL's art in tools/
ART = {"return_to_sender": "tools/PogoReturnToSender.png",
       "pogo_glider": "tools/PogoToGlider.png"}


def build(addon_id, src):
    art = Image.open(src).convert("RGBA")
    h = H - 4
    w = round(art.width * h / art.height)
    art = art.resize((w, h), Image.LANCZOS)
    out = Image.new("RGBA", (W, H), BG + (255,))
    x = max(0, ((W - TAG) - w) // 2)
    out.alpha_composite(art, (x, 2))
    out.save(OUT + addon_id + ".png")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for addon_id, src in ART.items():
        build(addon_id, src)
    print("addon pictures written to " + OUT)
