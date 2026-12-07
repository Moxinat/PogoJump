"""0.4.39: writes the new pogo trails' particle systems and spawners (Server/Particles/PogoJump).

Each trail is one PogoJump_Trail_<Name>.particlesystem made of a few spawners. The spawners follow the
same layout as the hand-made 0.3.x trail spawners (which work in game), using the game's own particle
textures (Particles/Textures/...) or ours (Particles/PogoJump/...). Spritesheets give FrameSize and a
frame count; the frame is picked at random per particle unless the spawner animates it.

Run from the repo root:  python tools/make_trails.py
"""
import json
import os

OUT = "src/main/resources/Server/Particles/PogoJump/"
TEX_OUT = "src/main/resources/Common/Particles/PogoJump/"
G = "Particles/Textures/"   # the game's particle textures
P = "Particles/PogoJump/"   # ours


def rng(a, b):
    return {"Min": a, "Max": b}


def scale(a, b, c=None, d=None):
    """Uniform scale a..b (or X a..b, Y c..d)."""
    return {"X": rng(a, b), "Y": rng(a, b) if c is None else rng(c, d)}


def spawner(tex, *, rate, life, speed, pitch=(-40, 40), accel=0.0, maxc=None, blend="BlendAdd", light=0.0,
            s0=(0.12, 0.2), s1=(0.02, 0.05), s0y=None, s1y=None, colors=None, opacity=None, frames=None,
            frame_anim=None, spin=(90, 180), start_rot=True, emit=(0.15, 0.0, 0.3), ratio="OneToOne"):
    """One spawner. colors/opacity: {percent: value}. frames: (w, h, count) of a spritesheet.
    frame_anim: {percent: frame} to animate the frame instead of picking one at random."""
    if maxc is None:
        maxc = max(4, int(rate[1] * life[1] * 1.4) + 1)
    anim = {}

    def key(k):
        return anim.setdefault(str(k), {})

    key(0)["Scale"] = scale(*s0) if s0y is None else scale(s0[0], s0[1], *s0y)
    key(100)["Scale"] = scale(*s1) if s1y is None else scale(s1[0], s1[1], *s1y)
    for k, v in (opacity or {0: 1.0, 75: 0.8, 100: 0.0}).items():
        key(k)["Opacity"] = v
    for k, v in (colors or {}).items():
        key(k)["Color"] = v
    if frames and frame_anim:
        for k, f in frame_anim.items():
            key(k)["FrameIndex"] = rng(f, f)
    elif frames:
        key(0)["FrameIndex"] = rng(0, frames[2] - 1)
    if spin:
        key(100)["Rotation"] = {"X": rng(0, 0), "Y": rng(0, 0), "Z": rng(*spin)}
    anim = {k: anim[k] for k in sorted(anim, key=int)}
    particle = {
        "Texture": tex,
        "SoftParticles": "Disable",
        "UVOption": "RandomFlipU",
        "ScaleRatioConstraint": ratio,
    }
    if frames:
        particle["FrameSize"] = {"Width": frames[0], "Height": frames[1]}
    particle["InitialAnimationFrame"] = {
        "Rotation": {"X": rng(0, 0), "Y": rng(0, 0), "Z": rng(0, 360) if start_rot else rng(0, 0)}}
    particle["Animation"] = anim
    ex, ey0, ey1 = emit
    return {
        "Shape": "Sphere",
        "EmitOffset": {"X": rng(-ex, ex), "Y": rng(ey0, ey1), "Z": rng(-ex, ex)},
        "LifeSpan": 0,
        "SpawnRate": rng(*rate),
        "MaxConcurrentParticles": maxc,
        "ParticleLifeSpan": rng(*life),
        "InitialVelocity": {"Yaw": rng(0, 360), "Pitch": rng(*pitch), "Speed": rng(*speed)},
        "ParticleRotationInfluence": "Billboard",
        "TrailSpawnerPositionMultiplier": 1.0,
        "TrailSpawnerRotationMultiplier": 1.0,
        "Attractors": [{"LinearAcceleration": {"X": 0, "Y": accel, "Z": 0}}],
        "RenderMode": blend,
        "LightInfluence": light,
        "LinearFiltering": True,
        "Particle": particle,
    }


