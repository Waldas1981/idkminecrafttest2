package dev.prism.bridge;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface Clicks {
    @Invoker("startAttack")
    boolean prism$attack();

    @Invoker("startUseItem")
    void prism$use();
}
