package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A placement is accepted only after the expected block is visible in the client world. */
record Placement(BlockPos pos, Block block) {
    boolean confirmed(Minecraft mc) {
        return mc.level.getBlockState(pos).getBlock() == block;
    }

    // Trace to just inside a surface. A neighboring block in front invalidates the candidate.
    static BlockHitResult trace(Minecraft mc, BlockPos support, boolean requireTop) {
        return trace(mc, support, .99, requireTop);
    }

    static BlockHitResult trace(Minecraft mc, BlockPos support, double height, boolean requireTop) {
        var player = mc.player;
        Vec3 eye = player.getEyePosition();
        double range = player.blockInteractionRange();
        var end = new Vec3(support.getX() + .5, support.getY() + height, support.getZ() + .5);
        var hit = mc.level.clip(
            new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)
        );
        if (hit.getType() != HitResult.Type.BLOCK || !support.equals(hit.getBlockPos())) return null;
        if (requireTop && hit.getDirection() != Direction.UP) return null;
        return eye.distanceToSqr(hit.getLocation()) <= range * range ? hit : null;
    }
}
