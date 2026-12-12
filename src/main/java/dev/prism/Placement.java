package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;

/** A placement is complete only after the expected change is visible in the client world. */
record Placement(Step step, BlockPos pos) {
    static boolean handles(Step step) {
        return switch (step) {
            case BASE, CRYSTAL, ANCHOR, CHARGE, DETONATE, COVER, CONTAINER -> true;
            default -> false;
        };
    }

    static boolean anchorsAllowed(Minecraft mc) {
        return mc.level.dimension() != Level.NETHER;
    }

    static boolean crystalAt(Minecraft mc, BlockPos base) {
        for (var e : mc.level.entitiesForRendering()) {
            if (
                e instanceof EndCrystal && e.isAlive() && !e.isRemoved() && e.blockPosition().below().equals(base)
            ) return true;
        }
        return false;
    }

    boolean confirmed(Minecraft mc) {
        var state = mc.level.getBlockState(pos);
        var block = state.getBlock();
        return switch (step) {
            case BASE -> block == Blocks.OBSIDIAN;
            case CRYSTAL -> crystalAt(mc, pos);
            case BREAK -> !crystalAt(mc, pos);
            case ANCHOR -> block == Blocks.RESPAWN_ANCHOR;
            case CHARGE -> block == Blocks.RESPAWN_ANCHOR &&
            state.getValue(BlockStateProperties.RESPAWN_ANCHOR_CHARGES) > 0;
            case DETONATE -> block != Blocks.RESPAWN_ANCHOR;
            case COVER -> block == Blocks.COBBLESTONE || block == Blocks.STONE || block == Blocks.DIRT;
            case CONTAINER -> block == Blocks.CHEST || block == Blocks.ANVIL;
            default -> false;
        };
    }

    // Trace to just inside the surface. A neighboring block in front invalidates the candidate.
    static BlockHitResult trace(Minecraft mc, BlockPos support, boolean requireTop) {
        var player = mc.player;
        Vec3 eye = player.getEyePosition();
        double range = player.blockInteractionRange();
        var end = new Vec3(support.getX() + .5, support.getY() + .99, support.getZ() + .5);
        var hit = mc.level.clip(
            new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)
        );
        if (hit.getType() != HitResult.Type.BLOCK || !support.equals(hit.getBlockPos())) return null;
        if (requireTop && hit.getDirection() != Direction.UP) return null;
        return eye.distanceToSqr(hit.getLocation()) <= range * range ? hit : null;
    }
}
