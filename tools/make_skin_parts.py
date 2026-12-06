"""Skin models with extra parts (0.4.24 Reindeer antlers, 0.4.25 Santa buttons, 0.4.27 Elf buttons, 0.4.30 Present bow).

DEL builds each skin's extra parts in the pogo's own model space and exports them on their own
(tools/PogoStick<Parts>.blockymodel). This script adds them to the plain pogo models as children of
the bone they belong to, so they move with that bone in every animation (like the snowman's buttons):
  - Reindeer: the antlers on PogoHandles.
  - Santa: the coat buttons on PogoBody.
  - Elf: the tunic buttons on PogoBody.
  - Present: the bow on top, on PogoBody.
Writes PogoStick_<Skin>.blockymodel (placed and held) and PogoStick_<Skin>_Attachment.blockymodel (ridden).
Run from the project root: python3 tools/make_skin_parts.py
"""
import copy, json

ITEMS = "src/main/resources/Common/Items/PogoJump/"
SKINS = {  # skin -> (parts file, bone they hang on, node name prefix)
    "Reindeer": ("tools/PogoStickHorns.blockymodel", "PogoHandles", "Reindeer"),
    "Santa": ("tools/PogoStickSanta.blockymodel", "PogoBody", "Santa"),
    "Elf": ("tools/PogoStickElfButtons.blockymodel", "PogoBody", "Elf"),
    "Present": ("tools/PogoStickBow.blockymodel", "PogoBody", "Present"),
    "Tree": ("tools/PogoStickBaubles.blockymodel", "PogoBody", "Tree"),
}

def add(a, b): return {k: a[k] + b[k] for k in "xyz"}
def sub(a, b): return {k: a[k] - b[k] for k in "xyz"}

def find(nodes, name, frame=None):
    """The node called `name` and the model-space point its children are placed from (position + offset up the chain)."""
    frame = frame or {"x": 0, "y": 0, "z": 0}
    for n in nodes:
        base = add(add(frame, n["position"]), n.get("shape", {}).get("offset", {"x": 0, "y": 0, "z": 0}))
        if n["name"] == name: return n, base
        hit = find(n.get("children", []), name, base)
        if hit: return hit
    return None

def part_nodes(parts_file, prefix):
    root = json.load(open(parts_file))["nodes"][0]
    base = add(root["position"], root["shape"]["offset"])     # the first part's box sits here
    first = copy.deepcopy(root)
    first.pop("children", None)
    first["name"] = prefix + "Part1"
    first["position"] = base
    first["shape"]["offset"] = {"x": 0, "y": 0, "z": 0}
    first["shape"]["settings"]["isPiece"] = False
    out = [first]
    for c in root.get("children", []):
        n = copy.deepcopy(c)
        n["name"] = prefix + c["name"].split("--")[0]
        n["position"] = add(base, c["position"])           # model space
        out.append(n)
    return out

def build(src, dst, parts_file, bone, prefix):
    model = json.load(open(ITEMS + src))
    node, frame = find(model["nodes"], bone)
    ids = []
    def collect(ns):
        for n in ns:
            if str(n["id"]).isdigit(): ids.append(int(n["id"]))
            collect(n.get("children", []))
    collect(model["nodes"])
    next_id = max(ids) + 1
    for n in part_nodes(parts_file, prefix):
        n["position"] = sub(n["position"], frame)          # relative to the bone
        n["id"] = str(next_id); next_id += 1
        node.setdefault("children", []).append(n)
    with open(ITEMS + dst, "w") as fh:
        json.dump(model, fh, indent=2)
    print(f"{dst}: {prefix} parts added under {bone}")

for skin, (parts, bone, prefix) in SKINS.items():
    build("PogoStick.blockymodel", f"PogoStick_{skin}.blockymodel", parts, bone, prefix)
    build("PogoStick_Attachment.blockymodel", f"PogoStick_{skin}_Attachment.blockymodel", parts, bone, prefix)
