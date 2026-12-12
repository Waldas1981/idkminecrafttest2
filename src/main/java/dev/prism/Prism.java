package dev.prism;

import static com.mojang.blaze3d.platform.InputConstants.*;

import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLKeyboard;

public final class Prism implements ClientModInitializer {

    private KeyMapping left, right, run, next;
    private final Profile profile = new Profile(Path.of("config", "prism.properties"));
    private final RightHand rightHand = new RightHand();
    private final Runner runner = new Runner(profile);

    public void onInitializeClient() {
        var group = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("prism", "controls"));
        left = key("left", KEY_LBRACKET, group);
        right = key("right", KEY_RBRACKET, group);
        run = key("run", KEY_C, group);
        next = key("next", KEY_V, group);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private KeyMapping key(String name, int code, KeyMapping.Category group) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.prism." + name, code, group));
    }

    static void notify(Minecraft mc, String text) {
        mc.gui.hud.setOverlayMessage(Component.literal("Prism  /  " + text), false);
    }

    private void tick(Minecraft mc) {
        boolean menu = left.consumeClick() | right.consumeClick();
        boolean cycle = next.consumeClick();
        while (run.consumeClick()) {
            /* hold binding only */
        }
        if (
            mc.player == null ||
            mc.level == null ||
            mc.gameMode == null ||
            !mc.player.isAlive() ||
            mc.player.isSpectator() ||
            SDLKeyboard.SDL_GetKeyboardFocus() == 0
        ) {
            runner.reset();
            rightHand.clear();
            return;
        }
        if (rightHand.busy()) {
            rightHand.advance(mc);
            return;
        }
        if (mc.gui.screen() != null) {
            runner.reset();
            return;
        }
        if (menu) {
            rightHand.clear();
            runner.reset();
            mc.gui.setScreen(new Panel(profile));
        } else if (cycle && !run.isDown()) {
            runner.reset();
            profile.cycle();
            notify(mc, profile.selected == null ? "Enable a sequence with ]" : profile.selected.label);
        } else {
            boolean active = runner.automatic();
            if (rightHand.begin(mc, profile, run.isDown())) {
                runner.reset();
                return;
            }
            runner.tick(mc, run.isDown(), cycle);
            if (active && !runner.automatic() && !run.isDown()) rightHand.restore(mc.player);
        }
    }
}
