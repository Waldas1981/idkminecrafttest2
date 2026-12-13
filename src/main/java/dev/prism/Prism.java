package dev.prism;

import static com.mojang.blaze3d.platform.InputConstants.*;

import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLKeyboard;

public final class Prism implements ClientModInitializer {

    private static Prism activeClient;
    private KeyMapping left, right;
    private final Profile profile = new Profile(Path.of("config", "prism.properties"));
    private final Runner runner = new Runner(profile);

    public void onInitializeClient() {
        var group = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("prism", "controls"));
        left = key("left", KEY_LBRACKET, group);
        right = key("right", KEY_RBRACKET, group);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("prism", "status"), new Hud());
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        activeClient = this;
    }

    static Prism active() {
        return activeClient;
    }

    Profile profile() {
        return profile;
    }

    Runner runner() {
        return runner;
    }

    private KeyMapping key(String name, int code, KeyMapping.Category group) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.prism." + name, code, group));
    }

    static void notify(Minecraft mc, String text) {
        mc.gui.hud.setOverlayMessage(Component.literal("Prism  /  " + text), false);
    }

    // Called on the client input thread, before the next vanilla input update or runner tick.
    public static boolean emergencyStop(Minecraft mc) {
        Prism client = activeClient;
        if (client == null || mc.player == null) return false;
        Profile p = client.profile;
        if (!p.auto && !p.walk && !p.combo && p.enabled.isEmpty()) return false;
        p.allOff();
        client.runner.shutdown(mc);
        if (mc.gui.screen() instanceof Panel panel) panel.onClose();
        notify(mc, p.save() ? "All off" : "All off - settings not saved");
        return true;
    }

    private void tick(Minecraft mc) {
        try {
            gate(mc);
        } catch (RuntimeException e) {
            // Never let a bad frame take the client down.
            System.err.println("Prism: recovered from an input tick failure");
            e.printStackTrace();
            try {
                runner.shutdown(mc);
            } catch (RuntimeException ignored) {}
        }
    }

    private void gate(Minecraft mc) {
        boolean menu = left.consumeClick() | right.consumeClick();
        if (
            mc.player == null ||
            mc.level == null ||
            mc.gameMode == null ||
            !mc.player.isAlive() ||
            mc.player.isSpectator() ||
            SDLKeyboard.SDL_GetKeyboardFocus() == 0
        ) {
            runner.pause(mc);
            return;
        }
        if (mc.gui.screen() != null) {
            runner.pause(mc);
            return;
        }
        if (menu) {
            runner.pause(mc);
            mc.gui.setScreen(new Panel(profile, Bindings.scan(mc.options), runner));
        } else runner.tick(mc);
    }
}
