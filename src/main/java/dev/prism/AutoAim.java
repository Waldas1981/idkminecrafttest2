package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Small rotations only toward the player already under the crosshair. */
final class AutoAim {

    static boolean opponent(Player self, Player other) {
        return self != other && other.isAlive() && !other.isRemoved() && !other.isSpectator();
    }

    static Player crosshairTarget(Minecraft mc) {
        return (
            mc.hitResult instanceof EntityHitResult hit &&
            hit.getEntity() instanceof Player other &&
            opponent(mc.player, other)
                ? other
                : null
        );
    }

    static boolean trackHead(LocalPlayer p, Player target) {
        var eye = target.getEyePosition();
        return look(p, eye.x, eye.y, eye.z, true);
    }

    /** Aim slightly ahead of a moving target. */
    static boolean trackLead(LocalPlayer p, Player target, int ticksAhead) {
        var center = target.getBoundingBox().getCenter();
        var motion = target.getDeltaMovement();
        return look(p, center.x + motion.x * ticksAhead, center.y + motion.y * ticksAhead * .5, center.z + motion.z * ticksAhead, true);
    }

    static boolean track(LocalPlayer p, Player target) {
        var center = target.getBoundingBox().getCenter();
        return look(p, center.x, center.y, center.z, true);
    }

    static boolean face(LocalPlayer p, Player target) {
        var center = target.getBoundingBox().getCenter();
        return look(p, center.x, center.y, center.z, false);
    }

    static boolean faceEntity(LocalPlayer p, Entity entity) {
        var center = entity.getBoundingBox().getCenter();
        return look(p, center.x, center.y, center.z, false);
    }

    static final double SCAN = 100;

    // Prefer the lowest-health visible player, then the closest. Never a teammate check.
    static Player weakest(Minecraft mc, double range) {
        var self = mc.player;
        Player best = null;
        float lowest = Float.MAX_VALUE;
        double closest = Double.MAX_VALUE;
        for (Player other : mc.level.players()) {
            if (!opponent(self, other) || !self.hasLineOfSight(other)) continue;
            double distance = self.distanceToSqr(other);
            if (distance > range * range) continue;
            float health = other.getHealth();
            if (health < lowest || (health == lowest && distance < closest)) {
                lowest = health;
                closest = distance;
                best = other;
            }
        }
        return best;
    }

    static boolean faceEscape(LocalPlayer p, Player target) {
        double dx = p.getX() - target.getX(),
            dz = p.getZ() - target.getZ();
        double yaw = dx == 0 && dz == 0 ? p.getYRot() : Math.toDegrees(Math.atan2(-dx, dz));
        var turn = Motion.turn(p.getYRot(), p.getXRot(), yaw, 70);
        p.setYRot(turn.yaw());
        p.setXRot(turn.pitch());
        return turn.aligned();
    }

    static boolean faceDown(LocalPlayer p) {
        var turn = Motion.turn(p.getYRot(), p.getXRot(), p.getYRot(), 80);
        p.setYRot(turn.yaw());
        p.setXRot(turn.pitch());
        return turn.aligned();
    }

    /** Degrees between where the player looks and the target's centre. */
    static double aimError(LocalPlayer p, Player target) {
        var center = target.getBoundingBox().getCenter();
        double dx = center.x - p.getX(), dy = center.y - p.getEyeY(), dz = center.z - p.getZ();
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz)));
        double dyaw = Motion.yawError(p.getYRot(), yaw);
        return Math.hypot(dyaw, pitch - p.getXRot());
    }

    static boolean faceBlock(LocalPlayer p, Vec3 point) {
        return look(p, point.x, point.y, point.z, false);
    }

    private static boolean look(LocalPlayer p, double x, double y, double z, boolean tracking) {
        double dx = x - p.getX(),
            dz = z - p.getZ();
        double yaw = dx == 0 && dz == 0 ? p.getYRot() : Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = Math.toDegrees(Math.atan2(p.getEyeY() - y, Math.hypot(dx, dz)));
        var turn = tracking
            ? Motion.track(p.getYRot(), p.getXRot(), yaw, pitch)
            : Motion.turn(p.getYRot(), p.getXRot(), yaw, pitch);
        p.setYRot(turn.yaw());
        p.setXRot(turn.pitch());
        return turn.aligned();
    }
}
