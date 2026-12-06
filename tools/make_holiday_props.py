"""0.4.30: standing copies of the game's Winter Holiday wall decorations, dropped by the Present pogo.

The game's WinterHoliday_Cane, _WinterRoll and _Stocking models are built to hang on a wall: they sit at
the back edge of their block (the cane even reaches into the next block) and the roll floats up off the
floor. Dropped on the ground that looks wrong, so this copies each model and only moves it so it stands
in the middle of its block on the floor. Same geometry and the game's own textures; nothing is redrawn.

Needs the game's models (from the game's Assets.zip, Common/Items/Hypixel/Event_Decoration/Winter Holiday_Props/).
Run from the project root: python3 tools/make_holiday_props.py "<folder with the three .blockymodel files>"
"""
import copy, json, os, sys
import numpy as np

SRC = sys.argv[1] if len(sys.argv) > 1 else "tools/game_models"
OUT = "src/main/resources/Common/Blocks/PogoJump/Props/"
MODELS = ["WinterHoliday_Ornament_Cane", "WinterHoliday_Ornament_WinterRoll", "WinterHoliday_Stocking", "WinterHoliday_Ornamet_Bauble"]  # 0.4.31: + bauble (Tree pogo)

def qmat(q):
    x, y, z, w = q["x"], q["y"], q["z"], q["w"]
    return np.array([[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)], [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)],
                     [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]])
def vec(d): return np.array([d.get(k, 0) for k in "xyz"], dtype=float)

def bounds(nodes):
    pts = []
    def walk(ns, T=np.zeros(3), R=np.eye(3)):
        for n in ns:
            Rn = R @ qmat(n["orientation"]); piv = T + R @ vec(n["position"])
            s = n.get("shape", {}); off = vec(s.get("offset", {})); size = s.get("settings", {}).get("size")
            if size:
                h = vec(size) / 2; c = piv + Rn @ off
                for a in (-1, 1):
                    for b in (-1, 1):
                        for d in (-1, 1): pts.append(c + Rn @ (h * np.array([a, b, d])))
            walk(n.get("children", []), piv + Rn @ off, Rn)
    walk(nodes)
    P = np.array(pts)
    return P.min(axis=0), P.max(axis=0)

os.makedirs(OUT, exist_ok=True)
for name in MODELS:
    model = json.load(open(os.path.join(SRC, name + ".blockymodel")))
    lo, hi = bounds(model["nodes"])
    move = np.array([-(lo[0] + hi[0]) / 2, -lo[1], -(lo[2] + hi[2]) / 2])   # centre x/z, bottom on the floor
    out = copy.deepcopy(model)
    for n in out["nodes"]:
        for i, k in enumerate("xyz"):
            n["position"][k] = round(n["position"].get(k, 0) + move[i], 3)
    lo2, hi2 = bounds(out["nodes"])
    json.dump(out, open(OUT + name + ".blockymodel", "w"), indent=2)
    print(f"{name}: moved by {np.round(move, 2)} -> x {lo2[0]:.1f}..{hi2[0]:.1f} y {lo2[1]:.1f}..{hi2[1]:.1f} z {lo2[2]:.1f}..{hi2[2]:.1f}")
