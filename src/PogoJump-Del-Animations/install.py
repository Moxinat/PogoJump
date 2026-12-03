#!/usr/bin/env python3
"""Install the original Del 0.2.7 models and animations into a PogoJump checkout.
Run: py install.py C:\\Users\\YOUR_NAME\\IdeaProjects\\PogoJump
No commits or pushes are performed. All source anchors are checked before writing.
"""
from pathlib import Path
import argparse, json, shutil

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('repo', nargs='?', default='.', help='PogoJump repository root')
args = parser.parse_args()
root = Path(args.repo).resolve()
package = Path(__file__).resolve().parent
java = root / 'src/main/java/dev/moxinat/pogojump'
resources = root / 'src/main/resources'
changes = {}

def read(path):
    return path.read_text(encoding='utf-8')

def replace(text, old, new):
    count = text.count(old)
    if count != 1:
        raise SystemExit(f'Expected exactly one source anchor, found {count}: {old[:120]!r}. No changes written.')
    return text.replace(old, new, 1)

p = java / 'PogoAttachmentTest.java'
s = read(p)
s = replace(s, 'import com.hypixel.hytale.protocol.InteractionType;', '''import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.server.core.entity.AnimationUtils;''')
s = replace(s, 'private static final double FOOT_OFFSET = 0.9;', 'private static final double FOOT_OFFSET = 0.0;')
s = replace(s, 'private static final String ATTACHMENT_TEXTURE = "Items/PogoJump/PogoStickTexture_v2.png";', '''private static final String ATTACHMENT_TEXTURE = "Items/PogoJump/Textures/PogoStickTexture_CandyCane.png";
    private static final String RIDE_ANIMATIONS = "PogoJump";
    private static final long REST_ANIM_DELAY_NANOS = 700_000_000L;
    private static final long REST_CROUCH_ANIM_DELAY_NANOS = 330_000_000L;
    // Player-side animation state; never influences the jump series.
    private String rideAnimation;
    private long restAnimDueAt;''')
s = replace(s, '    private static void logReset(PogoAttachmentTest state, String reason) {', '''    private static void playRide(PogoAttachmentTest state, Ref<EntityStore> rider, String animation,
                                 ComponentAccessor<EntityStore> access) {
        state.rideAnimation = animation;
        try {
            AnimationUtils.playAnimation(rider, AnimationSlot.Action, RIDE_ANIMATIONS, animation, true, access);
        } catch (RuntimeException ex) {
            System.out.println("[PogoJump] animation " + animation + " failed: " + ex);
        }
    }

    private static void stopRideAnimation(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        try {
            AnimationUtils.stopAnimation(rider, AnimationSlot.Action, true, access);
        } catch (RuntimeException ex) {
            System.out.println("[PogoJump] animation cleanup failed: " + ex);
        }
    }

    /** Map the existing timing state onto Del's Action-slot animations. */
    private static void updateRideAnimation(PogoAttachmentTest state, PogoJumpTiming timing,
                                            InputTrace.Frame frame, Ref<EntityStore> rider,
                                            boolean launched, boolean landed, boolean resting,
                                            ComponentAccessor<EntityStore> access) {
        if (timing == null || frame == null || !frame.groundKnown()) return;
        long now = System.nanoTime();
        if (launched) {
            playRide(state, rider, "PogoLaunch", access);
            state.restAnimDueAt = 0L;
            return;
        }
        if (!frame.grounded()) {
            // External falls should not retain a looping ground idle Action.
            if (state.rideAnimation != null && (state.rideAnimation.startsWith("PogoRest")
                || state.rideAnimation.startsWith("PogoStop") || state.rideAnimation.equals("PogoLand"))) {
                stopRideAnimation(rider, access);
                state.rideAnimation = null;
                state.restAnimDueAt = 0L;
            }
            return;
        }
        boolean crouching = timing.isCrouching();
        if (resting) {
            if (landed || "PogoLaunch".equals(state.rideAnimation) || "PogoLand".equals(state.rideAnimation)) {
                playRide(state, rider, crouching ? "PogoStopCrouch" : "PogoStop", access);
                state.restAnimDueAt = now + (crouching ? REST_CROUCH_ANIM_DELAY_NANOS : REST_ANIM_DELAY_NANOS);
                return;
            }
            if (now < state.restAnimDueAt) return;
            String idle = crouching ? "PogoRestCrouch" : "PogoRest";
            if (!idle.equals(state.rideAnimation)) playRide(state, rider, idle, access);
        } else if (landed) {
            playRide(state, rider, "PogoLand", access);
        } else if (state.rideAnimation == null || state.rideAnimation.startsWith("PogoRest")) {
            String idle = crouching ? "PogoRestCrouch" : "PogoRest";
            if (!idle.equals(state.rideAnimation)) playRide(state, rider, idle, access);
        }
    }

    private static void logReset(PogoAttachmentTest state, String reason) {''')
