package dev.moxinatdel.pogojump;

import java.util.List;

/** A validated selection of the three independently selectable base-pogo colors. */
record PogoColors(String body, String handle, String light) {
    static final List<String> BODY = List.of("Black", "Blue", "Brown", "Charcoal", "Cream", "Green", "Grey", "Lime", "Orange", "Pink", "Purple", "Red", "Turquoise", "White", "Yellow");
    static final List<String> HANDLE = List.of("Blue", "Green", "Grey", "Orange", "Pink", "Purple", "Red", "Yellow");
    static final List<String> LIGHT = List.of("Amber", "Blue", "Green", "Purple", "Red");
    /** 0.4.43: the Light swatches on the Customize tab: the five lamp colours, then White, which only
     *  changes the light the pogo gives off (the lamp on the texture keeps the last colour you picked). */
    static final String WHITE_LIGHT = "White";
    static final List<String> LIGHT_SWATCHES = List.of("Amber", "Blue", "Green", "Purple", "Red", WHITE_LIGHT);
    static final PogoColors DEFAULT_PREVIEW = new PogoColors("Red", "Grey", "Amber");
    private static final String PREFIX = "custom_";

    PogoColors {
        if (!BODY.contains(body) || !HANDLE.contains(handle) || !LIGHT.contains(light))
            throw new IllegalArgumentException("Invalid pogo colors");
    }

    static PogoColors parse(String key) {
        if (key == null || key.isBlank()) return null;
        String[] parts = key.split("_", -1);
        if (parts.length != 3 || !BODY.contains(parts[0]) || !HANDLE.contains(parts[1])
            || !LIGHT.contains(parts[2])) return null;
        return new PogoColors(parts[0], parts[1], parts[2]);
    }

    String key() { return body + "_" + handle + "_" + light; }

    PogoColors withColor(String part, String value) {
        return switch (part) {
            case "Body" -> BODY.contains(value) ? new PogoColors(value, handle, light) : this;
            case "Handle" -> HANDLE.contains(value) ? new PogoColors(body, value, light) : this;
            case "Light" -> LIGHT.contains(value) ? new PogoColors(body, handle, value) : this;
            default -> this;
        };
    }

    PogoSkinRegistry.Skin appearance() {
        return new PogoSkinRegistry.Skin(PREFIX + key(), "Custom Colors",
            "Items/PogoJump/Basic Colours/PogoStickTexture_" + key() + ".png", 0);
    }

    static boolean isColorModel(String modelId) {
        String prefix = "PogoJump_Skin_Custom_";   // 0.4.50: capitalised
        return modelId != null && modelId.startsWith(prefix) && parse(modelId.substring(prefix.length())) != null;
    }
}
