package dev.prism;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

/** Snapshot of the current Controls settings. Never edit the player's bindings. */
record Bindings(String lock, String use, String attack, String hotbar, String conflict) {
    static Bindings scan(Options options, KeyMapping target) {
        var bar = new java.util.StringJoiner(" / ");
        for (var key : options.keyHotbarSlots) bar.add(label(key));
        return new Bindings(
            label(target),
            label(options.keyUse),
            label(options.keyAttack),
            bar.toString(),
            conflict(options, target)
        );
    }

    static String conflict(Options options, KeyMapping target) {
        var bound = KeyMappingHelper.getBoundKeyOf(target);
        for (var key : options.keyMappings) {
            if (key != target && bound.equals(KeyMappingHelper.getBoundKeyOf(key))) {
                return "Lock key conflict: " + key.getName();
            }
        }
        return null;
    }

    private static String label(KeyMapping key) {
        return key.getTranslatedKeyMessage().getString();
    }
}
