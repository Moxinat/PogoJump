"""0.3.25: lean + flip + side-flip pose grid for the ServerAction slot (v2 + side flips).

- Lean: 10 degree steps, up to 90 degrees in every direction (radius 95 so the diagonals are in).
- Flips: forward/back the whole way round (-170 .. 180), with up to 40 degrees of side lean.
- Side flips (0.3.25): left/right the whole way round, with up to 40 degrees forward/back lean.
Names: PogoLean_F<f>_L<l> ('n' = minus), must match PogoRide.leanName()/inGrid().

Pivot: small leans turn about the ground contact point (like 0.3.22). From 40 to 90 degrees the
pivot slides up to the middle of rider + pogo (FLIP_PIVOT_Y), so flips spin about the middle
instead of swinging the rider around the feet.
Model space: +Y up, face toward +Z, left = +X. Forward = +X rotation, left = -Z rotation.
"""
import json
import math
import os
import shutil

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources')
OUT = os.path.join(ROOT, 'Common', 'Characters', 'Animations', 'PogoJump', 'Lean', 'Grid')
STEP, LEAN_MAX, FLIP_SIDE = 10, 90, 40
RADIUS = LEAN_MAX + STEP / 2.0
FLIP_PIVOT_Y = 56.0


def in_grid(f, l):
    if f == 0 and l == 0:
        return False
    if abs(f) <= LEAN_MAX and abs(l) <= LEAN_MAX:
        return math.hypot(f, l) <= RADIUS
    if abs(f) > LEAN_MAX:
        return -180 < f <= 180 and abs(l) <= FLIP_SIDE
    return -180 < l <= 180 and abs(f) <= FLIP_SIDE


def name(f, l):
    s = lambda v: ('n%d' % -v) if v < 0 else str(v)
    return 'PogoLean_F%s_L%s' % (s(f), s(l))


def qmul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz)


def axis_quat(axis, degrees):
    h = math.radians(degrees) / 2.0
    s = math.sin(h)
    return (axis[0] * s, axis[1] * s, axis[2] * s, math.cos(h))


def rotate(q, v):
    x, y, z, w = q
    p = (v[0], v[1], v[2], 0.0)
    conj = (-x, -y, -z, w)
    r = qmul(qmul(q, p), conj)
    return r[:3]


def pivot_height(f, l):
    m = min(180.0, math.hypot(f, l)) if (abs(f) <= LEAN_MAX and abs(l) <= LEAN_MAX) else 180.0
    t = max(0.0, min(1.0, (m - 40.0) / 50.0))
    t = t * t * (3 - 2 * t)   # smoothstep
    return FLIP_PIVOT_Y * t


def clip(f, l):
    q = qmul(axis_quat((1, 0, 0), f), axis_quat((0, 0, 1), -l))
    py = pivot_height(f, l)
    r = rotate(q, (0.0, py, 0.0))
    pos = {'x': round(0.0 - r[0], 3), 'y': round(py - r[1], 3), 'z': round(0.0 - r[2], 3)}
    return {
        'formatVersion': 1,
        'duration': 60,
        'holdLastKeyframe': True,
        'nodeAnimations': {
            'Origin': {
                'position': [{'time': 0, 'delta': pos, 'interpolationType': 'linear'}],
                'orientation': [{'time': 0, 'delta': {'x': round(q[0], 5), 'y': round(q[1], 5),
                                                      'z': round(q[2], 5), 'w': round(q[3], 5)},
                                 'interpolationType': 'linear'}],
                'shapeStretch': [], 'shapeVisible': [], 'shapeUvOffset': [],
            }
        },
    }


if os.path.isdir(OUT):
    shutil.rmtree(OUT)
os.makedirs(OUT)
count = 0
for f in range(-170, 181, STEP):
    for l in range(-170, 181, STEP):
        if in_grid(f, l):
            with open(os.path.join(OUT, name(f, l) + '.blockyanim'), 'w') as fh:
                json.dump(clip(f, l), fh, indent=2)
            count += 1
print('wrote', count, 'poses to', OUT)
