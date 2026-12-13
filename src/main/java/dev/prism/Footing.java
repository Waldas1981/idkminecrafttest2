package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Short level-ground steps with a hazard check. */
final class Footing {

    static boolean clear(Minecraft mc, boolean backwards) {
        var p = mc.player;
        if (!p.onGround()) return false;
        double yaw = Math.toRadians(p.getYRot());
        double dx = -Math.sin(yaw),
            dz = Math.cos(yaw);
        for (int i = 1; i <= 2; i++) {
            double distance = i * .45 * (backwards ? -1 : 1);
            for (int side = -1; side <= 1; side++) {
                var feet = BlockPos.containing(
                    p.getX() + dx * distance + dz * side * .28,
                    p.getY() + .01,
                    p.getZ() + dz * distance - dx * side * .28
                );
                if (mc.level.getBlockState(feet.below()).isAir()) return false;
                if (
                    hazard(mc.level.getBlockState(feet).getBlock()) ||
                    hazard(mc.level.getBlockState(feet.above()).getBlock())
                ) return false;
                if (!mc.level.getBlockState(feet).isAir()) return false;
                if (!mc.level.getBlockState(feet.above()).isAir()) return false;
            }
        }
        return true;
    }

    static boolean hazard(Block block) {
        return (
            block == Blocks.LAVA ||
            block == Blocks.FIRE ||
            block == Blocks.SOUL_FIRE ||
            block == Blocks.MAGMA_BLOCK ||
            block == Blocks.CACTUS ||
            block == Blocks.POWDER_SNOW ||
            block == Blocks.CAMPFIRE ||
            block == Blocks.SWEET_BERRY_BUSH
        );
    }
}