def flicker(step=10):
    """Firefly blink: alternate the 2 frames every `step` percent."""
    return {k: (k // step) % 2 for k in range(0, 101, step)}


FADE_IN = {0: 0.0, 15: 1.0, 80: 0.8, 100: 0.0}
POP = {0: 0.6, 85: 0.6, 100: 0.0}

# trail name -> {spawner suffix: spawner}
TRAILS = {
    "Fireflies": {
        "Fly": spawner(G + "Weather/Firefly.png", frames=(32, 32, 2), frame_anim=flicker(8),
                       rate=(5, 7), life=(1.4, 2.2), speed=(0.2, 0.6), pitch=(-20, 60), accel=0.15,
                       s0=(0.12, 0.18), s1=(0.08, 0.12), colors={0: "#f2ff9a", 100: "#b6ff4a"},
                       opacity=FADE_IN, spin=None, start_rot=False, emit=(0.3, 0.1, 0.6)),
        "Halo": spawner(G + "Basic/Glow.png", rate=(3, 4), life=(1.0, 1.6), speed=(0.1, 0.3), pitch=(0, 60),
                        accel=0.1, s0=(0.22, 0.3), s1=(0.12, 0.18), colors={0: "#c9ff5c"},
                        opacity={0: 0.0, 20: 0.35, 100: 0.0}, spin=None, emit=(0.3, 0.1, 0.6)),
    },
    "Flames": {
        # like the game's torch: eroding flame tongues going yellow -> orange -> red, a white-hot core, embers
        "Flame": spawner(G + "Fire/Fire_Erosion32.png", frames=(32, 32, 4), rate=(12, 16), life=(0.35, 0.6),
                         speed=(0.2, 0.5), pitch=(60, 90), accel=1.5, blend="Erosion", s0=(0.2, 0.28),
                         s1=(0.34, 0.44), colors={0: "#ffff00", 45: "#ffc626", 60: "#ff9328", 100: "#b61f1f"},
                         opacity={0: 1.0, 100: 0.0}, spin=(-40, 40), start_rot=False),
        "Core": spawner(G + "Fire/Fire_Center_Erosion32.png", frames=(32, 32, 4), rate=(8, 10), life=(0.25, 0.4),
                        speed=(0.1, 0.3), pitch=(70, 90), accel=1.0, blend="Erosion", s0=(0.14, 0.2),
                        s1=(0.2, 0.26), colors={0: "#ffffff", 45: "#ffffff", 70: "#ffc626"},
                        opacity={0: 1.0, 100: 0.0}, spin=None, start_rot=False),
        "Ember": spawner(G + "Fire/Ember.png", rate=(5, 7), life=(0.6, 1.0), speed=(0.4, 1.0), pitch=(30, 90),
                         accel=0.8, s0=(0.06, 0.1), s1=(0.02, 0.03), colors={0: "#ffb347", 100: "#ff4a12"}),
    },
    "Water": {
        "Drops": spawner(G + "Rnd/Drops3.png", frames=(64, 64, 4), rate=(10, 14), life=(0.4, 0.7),
                         speed=(1.2, 2.2), pitch=(50, 85), accel=-9.0, blend="BlendLinear", light=1.0,
                         s0=(0.12, 0.2), s1=(0.07, 0.1), opacity={0: 1.0, 80: 0.9, 100: 0.0}),
        "Splash": spawner(G + "Rnd/Water_Splash_Small2.png", rate=(2, 3), life=(0.3, 0.5), speed=(0.0, 0.1),
                          pitch=(0, 0), blend="BlendLinear", light=1.0, s0=(0.2, 0.3), s1=(0.45, 0.6),
                          opacity={0: 0.9, 100: 0.0}, emit=(0.1, 0.0, 0.1)),
    },
    "Aurora": {
        "Veil": spawner(G + "Weather/Aurora.png", rate=(4, 5), life=(1.2, 1.8), speed=(0.05, 0.15), pitch=(60, 90),
                        accel=0.3, s0=(0.12, 0.18), s0y=(0.35, 0.5), s1=(0.14, 0.2), s1y=(0.45, 0.6), ratio="None",
                        colors={0: "#3dffa8", 50: "#3ad5ff", 100: "#b05cff"},
                        opacity={0: 0.0, 25: 0.55, 70: 0.4, 100: 0.0}, spin=None, start_rot=False,
                        emit=(0.25, 0.2, 0.6)),
        "Motes": spawner(G + "Basic/Star3.png", rate=(6, 8), life=(0.8, 1.2), speed=(0.1, 0.3), accel=0.3,
                         s0=(0.08, 0.12), s1=(0.02, 0.04), colors={0: "#9dffd4", 100: "#b78cff"}),
    },
    "Leaves": {
        "Orange": spawner(G + "Nature/Leave_GS.png", rate=(2, 3), life=(1.0, 1.6), speed=(0.3, 0.8), pitch=(0, 60),
                          accel=-1.2, blend="BlendLinear", light=1.0, s0=(0.12, 0.18), s1=(0.1, 0.14),
                          colors={0: "#e8a33a"}, opacity={0: 1.0, 80: 1.0, 100: 0.0}, spin=(360, 720)),
        "Red": spawner(G + "Nature/Leave_GS.png", rate=(2, 3), life=(1.0, 1.6), speed=(0.3, 0.8), pitch=(0, 60),
                       accel=-1.2, blend="BlendLinear", light=1.0, s0=(0.12, 0.18), s1=(0.1, 0.14),
                       colors={0: "#cf4a24"}, opacity={0: 1.0, 80: 1.0, 100: 0.0}, spin=(-720, -360)),
        "Yellow": spawner(G + "Nature/Leave_GS.png", rate=(1.5, 2), life=(1.0, 1.6), speed=(0.3, 0.8), pitch=(0, 60),
                          accel=-1.2, blend="BlendLinear", light=1.0, s0=(0.12, 0.18), s1=(0.1, 0.14),
                          colors={0: "#f0cf4a"}, opacity={0: 1.0, 80: 1.0, 100: 0.0}, spin=(360, 720)),
    },
    "Lightning": {
        "Bolt": spawner(G + "Shapes/Lightning.png", frames=(64, 128, 3), rate=(9, 12), maxc=8, life=(0.12, 0.25),
                        speed=(0, 0), pitch=(0, 0), s0=(0.25, 0.35), s0y=(0.5, 0.7), s1=(0.25, 0.35), s1y=(0.5, 0.7),
                        ratio="None", colors={0: "#d6f6ff", 100: "#6fc8ff"}, opacity={0: 1.0, 60: 1.0, 100: 0.0},
                        spin=None, start_rot=False, emit=(0.3, 0.2, 0.6)),
        "Spark": spawner(G + "Basic/Star3.png", rate=(10, 12), life=(0.2, 0.4), speed=(1.5, 3.0), pitch=(-30, 60),
                         accel=-4.0, s0=(0.1, 0.16), s1=(0.01, 0.02), colors={0: "#f2fdff", 100: "#59b7ff"}),
    },
    "Bubbles": {
        "Big": spawner(G + "Shapes/Bubble.png", rate=(3, 4), life=(1.0, 1.6), speed=(0.2, 0.5), pitch=(40, 90),
                       accel=0.6, blend="BlendLinear", light=0.5, s0=(0.12, 0.18), s1=(0.16, 0.22),
                       opacity=POP, spin=None),
        "Small": spawner(G + "Shapes/Bubble.png", rate=(4, 5), life=(0.8, 1.2), speed=(0.3, 0.7), pitch=(40, 90),
                         accel=0.8, blend="BlendLinear", light=0.5, s0=(0.06, 0.09), s1=(0.08, 0.11),
                         opacity=POP, spin=None),
    },
    "Blossom": {
        "Pink": spawner(G + "Nature/Petal_GS.png", frames=(32, 32, 4), rate=(4, 5), life=(1.2, 1.8),
                        speed=(0.3, 0.7), pitch=(0, 60), accel=-0.8, blend="BlendLinear", light=1.0,
                        s0=(0.18, 0.24), s1=(0.15, 0.2), colors={0: "#ffc4dd"},
                        opacity={0: 1.0, 80: 1.0, 100: 0.0}, spin=(360, 720)),
        "Deep": spawner(G + "Nature/Petal_GS.png", frames=(32, 32, 4), rate=(2, 3), life=(1.2, 1.8),
                        speed=(0.3, 0.7), pitch=(0, 60), accel=-0.8, blend="BlendLinear", light=1.0,
                        s0=(0.18, 0.24), s1=(0.15, 0.2), colors={0: "#ff8fbf"},
                        opacity={0: 1.0, 80: 1.0, 100: 0.0}, spin=(-720, -360)),
    },
    "Frost": {
        "Shard": spawner(G + "Ice/Icepart.png", frames=(32, 32, 4), rate=(8, 10), life=(0.5, 0.8),
                         speed=(0.8, 1.6), pitch=(20, 70), accel=-6.0, blend="BlendLinear", light=0.3,
                         s0=(0.18, 0.26), s1=(0.12, 0.16), colors={0: "#f4fcff"},
                         opacity={0: 1.0, 80: 0.9, 100: 0.0}, spin=(180, 540)),
        "Glint": spawner(G + "Basic/Star3.png", rate=(5, 6), life=(0.4, 0.7), speed=(0.1, 0.3), accel=0.1,
                         s0=(0.14, 0.2), s1=(0.02, 0.04), colors={0: "#ffffff", 100: "#8fdcff"}),
    },
    "Slime": {
        "Goo": spawner(P + "SoftCircle.png", rate=(8, 10), life=(0.4, 0.7), speed=(0.6, 1.2),
                       pitch=(40, 80), accel=-8.0, blend="BlendLinear", light=0.6, s0=(0.08, 0.13),
                       s1=(0.05, 0.08), colors={0: "#8cff3a", 100: "#3fb510"},
                       opacity={0: 1.0, 85: 1.0, 100: 0.0}),
        "Pop": spawner(G + "Shapes/Effect_Poison_Bubble.png", frames=(32, 32, 8),
                       frame_anim={0: 0, 15: 1, 30: 2, 45: 3, 60: 4, 75: 5, 88: 6, 100: 7},
                       rate=(3, 4), life=(0.5, 0.8), speed=(0.1, 0.3), pitch=(60, 90), accel=0.5,
                       blend="BlendLinear", light=0.6, s0=(0.26, 0.34), s1=(0.26, 0.34),
                       opacity={0: 1.0, 100: 1.0}, spin=None, start_rot=False),
    },
    "Void": {
        "Wave": spawner(G + "Shapes/Spark_Wave_Purple.png", rate=(6, 8), life=(0.6, 1.0), speed=(0.1, 0.4),
                        pitch=(30, 90), accel=0.8, s0=(0.18, 0.26), s1=(0.04, 0.08)),
        "Smoke": spawner(G + "Basic/Glow.png", rate=(5, 6), life=(0.6, 1.0), speed=(0.05, 0.2), pitch=(30, 90),
                         accel=0.4, blend="BlendLinear", s0=(0.2, 0.26), s1=(0.32, 0.4), colors={0: "#3a0f72"},
                         opacity={0: 0.0, 20: 0.6, 100: 0.0}, spin=None),
    },
    "Confetti": {
        c: spawner(P + "Confetti.png", rate=(3, 4), life=(0.9, 1.4), speed=(1.0, 1.8), pitch=(40, 85), accel=-3.0,
                   blend="BlendLinear", light=0.6, s0=(0.07, 0.09), s1=(0.07, 0.09), colors={0: col},
                   opacity={0: 1.0, 85: 1.0, 100: 0.0}, spin=(540, 1080))
        for c, col in (("Red", "#ff4d6d"), ("Yellow", "#ffd23f"), ("Blue", "#3ec1ff"), ("Green", "#5cff7a"))
    },
    "Hearts": {
        "Heart": spawner(G + "Shapes/Hearts.png", rate=(3, 4), life=(0.8, 1.2), speed=(0.2, 0.4), pitch=(70, 90),
                         accel=0.6, blend="BlendLinear", s0=(0.1, 0.16), s1=(0.04, 0.06),
                         colors={0: "#ff7aa2", 100: "#ff2f5f"}, opacity={0: 1.0, 70: 1.0, 100: 0.0},
                         spin=(-20, 20), start_rot=False),
        "Glow": spawner(G + "Basic/Glow.png", rate=(3, 4), life=(0.6, 1.0), speed=(0.1, 0.3), accel=0.3,
                        s0=(0.16, 0.22), s1=(0.04, 0.08), colors={0: "#ff9cc0"},
                        opacity={0: 0.5, 100: 0.0}, spin=None),
    },
    "Rainbow": {
        "Band": spawner(P + "SoftCircle.png", rate=(14, 18), life=(0.8, 1.1), speed=(0.05, 0.2), accel=0.0,
                        blend="BlendLinear", s0=(0.14, 0.18), s1=(0.1, 0.12),
                        colors={0: "#ff3b3b", 17: "#ff9a2e", 33: "#ffe53b", 50: "#43ff5a", 67: "#3bb4ff",
                                83: "#6b5bff", 100: "#c45bff"},
                        opacity={0: 1.0, 85: 0.9, 100: 0.0}, spin=None, emit=(0.08, 0.0, 0.2)),
        "Sparkle": spawner(P + "Star2.png", rate=(3, 4), life=(0.4, 0.7), speed=(0.1, 0.4), accel=0.2,
                           s0=(0.12, 0.18), s1=(0.02, 0.05), colors={0: "#ffffff"}),
    },
    "Butterflies": {
        c: spawner(G + "Weather/Butterfly.png", frames=(32, 32, 4),
                   frame_anim={k: (0 if (k // 8) % 2 == 0 else 2) for k in range(0, 101, 8)},
                   rate=(1.5, 2), life=(1.6, 2.4), speed=(0.4, 0.8), pitch=(10, 60), accel=0.2,
                   blend="BlendLinear", light=0.6, s0=(0.2, 0.26), s1=(0.18, 0.22), colors={0: col},
                   opacity=FADE_IN, spin=None, start_rot=False, emit=(0.3, 0.1, 0.5))
        for c, col in (("Pink", "#ff9de2"), ("Blue", "#7fd4ff"), ("Gold", "#ffd75e"))
    },
}


# 0.4.40 tuning after DEL's first look in game -------------------------------------------------

def scaled(sp, k):
    """A copy of a spawner with every particle size multiplied by k."""
    import copy
    sp = copy.deepcopy(sp)
    for frame in sp["Particle"]["Animation"].values():
        for axis in frame.get("Scale", {}).values():
            axis["Min"] = round(axis["Min"] * k, 3)
            axis["Max"] = round(axis["Max"] * k, 3)
    return sp


def retimed(sp, rate_k=1.0, life_k=1.0, accel=None):
    """A copy of a spawner that spawns rate_k times as often and lives life_k times as long."""
    import copy
    sp = copy.deepcopy(sp)
    for r, k in ((sp["SpawnRate"], rate_k), (sp["ParticleLifeSpan"], life_k)):
        r["Min"], r["Max"] = round(r["Min"] * k, 3), round(r["Max"] * k, 3)
    sp["MaxConcurrentParticles"] = int(sp["SpawnRate"]["Max"] * sp["ParticleLifeSpan"]["Max"] * 1.4) + 1
    if accel is not None:
        sp["Attractors"][0]["LinearAcceleration"]["Y"] = accel
    return sp


# 2x bigger: these read too small on a moving pogo
for name in ("Fireflies", "Flames", "Leaves", "Blossom", "Frost", "Slime", "Void", "Hearts", "Rainbow"):
    TRAILS[name] = {k: scaled(v, 2.0) for k, v in TRAILS[name].items()}
# confetti: 2x, plus a few 4x pieces mixed in
TRAILS["Confetti"] = {k: scaled(v, 2.0) for k, v in TRAILS["Confetti"].items()}
for c, col in (("BigPink", "#ff6ad5"), ("BigOrange", "#ff9f1c")):
    big = scaled(TRAILS["Confetti"]["Red"], 2.0)   # 4x the old size
    big["Particle"]["Animation"]["0"]["Color"] = col
    TRAILS["Confetti"][c] = retimed(big, rate_k=0.4)
# bubbles: keep the big and small, sprinkle in a few 2x-big ones
TRAILS["Bubbles"]["Huge"] = retimed(scaled(TRAILS["Bubbles"]["Big"], 2.0), rate_k=0.35)
# butterflies: twice as many, living 3x as long (and drifting up less, so they stay near you)
TRAILS["Butterflies"] = {k: retimed(v, rate_k=2.0, life_k=3.0, accel=0.05) for k, v in TRAILS["Butterflies"].items()}


def write_confetti():
    """Our own confetti piece: a small white strip (tinted per spawner), with a lighter edge."""
    from PIL import Image
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(2, 14):
        for y in range(5, 11):
            v = 255 if y == 5 else 230 if y < 10 else 200
            im.putpixel((x, y), (v, v, v, 255))
    im.save(TEX_OUT + "Confetti.png")


def main():
    write_confetti()
    for name, spawners in TRAILS.items():
        ids = []
        for suffix, sp in spawners.items():
            sid = f"PogoJump_Trail_{name}_{suffix}"
            ids.append(sid)
            with open(OUT + sid + ".particlespawner", "w", newline="\n") as f:
                json.dump(sp, f, indent=2)
                f.write("\n")
        system = {"Spawners": [{"SpawnerId": s} for s in ids], "LifeSpan": 0, "CullDistance": 40}
        with open(OUT + f"PogoJump_Trail_{name}.particlesystem", "w", newline="\n") as f:
            json.dump(system, f, indent=2)
            f.write("\n")
    print(f"wrote {len(TRAILS)} trail systems")


if __name__ == "__main__":
    main()
