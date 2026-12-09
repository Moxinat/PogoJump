"""0.3.55: one held-item variant per pogo look, so the pogo in your hand matches your skin/colours.

Copies PogoStick.json (same name, icon, interactions) with the skin's model and texture,
no recipe (so crafting stays one recipe) and no creative category (hidden from the library).
Run from the project root: python3 tools/make_held_skin_items.py
"""
import json, os

ROOT = "src/main/resources/Server/Item/Items/PogoJump"
OUT = os.path.join(ROOT, "HeldSkins")
BODY = ["Black", "Blue", "Brown", "Charcoal", "Cream", "Green", "Grey", "Lime", "Orange", "Pink", "Purple", "Red", "Turquoise", "White", "Yellow"]
HANDLE = ["Blue", "Green", "Grey", "Orange", "Pink", "Purple", "Red", "Yellow"]
LIGHT = ["Amber", "Blue", "Green", "Purple", "Red"]
TEX = "Items/PogoJump/Textures/"
PLAIN = "Items/PogoJump/PogoStick.blockymodel"
BUTTONS = "Items/PogoJump/PogoStick_WithButtons.blockymodel"
ANTLERS = "Items/PogoJump/PogoStick_Reindeer.blockymodel"   # 0.4.24, from tools/make_skin_parts.py
SANTA = "Items/PogoJump/PogoStick_Santa.blockymodel"         # 0.4.25, from tools/make_skin_parts.py
ELF = "Items/PogoJump/PogoStick_Elf.blockymodel"             # 0.4.27, from tools/make_skin_parts.py
PRESENT = "Items/PogoJump/PogoStick_Present.blockymodel"     # 0.4.30, from tools/make_skin_parts.py
TREE = "Items/PogoJump/PogoStick_Tree.blockymodel"           # 0.4.31, from tools/make_skin_parts.py
SKINS = {  # id -> (model, texture)
    "candy_cane": (PLAIN, TEX + "PogoStickTexture_CandyCane.png"),
    "gingerbread": (BUTTONS, TEX + "PogoStickTexture_GingerBread.png"),
    "snowman": (BUTTONS, TEX + "PogoStickTexture_Snowman.png"),
    "reindeer": (ANTLERS, TEX + "PogoStickTexture_Reindeer.png"),
    "santa": (SANTA, TEX + "PogoStickTexture_Santa.png"),
    "elf": (ELF, TEX + "PogoStickTexture_Elf.png"),
    "present": (PRESENT, TEX + "PogoStickTexture_Present.png"),
    "tree": (TREE, TEX + "PogoStickTexture_Tree.png"),
}
for b in BODY:
    for h in HANDLE:
        for l in LIGHT:
            SKINS[f"custom_{b}_{h}_{l}"] = (PLAIN, f"Items/PogoJump/Basic Colours/PogoStickTexture_{b}_{h}_{l}.png")

base = json.load(open(os.path.join(ROOT, "PogoStick.json")))
base.pop("Recipe", None)
base.pop("IconProperties", None)   # 0.3.61: these shrink and tilt the item in the menu's 3D previews
base["Categories"] = []
base["Variant"] = True   # 0.3.72: hidden from the creative library (eye icon shows variants)
os.makedirs(OUT, exist_ok=True)
for f in os.listdir(OUT):
    if f.endswith(".json"): os.remove(os.path.join(OUT, f))
for skin, (model, texture) in SKINS.items():
    item = dict(base)
    item["Model"] = model
    item["Texture"] = texture
    # 0.4.50: every part of an asset name starts with a capital (Hytale warns otherwise):
    # "candy_cane" -> PogoStick_Skin_Candy_Cane, "custom_Red_Grey_Amber" -> PogoStick_Skin_Custom_Red_Grey_Amber
    name = "_".join(part[:1].upper() + part[1:] for part in skin.split("_"))
    with open(os.path.join(OUT, f"PogoStick_Skin_{name}.json"), "w") as fh:
        json.dump(item, fh, indent=2)
print(f"wrote {len(SKINS)} held-skin items to {OUT}")
