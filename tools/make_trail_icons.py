"""0.4.39: draws the trail card pictures (Common/UI/Custom/PogoJump/Trails/<id>.png, 168x56) from the trails'
own particle files, so each picture shows what that trail actually puts out: the same textures, colours,
sizes and blend modes, scattered along a bouncy path the way a riding pogo leaves them.

Placeholders until DEL draws proper ones. Needs the game's particle textures, which the CopyGameAssets.bat
in the Thankmas Modjam folder copies into ..\\GameAssets (next to this repo).

Run from the repo root:  python tools/make_trail_icons.py [trail ids...]
"""
import json
import math
import os
import random
import sys

import numpy as np
from PIL import Image

RES = "src/main/resources/"
PARTICLES = RES + "Server/Particles/PogoJump/"
OUT = RES + "Common/UI/Custom/PogoJump/Trails/"
GAME = os.environ.get("POGO_GAME_ASSETS", "../GameAssets") + "/Common/"
W, H = 168, 56
SS = 3                      # supersampling
PX = 44                     # pixels per block in the picture
BG = (16, 27, 40)

# trail id -> particle system (same as PogoTrails.ALL)
SYSTEMS = {
    "reindeer": "Sleigh", "santa": "Santa", "elf": "Elf", "present": "Present", "tree": "Tree",
    "fireflies": "Fireflies", "flames": "Flames", "water": "Water", "aurora": "Aurora", "leaves": "Leaves",
    "lightning": "Lightning", "bubbles": "Bubbles", "blossom": "Blossom", "frost": "Frost", "slime": "Slime",
    "void": "Void", "confetti": "Confetti", "hearts": "Hearts", "rainbow": "Rainbow", "butterflies": "Butterflies",
}

_tex = {}


def texture(path):
    if path not in _tex:
        for root in (RES + "Common/", GAME):
            if os.path.exists(root + path):
                _tex[path] = np.asarray(Image.open(root + path).convert("RGBA")).astype(np.float32) / 255
                break
        else:
            raise SystemExit(f"missing texture {path} (run CopyGameAssets.bat, or set POGO_GAME_ASSETS)")
    return _tex[path]


def hexrgb(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)], np.float32)


def keyed(anim, prop, t, default):
    """Value of an animated property at life fraction t (0..1), linear between keyframes."""
    keys = sorted((int(k), v[prop]) for k, v in anim.items() if prop in v)
    if not keys:
        return default
    p = t * 100
    if p <= keys[0][0]:
        return keys[0][1]
    for (k0, v0), (k1, v1) in zip(keys, keys[1:]):
        if p <= k1:
            f = (p - k0) / max(1e-6, k1 - k0)
            if isinstance(v0, str):
                return hexrgb(v0) * (1 - f) + hexrgb(v1) * f
            if isinstance(v0, dict):
                return v0 if f < 0.5 else v1
            return v0 * (1 - f) + v1 * f
    return keys[-1][1]


def mid(r, rnd):
    return r["Min"] + (r["Max"] - r["Min"]) * rnd.random()


def path(u):
    """The pogo's path across the picture at u (0..1): left to right, two bounces. Blocks."""
    x = 0.25 + u * (W / PX - 0.5)
    hop = abs(math.sin(u * math.pi * 2.2 + 0.3))
    y = 0.22 + 0.55 * hop
    return x, y


