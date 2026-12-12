package dev.prism;

/** One camera update per client tick, keeping yaw continuous through +/-180 degrees. */
final class Motion {

    record Turn(float yaw, float pitch, boolean aligned) {}

    static double yawError(double current, double desired) {
        return Math.IEEEremainder(desired - current, 360);
    }

    private static double ease(double error, double limit) {
        double distance = Math.abs(error);
        return Math.copySign(Math.min(distance, Math.min(limit, 1.5 + distance * .48)), error);
    }

    static Turn turn(float yaw, float pitch, double desiredYaw, double desiredPitch) {
        double horizontal = yawError(yaw, desiredYaw);
        double vertical = Math.clamp(desiredPitch, -90, 90) - pitch;
        double dx = ease(horizontal, 27);
        double dy = ease(vertical, 19);
        return new Turn((float) (yaw + dx), (float) (pitch + dy), Math.hypot(horizontal - dx, vertical - dy) <= 3);
    }

    // Ease into the target along one arc, rather than snapping each axis independently.
    static Turn track(float yaw, float pitch, double desiredYaw, double desiredPitch) {
        double dx = yawError(yaw, desiredYaw);
        double dy = Math.clamp(desiredPitch, -90, 90) - pitch;
        double distance = Math.hypot(dx, dy);
        if (distance == 0) return new Turn(yaw, pitch, true);
        double step = ease(distance, 18);
        double fraction = step / distance;
        return new Turn((float) (yaw + dx * fraction), (float) (pitch + dy * fraction), distance - step <= 2);
    }

    // Break near ties in site selection without outweighing an existing usable base.
    static double turnCost(double yaw, double dx, double dz) {
        double heading = Math.toDegrees(Math.atan2(-dx, dz));
        return Math.abs(yawError(yaw, heading)) / 180.0;
    }

    static boolean approach(double distance, boolean walking, double headingError) {
        return Math.abs(headingError) < 18 && distance > (walking ? 2.55 : 2.8);
    }
}
