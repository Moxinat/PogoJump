"""The record-holder crown: the game's own King's Crown, as a rigid attachment on the rider's Head bone.

Writes src/main/resources/Common/Items/PogoJump/PogoKingsCrown_Attachment.blockymodel.

Needs the game's King's Crown cosmetic model, which is a Hytale asset and isn't kept in this repo:
copy Common/Cosmetics/Head/KingsCrown.blockymodel from the game's Assets.zip to
tools/KingsCrown_reference.blockymodel, then run from the project root:
    python3 tools/make_crown_model.py

The crown's cloth is greyscale and is tinted per record by the Fantasy_Cotton gradient
(see PogoCrown.colourFor); the texture used is the game's Cosmetics/Head/KingsCrown_Red.png.
"""
import json
import os

OUT = "src/main/resources/Common/Items/PogoJump/PogoKingsCrown_Attachment.blockymodel"
REF = "tools/KingsCrown_reference.blockymodel"

SIT = 14     # band bottom, pixels above the Head pivot (DEL picked 14 in game)
SIT_Z = -3   # centred over the hair, not the face (face is +Z)

if not os.path.exists(REF):
    raise SystemExit("Copy the game's Common/Cosmetics/Head/KingsCrown.blockymodel to " + REF + " first.")

nid = [100]


def node(name, pos, children=()):
    nid[0] += 1
    return {"id": str(nid[0]), "name": name, "position": {"x": pos[0], "y": pos[1], "z": pos[2]},
            "orientation": {"x": 0, "y": 0, "z": 0, "w": 1},
            "shape": {"type": "none", "offset": {"x": 0, "y": 0, "z": 0}, "stretch": {"x": 1, "y": 1, "z": 1},
                      "settings": {"isPiece": True}, "textureLayout": {}, "unwrapMode": "custom", "visible": True,
                      "doubleSided": False, "shadingMode": "flat"},
            "children": list(children)}


def find(n, name):
    if n.get("name") == name:
        return n
    for c in n.get("children", []):
        r = find(c, name)
        if r:
            return r
    return None


kc = json.load(open(REF))
base = find(kc["nodes"][0], "CrownBase")
assert base, "CrownBase not found in " + REF
base["position"] = {"x": 0, "y": 2.5, "z": base["position"]["z"]}   # the band is 5 tall, centred on its pivot

# The player skeleton chain (same names and offsets as the game's player) down to Head. The game
# binds attachment nodes to skeleton bones by name; PogoCrownFloat isn't a player bone, so it rides
# on Head as a static piece.
crown = node("PogoCrownFloat", (0, SIT, SIT_Z), [base])
head = node("Head", (0, 8, -1), [crown])
chest = node("Chest", (0, 5, -3), [head])
belly = node("Belly", (0, 4, 0), [chest])
pelvis = node("Pelvis", (0, 51, 0), [belly])
origin = node("Origin", (0, 0, 0), [pelvis])
json.dump({"format": "character", "lod": "auto", "nodes": [origin]}, open(OUT, "w"), separators=(",", ":"))
print("crown attachment written:", OUT)
