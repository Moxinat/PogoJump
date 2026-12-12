package dev.moxinatdel.pogojump;

import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAttachment;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinPart;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinPartTexture;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Build a self-contained ride model from the player's actual cosmetics.
 * PlayerSkinUpdate reconstructs a vanilla avatar on the client; it must not be
 * used to decorate the mounted model, which already carries all its cosmetics.
 */
final class PogoRideSkin {
    private record Selection(String id, String color, String variant) {
        static Selection parse(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String[] tokens = raw.split("\\.", -1);
            return new Selection(tokens[0], tokens.length > 1 ? tokens[1] : null,
                tokens.length > 2 && !tokens[2].isEmpty() ? tokens[2] : null);
        }
    }

    private record Appearance(String model, String texture, String gradient, String color) {
        ModelAttachment asAttachment() {
            return new ModelAttachment(model, texture, gradient, color, 1.0);
        }
    }

    private static Appearance resolve(PlayerSkinPart part, Selection selection) {
        String model = part.getModel();
        String texture = part.getGreyscaleTexture();
        Map<String, PlayerSkinPartTexture> textures = part.getTextures();
        if (part.getVariants() != null && !part.getVariants().isEmpty()) {
            PlayerSkinPart.Variant variant = part.getVariants().get(selection.variant());
            if (variant == null) throw new IllegalArgumentException("Unknown cosmetic variant: " + selection.id());
            model = variant.getModel();
            texture = variant.getGreyscaleTexture();
            textures = variant.getTextures();
        }
        String gradient = part.getGradientSet();
        String color = selection.color();
        if (textures != null && color != null && textures.containsKey(color)) {
            texture = textures.get(color).getTexture();
            gradient = null;
            color = null;
        }
        if (model == null) throw new IllegalArgumentException("Missing cosmetic model: " + selection.id());
        return new Appearance(model, texture, gradient, gradient == null ? null : color);
    }

    private static PlayerSkinPart part(Map<String, PlayerSkinPart> parts, Selection selection) {
        PlayerSkinPart part = parts.get(selection.id());
        if (part == null) throw new IllegalArgumentException("Unknown cosmetic: " + selection.id());
        return part;
    }

    private static void add(List<ModelAttachment> list, Map<String, PlayerSkinPart> parts, String raw) {
        add(list, parts, Selection.parse(raw));
    }

    private static void add(List<ModelAttachment> list, Map<String, PlayerSkinPart> parts, Selection selection) {
        if (selection != null) list.add(resolve(part(parts, selection), selection).asAttachment());
    }

    static Model build(Model original, PlayerSkin skin, UUID playerId, Box box, ModelAttachment pogo) {
        return build(original, skin, playerId, box, pogo, null);
    }

