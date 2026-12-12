package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/** Short, level-ground steps only. Check the player's width and space to brake. */
final class Footing {

    static boolean clear(Minecraft mc, boolean backwards) {
        var p = mc.player;
        if (!p.onGround() || p.isUsingItem()) return false;
        double yaw = Math.toRadians(p.getYRot());
        double dx = -Math.sin(yaw),
            dz = Math.cos(yaw);
        for (int i = 1; i <= 3; i++) {
            double distance = i * (backwards ? -.28 : .35);
            for (int side = -1; side <= 1; side++) {
                var feet = BlockPos.containing(
                    p.getX() + dx * distance + dz * side * .31,
                    p.getY() + .01,
                    p.getZ() + dz * distance - dx * side * .31
                );
                var floor = mc.level.getBlockState(feet.below());
                if (
                    !floor.isSolidRender() ||
                    floor.getBlock() == Blocks.MAGMA_BLOCK ||
                    !mc.level.getBlockState(feet).isAir() ||
                    !mc.level.getBlockState(feet.above()).isAir()
                ) return false;
            }
        }
        return true;
    }
}
