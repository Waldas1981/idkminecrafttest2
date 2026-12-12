package dev.prism.bridge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.prism.Prism;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLKeyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class EmergencyKey {

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void prism$stopKey(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action != InputConstants.PRESS || Minecraft.getInstance().player == null) return;
        // Resolve the symbol in the current layout, not a fixed US or UK number-row key.
        int symbol = SDLKeyboard.SDL_GetKeyFromScancode(event.key(), SDLKeyboard.SDL_GetModState(), false);
        if (symbol == '+' || event.keycode() == '+') Prism.requestLock(Minecraft.getInstance());
        if (symbol == '@' || event.keycode() == '@') {
            Minecraft mc = Minecraft.getInstance();
            boolean inGame = mc.gui.screen() == null;
            if (Prism.emergencyStop(mc) && inGame) ci.cancel();
        }
    }

    // Text input can also produce @ through a composition or alternate keyboard layout.
    @Inject(method = "charTyped", at = @At("HEAD"))
    private void prism$stopCharacter(long window, CharacterEvent event, CallbackInfo ci) {
        if (event.codepoint() == '@') Prism.emergencyStop(Minecraft.getInstance());
    }
}
