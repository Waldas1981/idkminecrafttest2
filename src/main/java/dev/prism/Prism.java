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

    private static Prism activeClient;
    private KeyMapping left, right, target;
    private boolean plusPressed, alternateHeld;
    private final Profile profile = new Profile(Path.of("config", "prism.properties"));
    private final RightHand rightHand = new RightHand();
    private final Runner runner = new Runner(profile);

    public void onInitializeClient() {
        var group = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("prism", "controls"));
        left = key("left", KEY_LBRACKET, group);
        right = key("right", KEY_RBRACKET, group);
        target = key("lock", org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_KP_PLUS, group);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        activeClient = this;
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
        if (client == null || (mc.player == null && !client.runner.hasSelection())) return false;
        Profile p = client.profile;
        if (
            !p.auto && !p.walk && !p.combo && p.enabled.isEmpty() &&
            !client.rightHand.busy() && !client.runner.hasSelection()
        ) return false;
        client.plusPressed = false;
        p.allOff();
        client.runner.shutdown();
        client.rightHand.cancel(mc);
        if (mc.gui.screen() instanceof Panel panel) panel.onClose();
        boolean saved = p.save();
        if (mc.player != null) notify(mc, saved ? "All off" : "All off - settings not saved");
        return true;
    }

    public static void requestLock(Minecraft mc) {
        if (activeClient != null && mc.gui.screen() == null && mc.player != null) activeClient.plusPressed = true;
    }

    private void tick(Minecraft mc) {
        boolean instant = plusPressed;
        plusPressed = false;
        boolean mapped = false;
        while (target.consumeClick()) mapped = true;
        // Ignore key-repeat clicks so someone crossing the view cannot steal the lock.
        mapped &= !alternateHeld;
        alternateHeld = target.isDown();
        boolean menu = left.consumeClick() | right.consumeClick();
        if (
            mc.player == null ||
            mc.level == null ||
            mc.gameMode == null ||
            !mc.player.isAlive() ||
            mc.player.isSpectator() ||
            SDLKeyboard.SDL_GetKeyboardFocus() == 0
        ) {
            runner.pause();
            rightHand.clear();
            return;
        }
        if (rightHand.busy()) {
            rightHand.advance(mc);
            return;
        }
        if (mc.gui.screen() != null) {
            runner.pause();
            return;
        }
        if (menu) {
            rightHand.clear();
            runner.pause();
            mc.gui.setScreen(new Panel(profile, Bindings.scan(mc.options, target), runner));
        } else {
            boolean active = runner.automatic();
            if (!instant && !mapped && rightHand.begin(mc, profile)) {
                runner.pauseForRefill();
                return;
            }
            if (mapped && !instant) {
                String conflict = Bindings.conflict(mc.options, target);
                if (conflict != null) {
                    runner.pause();
                    notify(mc, conflict + " / Rebind in Controls");
                    return;
                }
            }
            if ((instant || mapped) && (!profile.auto || profile.selected == null)) notify(
                mc,
                "Enable All Combos in Chrystal first"
            );
            runner.tick(mc, instant || mapped);
            if (active && !runner.automatic()) rightHand.restore(mc.player);
        }
    }
}
