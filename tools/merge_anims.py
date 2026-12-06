"""Combine DEL's player and pogo clips into single blockyanims for the ride (player + attachment bones).

Clips made (all 60 fps):
  Pogo_Ride_Default  : player default pose (loop) - used for idle / jump / fall while riding
  Pogo_Ride_Crouch   : player down pose + pogo down pose (loop) - crouch (brake)
  Pogo_Ride_Land     : default -> down (hold)                      - played on landing
  Pogo_Ride_Launch   : down -> up -> settle to default (hold)       - played on every launch
  Pogo_Ride_Stop     : down -> default -> idle pose (hold)          - played when the pogo comes to rest
  Pogo_Ride_Idle     : idle pose, one foot on the ground (loop)     - v2: standing still at rest
  Pogo_Ride_StopCrouch: down -> crouch idle (hold)                  - v4: stopping while holding crouch (pogo stays down)
  Pogo_Ride_IdleCrouch: crouch idle pose (loop)                     - v4: holding crouch at rest (pogo down)

Usage: python3 merge_anims.py <DEL "Animations" folder> <output folder>
"""
import json, os, sys, copy

src, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
P = os.path.join(src, 'Player Animations')
G = os.path.join(src, 'Pogo Animations')
PROPS = ['position', 'orientation', 'shapeStretch', 'shapeVisible', 'shapeUvOffset']

def load(folder, name):
    return json.load(open(os.path.join(folder, name)))

def animated(anim):
    """Only nodes with at least one keyframe in any track."""
    return {n: t for n, t in anim['nodeAnimations'].items() if any(t.get(p) for p in PROPS)}

def concat(parts):
    """parts: [(anim, start_frame)] -> nodeAnimations with keys shifted and joined."""
    nodes = {}
    for anim, start in parts:
        for node, tracks in animated(anim).items():
            dst = nodes.setdefault(node, {p: [] for p in PROPS})
            for p in PROPS:
                for k in tracks.get(p) or []:
                    k = copy.deepcopy(k); k['time'] = k['time'] + start
                    dst[p] = [x for x in dst[p] if x['time'] != k['time']] + [k]
    for t in nodes.values():
        for p in PROPS: t[p].sort(key=lambda k: k['time'])
    return nodes

def combine(player_parts, pogo_parts, duration, hold, extra=None):
    nodes = concat(player_parts)
    pogo = concat(pogo_parts)
    nodes.update(pogo)                 # pogo files own the pogo bones
    if extra:
        for node, tracks in extra.items():
            dst = nodes.setdefault(node, {p: [] for p in PROPS})
            for p in PROPS:
                for k in tracks.get(p) or []:
                    dst[p] = [x for x in dst[p] if x['time'] != k['time']] + [k]
                dst[p].sort(key=lambda k: k['time'])
    return {'formatVersion': 1, 'duration': duration, 'holdLastKeyframe': hold, 'nodeAnimations': nodes}

def pose_at(anim, frame):
    """First keyframe of every animated track of a static pose, re-timed to `frame`."""
    res = {}
    for node, tracks in animated(anim).items():
        res[node] = {}
        for p in PROPS:
            ks = tracks.get(p) or []
            if ks:
                k = copy.deepcopy(ks[0]); k['time'] = frame; res[node][p] = [k]
    return res

def save(name, anim):
    with open(os.path.join(out, name + '.blockyanim'), 'w') as f:
        json.dump(anim, f, indent=2)
    print(name, anim['duration'], 'frames,', len(anim['nodeAnimations']), 'nodes')

save('Pogo_Ride_Default', combine([(load(P, 'PlayerPogoDefaultPose.blockyanim'), 0)], [], 120, False))
save('Pogo_Ride_Crouch', combine([(load(P, 'PlayerPogoDownPose.blockyanim'), 0)],
                                 [(load(G, 'Pogo_Stick_Bounce_Down.blockyanim'), 0)], 120, False))
save('Pogo_Ride_Land', combine([(load(P, 'Player_Pogo_Stick_Land.blockyanim'), 0)],
                               [(load(G, 'Pogo_Stick_Land.blockyanim'), 0)], 6, True))
pl, ps = load(P, 'Player_Pogo_Stick_Launch.blockyanim'), load(P, 'Player_Pogo_Stick_Settle.blockyanim')
gl, gs = load(G, 'Pogo_Stick_Launch.blockyanim'), load(G, 'Pogo_Stick_Settle.blockyanim')
save('Pogo_Ride_Launch', combine([(pl, 0), (ps, pl['duration'])], [(gl, 0), (gs, gl['duration'])],
                                 max(pl['duration'] + ps['duration'], gl['duration'] + gs['duration']), True))
psoft, pidle = load(P, 'Player_Pogo_Stick_SoftStop.blockyanim'), load(P, 'PlayerPogoDefaultToIdle.blockyanim')
gsoft, gidle = load(G, 'Pogo_Stick_SoftStop.blockyanim'), load(G, 'Pogo_Stick_Idle.blockyanim')
end = psoft['duration'] + pidle['duration']
save('Pogo_Ride_Stop', combine([(psoft, 0), (pidle, psoft['duration'])], [(gsoft, 0)], end, True,
                               extra=pose_at(gidle, end)))

# v2: resting pose. Mapped to the "Idle" movement animation so the rider keeps one foot
# on the ground after Pogo_Ride_Stop ends, instead of popping back to the default pose.
gidle_pose = pose_at(load(G, 'Pogo_Stick_Idle.blockyanim'), 0)
save('Pogo_Ride_Idle', combine([(load(P, 'PlayerPogoIdlePose.blockyanim'), 0)], [], 120, False,
                               extra=gidle_pose))

# v3: DEL's crouch-at-rest clips.
#   Player_Pogo_Crouch_Idle       : bounce-down pose -> crouch idle (20 frames, hold)
#   Player_Pogo_Crouch_Idle_Pose  : crouch idle, one foot on the ground (static)
gdown = load(G, 'Pogo_Stick_Bounce_Down.blockyanim')
crouch_idle = load(P, 'Player_Pogo_Crouch_Idle.blockyanim')
crouch_pose = load(P, 'Player_Pogo_Crouch_Idle_Pose.blockyanim')
t_end = crouch_idle['duration']
# v4: the pogo stays compressed (bounce-down pose) for the whole crouch, matching how the
# rider's crouch poses were animated. v3 eased it back up to idle height by mistake.
gdown_pose = pose_at(gdown, 0)
gdown_hold = {}
for frame in (0, t_end):
    for node, tracks in pose_at(gdown, frame).items():
        dst = gdown_hold.setdefault(node, {})
        for prop, keys in tracks.items():
            dst.setdefault(prop, []).extend(keys)
save('Pogo_Ride_StopCrouch', combine([(crouch_idle, 0)], [], t_end, True, extra=gdown_hold))
save('Pogo_Ride_IdleCrouch', combine([(crouch_pose, 0)], [], 120, False, extra=gdown_pose))