    /** 0.3.42: extra = the skin's trail particles (added to the player's own). */
    static Model build(Model original, PlayerSkin skin, UUID playerId, Box box, ModelAttachment pogo,
                       com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] extra) {
        return build(original, skin, playerId, box, pogo, extra, null);
    }

    /** 0.3.77: crown = the record holder's crown attachment (or null). */
    static Model build(Model original, PlayerSkin skin, UUID playerId, Box box, ModelAttachment pogo,
                       com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] extra, ModelAttachment crown) {
        var registry = CosmeticsModule.get().getRegistry();
        Selection body = Selection.parse(skin.bodyCharacteristic);
        if (body == null) throw new IllegalArgumentException("Missing body characteristic");
        Appearance base = resolve(part(registry.getBodyCharacteristics(), body), body);
        List<ModelAttachment> attachments = new ArrayList<>();
        if (original.getAttachments() != null) {
            for (ModelAttachment existing : original.getAttachments()) attachments.add(existing);
        }

        add(attachments, registry.getFaces(), new Selection(skin.face, body.color(), null));
        add(attachments, registry.getEars(), new Selection(skin.ears, body.color(), null));
        add(attachments, registry.getMouths(), new Selection(skin.mouth, body.color(), null));
        add(attachments, registry.getEyes(), skin.eyes);
        add(attachments, registry.getEyebrows(), skin.eyebrows);
        add(attachments, registry.getFacialHairs(), skin.facialHair);
        add(attachments, registry.getSkinFeatures(), skin.skinFeature);
        add(attachments, registry.getUnderwear(), skin.underwear);
        add(attachments, registry.getPants(), skin.pants);
        add(attachments, registry.getOverpants(), skin.overpants);
        add(attachments, registry.getUndertops(), skin.undertop);
        add(attachments, registry.getOvertops(), skin.overtop);
        add(attachments, registry.getShoes(), skin.shoes);
        add(attachments, registry.getGloves(), skin.gloves);
        add(attachments, registry.getCapes(), skin.cape);
        add(attachments, registry.getFaceAccessories(), skin.faceAccessory);
        add(attachments, registry.getEarAccessories(), skin.earAccessory);

        Selection head = Selection.parse(skin.headAccessory);
        PlayerSkinPart headPart = head == null ? null : part(registry.getHeadAccessories(), head);
        if (headPart != null) attachments.add(resolve(headPart, head).asAttachment());
        Selection hair = Selection.parse(skin.haircut);
        if (hair != null && (headPart == null ||
            headPart.getHeadAccessoryType() != PlayerSkinPart.HeadAccessoryType.FullyCovering)) {
            PlayerSkinPart hairPart = part(registry.getHaircuts(), hair);
            if (headPart != null &&
                headPart.getHeadAccessoryType() == PlayerSkinPart.HeadAccessoryType.HalfCovering &&
                hairPart.doesRequireGenericHaircut() && hairPart.getHairType() != null) {
                PlayerSkinPart generic = registry.getHaircuts().get("Generic" + hairPart.getHairType());
                if (generic != null) hairPart = generic;
            }
            attachments.add(resolve(hairPart, hair).asAttachment());
        }
        attachments.add(pogo);
        if (crown != null) attachments.add(crown);

        // A unique runtime model identity avoids selecting the special vanilla Player rendering path.
        return new Model("PogoJump_Ride_" + playerId, original.getScale(), original.getRandomAttachmentIds(),
            attachments.toArray(ModelAttachment[]::new), box,
            base.model(),
            base.texture(),
            base.gradient(), base.color(), original.getEyeHeight(), original.getCrouchOffset(),
            original.getSittingOffset(), original.getSleepingOffset(), rideAnimations(original.getAnimationSetMap()),
            rideCamera(original.getCamera()), original.getLight(), withTrail(original.getParticles(), extra), original.getTrails(),
            original.getBlockCollisionEffects(),
            original.getPhysicsValues(), original.getDetailBoxes(), original.getPhobia(),
            original.getPhobiaModelAssetId());
    }

    /** 0.3.11: while riding, looking up/down only turns the head (not the shoulders/chest), so the
     *  hands stay on the handlebars. (0.4.15: the first-person offset and its test logging are gone.) */
    static com.hypixel.hytale.server.core.asset.type.model.config.camera.CameraSettings rideCamera(
            com.hypixel.hytale.server.core.asset.type.model.config.camera.CameraSettings original) {
        if (original == null || original.getPitch() == null) return original;
        try {
            var pitch = original.getPitch();
            var headOnly = new com.hypixel.hytale.server.core.asset.type.model.config.camera.CameraAxis(
                pitch.getAngleRange(), new com.hypixel.hytale.protocol.CameraNode[] {
                    com.hypixel.hytale.protocol.CameraNode.Head });
            return new com.hypixel.hytale.server.core.asset.type.model.config.camera.CameraSettings(
                original.getPositionOffset() == null ? new org.joml.Vector3f() : new org.joml.Vector3f(original.getPositionOffset()),
                original.getYaw(), headOnly);
        } catch (RuntimeException e) {
            return original;
        }
    }

    /** 0.3.18: the Status / ServerAction / Face animation slots only play animations from the
     *  model's own animation sets (the server checks and silently skips anything else - that's why
     *  the 0.3.13/0.3.15 lean tests showed nothing). Add the lean test clips to the ride model. */
    static java.util.Map<String, com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet> rideAnimations(
            java.util.Map<String, com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet> original) {
        var map = new java.util.HashMap<String, com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet>();
        if (original != null) map.putAll(original);
        for (String name : PogoRide.LEAN_POSES) {
            var clip = new com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.Animation(
                name, "Characters/Animations/PogoJump/Lean/" + name + ".blockyanim",
                1.0f, 0.15f, true, 1.0f, new int[0], null);
            map.put(name, new com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet(
                new com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.Animation[] { clip },
                com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet.DEFAULT_NEXT_ANIMATION_DELAY));
        }
        // 0.3.22: the full lean grid (5 degree steps up to 40 degrees) for the ServerAction slot.
        for (String name : PogoRide.leanGrid()) {
            if (name.equals(PogoRide.LEAN_NONE)) continue;
            var clip = new com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.Animation(
                name, "Characters/Animations/PogoJump/Lean/Grid/" + name + ".blockyanim",
                1.0f, 0.12f, true, 1.0f, new int[0], null);
            map.put(name, new com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet(
                new com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.Animation[] { clip },
                com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.AnimationSet.DEFAULT_NEXT_ANIMATION_DELAY));
        }
        return map;
    }

    private static com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] withTrail(
            com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] base,
            com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] extra) {
        if (extra == null || extra.length == 0) return base;
        if (base == null || base.length == 0) return extra.clone();
        var all = java.util.Arrays.copyOf(base, base.length + extra.length);
        System.arraycopy(extra, 0, all, base.length, extra.length);
        return all;
    }
}
