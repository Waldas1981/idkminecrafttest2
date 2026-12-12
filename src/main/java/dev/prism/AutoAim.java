package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Rotate the actual view and then wait for the client's next pick. Never replace hitResult. */
final class AutoAim {

    private final boolean hitbox;

    AutoAim(boolean hitbox) {
        this.hitbox = hitbox;
    }

    private BlockPos aim, plannedAround;
    private Step previous;
    private BlockHitResult placementHit;

    BlockHitResult placementHit() {
        return placementHit;
    }

    static boolean teammate(Player self, Player other) {
        return self.getTeam() != null && self.getTeam() == other.getTeam();
    }

    static boolean opponent(Player self, Player other) {
        return (
            self != other &&
            other.isAlive() &&
            !other.isRemoved() &&
            !other.isSpectator() &&
            !other.isCreative() &&
            !teammate(self, other)
        );
    }

    // Acquisition requires an actual player pick. Once locked, placement steps may look away.
    static Player find(Minecraft mc, Player locked, boolean walk) {
        Player candidate = locked;
        if (candidate == null) {
            if (
                !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player picked)
            ) return null;
            candidate = picked;
        }
        var p = mc.player;
        if (!mc.level.players().contains(candidate) || !opponent(p, candidate)) return null;
        double range = locked != null && walk ? 7 : 4.5;
        if (p.distanceToSqr(candidate) > range * range || !p.hasLineOfSight(candidate)) return null;
        return candidate;
    }

    static boolean track(LocalPlayer p, Player target) {
        var center = target.getBoundingBox().getCenter();
        return look(p, center.x, center.y, center.z);
    }

    static boolean allyNearby(Minecraft mc, BlockPos pos) {
        if (pos == null || mc.player.getTeam() == null) return false;
        for (Player other : mc.level.players()) {
            if (other == mc.player || other.isSpectator() || !teammate(mc.player, other)) continue;
            double dx = other.getX() - pos.getX() - .5;
            double dy = other.getY() - pos.getY() - 1;
            double dz = other.getZ() - pos.getZ() - .5;
            if (dx * dx + dy * dy + dz * dz <= 13 * 13) return true;
        }
        return false;
    }

    private static boolean look(LocalPlayer p, double x, double y, double z) {
        double dx = x - p.getX(),
            dz = z - p.getZ();
        double yaw = dx == 0 && dz == 0 ? p.getYRot() : Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = Math.toDegrees(Math.atan2(p.getEyeY() - y, Math.hypot(dx, dz)));
        return rotate(p, yaw, pitch);
    }

    private static boolean rotate(LocalPlayer p, double yaw, double pitch) {
        Motion.Turn turn = Motion.turn(p.getYRot(), p.getXRot(), yaw, pitch);
        p.setYRot(turn.yaw());
        p.setXRot(turn.pitch());
        return turn.aligned();
    }

    static BlockPos site(Minecraft mc, Player target, boolean high, boolean anchor, boolean cover) {
        var p = mc.player;
        if (anchor && !Placement.anchorsAllowed(mc)) return null;
        var center = target.blockPosition();
        BlockPos best = null;
        double score = Double.POSITIVE_INFINITY;
        // Search nearby surfaces, preferring exposed existing bases and the side facing us.
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = -2; y <= 1; y++) {
            var pos = center.offset(x, y, z);
            var state = mc.level.getBlockState(pos);
            if (state.isAir() || state.canBeReplaced()) continue;
            boolean reuseAnchor = anchor && state.getBlock() == Blocks.RESPAWN_ANCHOR;
            if (!reuseAnchor && !mc.level.getBlockState(pos.above()).isAir()) continue;
            if (high && pos.getY() < p.getY()) continue;
            var block = state.getBlock();
            boolean support = block == Blocks.OBSIDIAN || block == Blocks.BEDROCK;
            if (cover && block != Blocks.OBSIDIAN) continue;
            if (!anchor && block == Blocks.RESPAWN_ANCHOR) continue;
            if (!reuseAnchor && (pos.above().equals(p.blockPosition()) || pos.above().equals(center))) continue;
            if (!anchor && !cover && !support && !mc.level.getBlockState(pos.above().above()).isAir()) continue;
            double dx = pos.getX() + .5 - p.getX(),
                dz = pos.getZ() + .5 - p.getZ();
            if (!cover && dx * dx + dz * dz < 2.25) continue;
            double cost = x * x + z * z + y * y + .15 * (dx * dx + dz * dz) + (support && !anchor ? 0 : 5);
            cost += Motion.turnCost(p.getYRot(), dx, dz);
            if (reuseAnchor) cost -= 10;
            if (cost < score && Placement.trace(mc, pos, !reuseAnchor && (anchor || cover || !support)) != null) {
                if (support && !anchor && !cover && Placement.crystalAt(mc, pos)) continue;
                best = pos;
                score = cost;
            }
        }
        return best;
    }

    // During world latency, aim at the expected result, not the old interaction face.
    void watch(Minecraft mc, Player target, Placement pending) {
        if (hitbox) {
            track(mc.player, target);
            return;
        }
        var pos = pending.pos();
        switch (pending.step()) {
            case CRYSTAL, BREAK -> look(mc.player, pos.getX() + .5, pos.getY() + 1.45, pos.getZ() + .5);
            case BASE, ANCHOR, CHARGE -> look(mc.player, pos.getX() + .5, pos.getY() + .99, pos.getZ() + .5);
            default -> track(mc.player, target);
        }
    }

    boolean facePlacement(LocalPlayer player) {
        var point = placementHit.getLocation();
        return look(player, point.x, point.y, point.z);
    }

    private static EndCrystal crystal(Minecraft mc, BlockPos base) {
        EndCrystal best = null;
        double nearest = 25;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof EndCrystal c) || !c.isAlive() || c.isRemoved()) continue;
            if (base != null && !c.blockPosition().below().equals(base)) continue;
            double distance = c.distanceToSqr(mc.player);
            if (distance > nearest || !mc.player.hasLineOfSight(c)) continue;
            best = c;
            nearest = distance;
        }
        return best;
    }

    String prepare(Minecraft mc, Player target, Move move, Step step, BlockPos base, BlockPos anchor) {
        var p = mc.player;
        placementHit = null;
        if (step != previous) {
            previous = step;
            plannedAround = null;
            aim = null;
        }
        if (hitbox && !Placement.handles(step)) {
            boolean aligned = track(p, target);
            var picked = mc.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
            return switch (step) {
                case HIT, TAP, WEAKNESS -> aligned && picked == target ? null : "Tracking player";
                case BREAK -> {
                    if (allyNearby(mc, base)) yield "Teammate near crystal";
                    yield aligned &&
                        picked instanceof EndCrystal c &&
                        c.isAlive() &&
                        !c.isRemoved() &&
                        c.blockPosition().below().equals(base)
                        ? null
                        : "Waiting for crystal on target";
                }
                case JUMP -> aligned && picked instanceof EndCrystal ? null : "Waiting for crystal on target";
                case DIG, AIM_LOW, PEARL, EXTINGUISH -> "Hitbox lock active";
                default -> null;
            };
        }
        switch (step) {
            case BACK, FORWARD, WAIT_AIR, WAIT_POP -> track(p, target);
            case HIT, TAP, WEAKNESS -> {
                if (!track(p, target)) return "Turning to opponent";
                if (
                    !(mc.hitResult instanceof EntityHitResult hit) || hit.getEntity() != target
                ) return "Tracking player";
            }
            case BREAK, JUMP -> {
                if (step == Step.BREAK && allyNearby(mc, base)) return "Teammate near crystal";
                var e = crystal(mc, base);
                if (e == null) {
                    track(p, target);
                    return "Waiting for crystal";
                }
                if (!look(p, e.getX(), e.getY() + .45, e.getZ())) return "Turning to crystal";
                return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == e
                    ? null
                    : "Tracking crystal";
            }
            case AIM_LOW -> {
                if (!rotate(p, p.getYRot(), 90)) return "Looking down";
            }
            case DIG -> {
                if (aim == null) aim = p.blockPosition().below();
            }
            case PEARL -> {
                boolean aligned = move == Move.ESCAPE
                    ? look(p, 2 * p.getX() - target.getX(), p.getEyeY() + 1, 2 * p.getZ() - target.getZ())
                    : rotate(p, p.getYRot(), 90);
                if (!aligned) return "Aiming pearl";
            }
            case APPLE, TURTLE, SHIELD, OFFHAND, TOTEM, RESET -> track(p, target);
            case AIM_HIGH, LEDGE, BASE, ANCHOR, COVER, CONTAINER, EXTINGUISH -> {
                // Replan uncommitted surfaces when the opponent crosses a block boundary.
                // Later steps (crystal, charge, detonate) stay bound to the placed block.
                if (!target.blockPosition().equals(plannedAround)) {
                    plannedAround = target.blockPosition();
                    aim = null;
                }
                if (aim == null) {
                    if (step == Step.ANCHOR && (move == Move.AIR || move == Move.TH3BES)) aim = base;
                    else if (step == Step.COVER && move == Move.BLOCK) aim = base;
                    else if (step == Step.COVER && move == Move.SAFE) {
                        int dx = Integer.signum(anchor.getX() - p.blockPosition().getX());
                        int dz = Integer.signum(anchor.getZ() - p.blockPosition().getZ());
                        aim = p.blockPosition().offset(dx, -1, dz);
                    } else if (step == Step.EXTINGUISH) {
                        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                            var fire = target.blockPosition().offset(x, 0, z);
                            if (mc.level.getBlockState(fire).getBlock() == Blocks.FIRE) aim = fire.below();
                        }
                    } else aim = site(
                        mc,
                        target,
                        step == Step.LEDGE ||
                            step == Step.AIM_HIGH ||
                            move == Move.FACE ||
                            move == Move.LEDGING ||
                            move == Move.TH3BES ||
                            (move == Move.BUTTERFLY && base != null),
                        step == Step.ANCHOR,
                        step == Step.COVER || step == Step.CONTAINER
                    );
                }
                if (aim == null) {
                    if (!hitbox) track(p, target);
                    return "No usable surface";
                }
            }
            case CRYSTAL -> aim = base;
            case CHARGE, DETONATE -> aim = anchor;
            default -> {}
        }
        if (aim != null && (step == Step.AIM_HIGH || step == Step.LEDGE)) {
            if (!look(p, aim.getX() + .5, aim.getY() + .99, aim.getZ() + .5)) return "Turning to block";
            return null;
        }
        if (aim != null && Placement.handles(step)) {
            var kind = mc.level.getBlockState(aim).getBlock();
            boolean top = switch (step) {
                case BASE -> move == Move.AIR ||
                (move == Move.BUTTERFLY && aim.equals(base)) ||
                (kind != Blocks.OBSIDIAN && kind != Blocks.BEDROCK);
                case ANCHOR -> kind != Blocks.RESPAWN_ANCHOR;
                case CONTAINER, COVER -> true;
                default -> false;
            };
            if (
                (step == Step.ANCHOR || step == Step.CHARGE || step == Step.DETONATE) &&
                !Placement.anchorsAllowed(mc)
            ) return "Anchors disabled in Nether";
            if (step != Step.COVER && step != Step.CONTAINER && allyNearby(mc, aim)) return "Teammate near site";
            placementHit = Placement.trace(mc, aim, top);
            if (placementHit == null || (top && !mc.level.getBlockState(aim.above()).isAir())) {
                aim = null;
                return "Finding clear face";
            }
            // Strict lock defers the turn until the runner verifies the held block.
            if (!hitbox && !facePlacement(p)) return "Turning to placement";
            return null;
        }
        if (aim != null) {
            if (!look(p, aim.getX() + .5, aim.getY() + .99, aim.getZ() + .5)) return "Turning to block";
            if (
                !(mc.hitResult instanceof BlockHitResult hit) ||
                hit.getType() != HitResult.Type.BLOCK ||
                !aim.equals(hit.getBlockPos())
            ) return "Tracking block";
        }
        return null;
    }
}
