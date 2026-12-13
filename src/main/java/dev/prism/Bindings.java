package dev.prism;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

/** Snapshot of the current Controls settings. Never edit the player's bindings. */
record Bindings(String use, String attack, String jump, String sneak, String sprint, String hotbar) {
    static Bindings scan(Options options) {
        var bar = new java.util.StringJoiner(" / ");
        for (var key : options.keyHotbarSlots) bar.add(label(key));
        return new Bindings(
            label(options.keyUse),
            label(options.keyAttack),
            label(options.keyJump),
            label(options.keyShift),
            label(options.keySprint),
            bar.toString()
        );
    }

    private static String label(KeyMapping key) {
        return key.getTranslatedKeyMessage().getString();
    }
}
