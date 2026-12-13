package dev.prism;

/** Pure geometry: target lead and flank direction. No game types, easy to test. */
final class Geometry {

    /**
     * First positive time at which a projectile of the given speed can reach a
     * target moving at constant velocity: |P + Vt| = st.
     */
    static double interceptTime(double px, double pz, double vx, double vz, double speed) {
        double a = vx * vx + vz * vz - speed * speed;
        double b = 2 * (px * vx + pz * vz);
        double c = px * px + pz * pz;
        if (Math.abs(a) < 1e-6) {
            if (b == 0) return -1;
            double t = -c / b;
            return t > 0 ? t : -1;
        }
        double disc = b * b - 4 * a * c;
        if (disc < 0) return -1;
        double root = Math.sqrt(disc);
        double t1 = (-b - root) / (2 * a), t2 = (-b + root) / (2 * a);
        double best = Double.MAX_VALUE;
        if (t1 > 0) best = t1;
        if (t2 > 0 && t2 < best) best = t2;
        return best == Double.MAX_VALUE ? -1 : best;
    }

    /** Predicted target position at time t, as {x, z}. */
    static double[] lead(double x, double z, double vx, double vz, double t) {
        return new double[] { x + vx * t, z + vz * t };
    }

    /**
     * Which way to circle a target so we move toward the side they are not
     * looking at. rel is our position minus theirs.
     */
    static int flankSign(double relX, double relZ, double theirYaw) {
        double lookX = -Math.sin(Math.toRadians(theirYaw));
        double lookZ = Math.cos(Math.toRadians(theirYaw));
        double cross = lookX * relZ - lookZ * relX;
        return cross >= 0 ? 1 : -1;
    }

    /** True when the target is roughly facing us. */
    static boolean facing(double relX, double relZ, double theirYaw, double tolerance) {
        double lookX = -Math.sin(Math.toRadians(theirYaw));
        double lookZ = Math.cos(Math.toRadians(theirYaw));
        double length = Math.hypot(relX, relZ);
        if (length < 1e-6) return true;
        double dot = (lookX * relX + lookZ * relZ) / length;
        return dot > Math.cos(Math.toRadians(tolerance));
    }
}