s = replace(s, '''        if (player != null) {
            restoreController(state, rider, access, player);''', '''        if (player != null) {
            stopRideAnimation(rider, access);
            restoreController(state, rider, access, player);''')
s = replace(s, '''            boolean launchedThisTick = false;
            if (timing != null && frame != null) {''', '''            boolean launchedThisTick = false;
            boolean landedThisTick = false;
            if (timing != null && frame != null) {''')
s = replace(s, '''                    double before = timing.nextForce();
                    double launch = input.type() == null''', '''                    double before = timing.nextForce();
                    if (input.type() == null && input.onGround() && timing.isAirborne()) {
                        landedThisTick = true;
                    }
                    double launch = input.type() == null''')
s = replace(s, '''            boolean resting = timing != null && timing.isResting() && !launchedThisTick;
            updateWasdTilt''', '''            boolean resting = timing != null && timing.isResting() && !launchedThisTick;
            updateRideAnimation(state, timing, frame, self, launchedThisTick, landedThisTick, resting, commands);
            updateWasdTilt''')
changes[p] = s
p = java / 'PogoJumpTiming.java'
s = read(p)
s = replace(s, '    double nextForce() { return nextForce; }', '''    boolean isAirborne() { return groundKnown && !grounded; }
    boolean isCrouching() { return crouching; }

    double nextForce() { return nextForce; }''')
changes[p] = s
texture = 'Items/PogoJump/Textures/PogoStickTexture_CandyCane.png'
for rel in ['Server/Item/Items/PogoJump/PogoJump_InputController.json',
            'Server/Item/Items/PogoJump/PogoStick.json', 'Server/Models/PogoJump/PogoStick.json']:
    p = resources / rel
    d = json.loads(read(p))
    if d.get('Texture') != 'Items/PogoJump/PogoStickTexture_v2.png':
        raise SystemExit(f'Unexpected current texture in {rel}. No changes written.')
    d['Texture'] = texture
    if rel.endswith('PogoJump_InputController.json'):
        if d.get('PlayerAnimationsId') != 'Item':
            raise SystemExit('Unexpected controller animations. No changes written.')
        d['PlayerAnimationsId'] = 'PogoJump'
    changes[p] = json.dumps(d, indent=2, ensure_ascii=False) + '\n'

# Validate all input files before any write.
asset_dir = package / 'src/main/resources'
files = sorted(p for p in asset_dir.rglob('*') if p.is_file())
if len(files) != 16:
    raise SystemExit(f'Expected 16 original assets; found {len(files)}. No changes written.')
for p in files:
    if p.suffix != '.png':
        json.loads(read(p))
for p, value in changes.items():
    p.write_text(value, encoding='utf-8')
for p in files:
    dest = resources / p.relative_to(asset_dir)
    if p.resolve() != dest.resolve():
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(p, dest)
print(f'Installed {len(files)} original assets and changed {len(changes)} source/config files in {root}.')
print('Review with git diff and git status, then build/test before committing.')