def draw_particle(canvas, tex, frame, size_px, angle, colour, alpha, cx, cy, add, ratio=(1.0, 1.0)):
    fw, fh, idx = frame
    th, tw = tex.shape[:2]
    cols = max(1, tw // fw)
    sx, sy = (idx % cols) * fw, (idx // cols) * fh
    img = tex[sy:sy + fh, sx:sx + fw]
    pil = Image.fromarray((img * 255).astype(np.uint8), "RGBA")
    w = max(1, int(size_px * ratio[0] * SS))
    h = max(1, int(size_px * ratio[1] * SS * fh / fw))
    pil = pil.resize((w, h), Image.LANCZOS)
    if angle:
        pil = pil.rotate(angle, resample=Image.BICUBIC, expand=True)
    a = np.asarray(pil).astype(np.float32) / 255
    rgb = a[..., :3] * colour
    al = a[..., 3] * alpha
    x0, y0 = int(cx * SS - a.shape[1] / 2), int(cy * SS - a.shape[0] / 2)
    X0, Y0 = max(0, x0), max(0, y0)
    X1, Y1 = min(canvas.shape[1], x0 + a.shape[1]), min(canvas.shape[0], y0 + a.shape[0])
    if X1 <= X0 or Y1 <= Y0:
        return
    rgb = rgb[Y0 - y0:Y1 - y0, X0 - x0:X1 - x0]
    al = al[Y0 - y0:Y1 - y0, X0 - x0:X1 - x0, None]
    dst = canvas[Y0:Y1, X0:X1]
    if add:
        dst += rgb * al
    else:
        dst[:] = dst * (1 - al) + rgb * al


def render(trail_id, seed=7):
    rnd = random.Random(seed)
    system = json.load(open(PARTICLES + f"PogoJump_Trail_{SYSTEMS[trail_id]}.particlesystem"))
    canvas = np.zeros((H * SS, W * SS, 3), np.float32) + np.array(BG, np.float32) / 255
    jobs = []
    for entry in system["Spawners"]:
        sp = json.load(open(PARTICLES + entry["SpawnerId"] + ".particlespawner"))
        part = sp["Particle"]
        anim = part["Animation"]
        tex = texture(part["Texture"])
        fs = part.get("FrameSize")
        fw, fh = (fs["Width"], fs["Height"]) if fs else (tex.shape[1], tex.shape[0])
        nframes = max(1, (tex.shape[1] // fw) * (tex.shape[0] // fh))
        rate = (sp["SpawnRate"]["Min"] + sp["SpawnRate"]["Max"]) / 2
        life = (sp["ParticleLifeSpan"]["Min"] + sp["ParticleLifeSpan"]["Max"]) / 2
        count = max(3, min(60, int(rate * life * 4.5)))
        acc = sp.get("Attractors", [{}])[0].get("LinearAcceleration", {}).get("Y", 0)
        mode = sp.get("RenderMode")
        add = mode == "BlendAdd"
        ratio_free = part.get("ScaleRatioConstraint") == "None"
        for _ in range(count):
            u = rnd.random()
            x, y = path(u)
            off = sp.get("EmitOffset", {})
            x += mid(off["X"], rnd) if "X" in off else 0
            y += mid(off["Y"], rnd) if "Y" in off else 0
            lf = mid(sp["ParticleLifeSpan"], rnd)
            t = rnd.random() * 0.9
            age = t * lf
            v = sp["InitialVelocity"]
            speed, pitch, yaw = mid(v["Speed"], rnd), math.radians(mid(v["Pitch"], rnd)), math.radians(mid(v["Yaw"], rnd))
            vx, vy = speed * math.cos(pitch) * math.cos(yaw), speed * math.sin(pitch)
            px, py = x + vx * age, y + vy * age + 0.5 * acc * age * age
            py = min(py, H / PX - 0.22)   # keep risers (bubbles, butterflies) inside the picture
            sc0, sc1 = anim["0"]["Scale"], anim["100"]["Scale"]
            k = rnd.random()
            sx = (sc0["X"]["Min"] + (sc0["X"]["Max"] - sc0["X"]["Min"]) * k) * (1 - t) + (sc1["X"]["Min"] + (sc1["X"]["Max"] - sc1["X"]["Min"]) * k) * t
            sy = (sc0["Y"]["Min"] + (sc0["Y"]["Max"] - sc0["Y"]["Min"]) * k) * (1 - t) + (sc1["Y"]["Min"] + (sc1["Y"]["Max"] - sc1["Y"]["Min"]) * k) * t
            colour = keyed(anim, "Color", t, "#ffffff")
            colour = hexrgb(colour) if isinstance(colour, str) else colour
            alpha = float(keyed(anim, "Opacity", t, 1.0))
            fr = keyed(anim, "FrameIndex", t, None)
            idx = rnd.randint(int(fr["Min"]), int(fr["Max"])) if fr else 0
            idx = min(idx, nframes - 1)
            rot = part.get("InitialAnimationFrame", {}).get("Rotation", {}).get("Z", {"Min": 0, "Max": 0})
            angle = mid(rot, rnd)
            size = max(sx, 0.02) * PX * 2.0
            # free ratio: X and Y are the quad's own sizes (undo the frame's aspect)
            ratio = (1.0, sy / max(sx, 1e-6) * fw / fh) if ratio_free else (1.0, 1.0)
            if mode == "Erosion":   # eroding sprites: the texture's alpha is cut away as opacity drops
                tex_use = tex.copy()
                tex_use[..., 3] = np.clip((tex[..., 3] - (1 - alpha)) / max(alpha, 0.05), 0, 1)
                jobs.append((True, tex_use, (fw, fh, idx), size, angle, colour, 1.0, px * PX, H - py * PX, ratio))
                continue
            jobs.append((add, tex, (fw, fh, idx), size, angle, colour, alpha, px * PX, H - py * PX, ratio))
    # normal-blended particles first, glowing ones on top (reads like the game: glows sit over solids)
    for add, *rest in sorted(jobs, key=lambda j: j[0]):
        draw_particle(canvas, *rest[:-1], add, rest[-1])
    out = np.clip(canvas, 0, 1)
    img = Image.fromarray((out * 255).astype(np.uint8), "RGB").resize((W, H), Image.LANCZOS)
    return img.convert("RGBA")


def main():
    ids = sys.argv[1:] or list(SYSTEMS)
    for tid in ids:
        render(tid).save(OUT + tid + ".png")
        print("drew", tid)


if __name__ == "__main__":
    main()
