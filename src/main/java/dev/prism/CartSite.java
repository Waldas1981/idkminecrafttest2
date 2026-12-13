package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** A clear ground block within reach of both players for a rail and minecart. */
final class CartSite {

    static BlockPos find(Minecraft mc, Player target) {
        var p = mc.player;
        var origin = target.blockPosition();
        BlockPos best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var feet = origin.offset(dx, 0, dz);
            if (!mc.level.getBlockState(feet).isAir() || !mc.level.getBlockState(feet.above()).isAir()) continue;
            if (!mc.level.getBlockState(feet.below()).isSolidRender()) continue;
            if (overlaps(feet, target.getBoundingBox()) || overlaps(feet, p.getBoundingBox())) continue;
            double reach = Math.hypot(feet.getX() + .5 - p.getX(), feet.getZ() + .5 - p.getZ());
            if (reach > 4.2) continue;
            if (Placement.trace(mc, feet.below(), true) == null) continue;
            double score =
                Math.hypot(feet.getX() + .5 - target.getX(), feet.getZ() + .5 - target.getZ()) + .2 * reach;
            if (score < bestScore) {
                bestScore = score;
                best = feet.below();
            }
        }
        return best;
    }

    static boolean overlaps(BlockPos pos, AABB box) {
        return (
            pos.getX() < box.maxX &&
            pos.getX() + 1 > box.minX &&
            pos.getY() < box.maxY &&
            pos.getY() + 1 > box.minY &&
            pos.getZ() < box.maxZ &&
            pos.getZ() + 1 > box.minZ
        );
    }
}
