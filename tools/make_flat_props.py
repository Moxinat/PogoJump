"""0.4.40: lying-down copies of the dropped candy cane, winter roll and stocking.

Takes the standing props from tools/make_holiday_props.py (Common/Blocks/PogoJump/Props/<name>.blockymodel),
puts the whole model under one new root node that tips it onto its side (90 degrees about X or Z, whichever
leaves it lowest, so the cane's hook lies flat too), then moves it to the middle of its block on the floor.
Writes <name>_Flat.blockymodel next to it. Same geometry and textures; nothing is redrawn.

Run from the repo root:  python tools/make_flat_props.py
"""
import copy
import json
import math
import os

import numpy as np

PROPS = "src/main/resources/Common/Blocks/PogoJump/Props/"
MODELS = ["WinterHoliday_Ornament_Cane", "WinterHoliday_Ornament_WinterRoll", "WinterHoliday_Stocking"]

# bounds() as in make_holiday_props.py (copied so that script doesn't have to run)
def qmat(q):
    x, y, z, w = q["x"], q["y"], q["z"], q["w"]
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def vec(d):
    return np.array([d.get(k, 0) for k in "xyz"], dtype=float)


def bounds(nodes):
    pts = []

    def walk(ns, T=np.zeros(3), R=np.eye(3)):
        for n in ns:
            Rn = R @ qmat(n["orientation"])
            piv = T + R @ vec(n["position"])
            s = n.get("shape", {})
            off = vec(s.get("offset", {}))
            size = s.get("settings", {}).get("size")
            if size:
                h = vec(size) / 2
                c = piv + Rn @ off
                for a in (-1, 1):
                    for b in (-1, 1):
                        for d in (-1, 1):
                            pts.append(c + Rn @ (h * np.array([a, b, d])))
            walk(n.get("children", []), piv + Rn @ off, Rn)

    walk(nodes)
    P = np.array(pts)
    return P.min(axis=0), P.max(axis=0)


def big_bottom(nodes):
    """How high the bottom of the model's biggest box sits: lower is better, so the body rests on the
    floor and small trims (the cane's bow) point up rather than propping it up."""
    best = (0, 0)

    def walk(ns, T=np.zeros(3), R=np.eye(3)):
        nonlocal best
        for n in ns:
            Rn = R @ qmat(n["orientation"])
            piv = T + R @ vec(n["position"])
            s = n.get("shape", {})
            off = vec(s.get("offset", {}))
            size = s.get("settings", {}).get("size")
            if size and s.get("type") == "box":
                h = vec(size) / 2
                c = piv + Rn @ off
                low = min((c + Rn @ (h * np.array([a, b, d])))[1] for a in (-1, 1) for b in (-1, 1) for d in (-1, 1))
                vol = float(np.prod(vec(size)))
                if vol > best[0]:
                    best = (vol, low)
            walk(n.get("children", []), piv + Rn @ off, Rn)

    walk(nodes)
    return best[1]


def tipped(model, axis, deg):
    half = math.radians(deg) / 2
    q = {"x": 0, "y": 0, "z": 0, "w": round(math.cos(half), 5)}
    q[axis] = round(math.sin(half), 5)
    out = copy.deepcopy(model)
    root = {"id": "99990", "name": "LieFlat", "position": {"x": 0, "y": 0, "z": 0}, "orientation": q,
            "shape": {"type": "none", "offset": {"x": 0, "y": 0, "z": 0}, "stretch": {"x": 1, "y": 1, "z": 1},
                      "settings": {"isPiece": True}, "textureLayout": {}, "unwrapMode": "custom",
                      "visible": True, "doubleSided": False, "shadingMode": "flat"},
            "children": out["nodes"]}
    out["nodes"] = [root]
    lo, hi = bounds(out["nodes"])
    root["position"] = {"x": round(-(lo[0] + hi[0]) / 2, 3), "y": round(-lo[1] + 0.05, 3),
                        "z": round(-(lo[2] + hi[2]) / 2, 3)}
    return out, hi[1] - lo[1]


for name in MODELS:
    model = json.load(open(PROPS + name + ".blockymodel"))
    # tip it 60-120 degrees either way about X or Z and keep the lowest: that's lying flat, and it also
    # undoes the slight lean the game's wall models have
    tries = [(a, d) for a in ("x", "z") for d in list(range(60, 121)) + list(range(-120, -59))]
    best = min((tipped(model, a, d) + (a, d) for a, d in tries), key=lambda t: (round(t[1], 1), round(big_bottom(t[0]["nodes"]), 1)))
    out, height, axis, sign = best
    json.dump(out, open(PROPS + name + "_Flat.blockymodel", "w", newline="\n"), indent=2)
    lo, hi = bounds(out["nodes"])
    print(f"{name}: tipped {sign} degrees about {axis} -> x {lo[0]:.1f}..{hi[0]:.1f} "
          f"y {lo[1]:.1f}..{hi[1]:.1f} z {lo[2]:.1f}..{hi[2]:.1f}")
