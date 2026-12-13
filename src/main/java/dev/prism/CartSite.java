package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** A clear ground block within reach of both players for a rail and minecart. */
final class CartSite {

    // Cobwebs have no collision, so one can go in the block the player stands in.
    static BlockPos findFeet(Minecraft mc, Player target) {
        var feet = target.blockPosition();
        for (int up = 0; up <= 1; up++) {
            var pos = feet.above(up);
            if (!mc.level.getBlockState(pos).isAir()) continue;
            if (!mc.level.getBlockState(pos.below()).isSolidRender()) continue;
            if (Placement.trace(mc, pos.below(), true) == null) continue;
            if (reach(mc, pos.below()) > 4.2) continue;
            return pos.below();
        }
        for (int down = 1; down <= 3; down++) {
            var support = feet.below(down);
            if (!mc.level.getBlockState(support).isSolidRender()) continue;
            if (!mc.level.getBlockState(support.above()).isAir()) continue;
            if (Placement.trace(mc, support, true) == null) continue;
            if (reach(mc, support) > 4.2) continue;
            return support;
        }
        return null;
    }

    private static double reach(Minecraft mc, BlockPos pos) {
        var p = mc.player;
        return Math.hypot(pos.getX() + .5 - p.getX(), pos.getZ() + .5 - p.getZ());
    }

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
