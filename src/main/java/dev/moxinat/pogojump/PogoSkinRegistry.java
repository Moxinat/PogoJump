package dev.moxinat.pogojump;

import java.util.List;
import java.util.Optional;

/** Central registry for score-based cosmetic unlocks. */
public final class PogoSkinRegistry {
    private static final String TEXTURE_DIRECTORY = "Items/PogoJump/Textures/";
    public static final String DEFAULT_SKIN_ID = "candy_cane";

    public record Skin(String id, String displayName, String texture, int requiredScore) {
        /** UI-only item variants reuse the gameplay model with their own texture. */
        public String previewItemId() {
            return DEFAULT_SKIN_ID.equals(id) ? "PogoStick" : "PogoJump_Preview_" + id;
        }

        public String propModelId() {
            return DEFAULT_SKIN_ID.equals(id) ? "PogoStick" : "PogoJump_Skin_" + id;
        }

        /** Geometry variants share the same animation bones as the base pogo. */
        public String rideModelPath() {
            return ("snowman".equals(id) || "gingerbread".equals(id))
                ? "Items/PogoJump/PogoStick_WithButtons_Attachment.blockymodel"
                : "Items/PogoJump/PogoStick_Attachment.blockymodel";
        }

        public boolean isUnlocked(int highScore) {
            return highScore >= requiredScore;
        }
    }

    // Edit the last argument to balance unlock requirements.
    private static final List<Skin> SKINS = List.of(
        skin(DEFAULT_SKIN_ID, "Candy Cane", "PogoStickTexture_CandyCane.png", 0),
        skin("gingerbread", "Gingerbread", "PogoStickTexture_GingerBread.png", 50),
        skin("red_green_amber", "Red Green Amber", "PogoStickTexture_Red_Green_Amber.png", 150),
        skin("snowman", "Snowman", "PogoStickTexture_Snowman.png", 300)
    );

    private PogoSkinRegistry() {}

    private static Skin skin(String id, String name, String file, int requiredScore) {
        return new Skin(id, name, TEXTURE_DIRECTORY + file, requiredScore);
    }

    public static List<Skin> getAll() {
        return SKINS;
    }

    public static Optional<Skin> get(String id) {
        return SKINS.stream().filter(skin -> skin.id().equals(id)).findFirst();
    }

    public static boolean isPogoModel(String modelId) {
        return PogoColors.isColorModel(modelId) || SKINS.stream().anyMatch(skin -> skin.propModelId().equals(modelId));
    }

    public static Skin getDefault() {
        return get(DEFAULT_SKIN_ID).orElseThrow();
    }

    public static boolean isUnlocked(String id, int highScore) {
        return get(id).map(skin -> skin.isUnlocked(highScore)).orElse(false);
    }

    public static List<Skin> getUnlocked(int highScore) {
        return SKINS.stream().filter(skin -> skin.isUnlocked(highScore)).toList();
    }

    /** Resolve a stored selection safely if its ID or unlock requirement changed. */
    public static Skin resolveSelection(String id, int highScore) {
        return get(id).filter(skin -> skin.isUnlocked(highScore)).orElseGet(PogoSkinRegistry::getDefault);
    }
}
