package dev.prism;

/**
 * Small probabilistic model of a fight. Nothing here touches the game: it turns
 * geometry and observed behaviour into numbers the planner can compare.
 */
final class Predict {

    /** Chance a single swing connects. Edge of reach, aim error and target speed all cost accuracy. */
    static double hitChance(double distance, double reach, double aimError, double targetSpeed) {
        if (distance > reach || reach <= 0) return 0;
        double edge = clamp(1 - Math.pow(distance / reach, 3));
        double aim = clamp(1 - aimError / 14.0);
        double motion = clamp(1 - targetSpeed / .6);
        return clamp(edge * (.55 + .45 * aim) * (.6 + .4 * motion), 0, .98);
    }

    /** Expected damage of one swing, including the crit bonus when it applies. */
    static double swingDamage(double base, boolean crit) {
        return base * (crit ? 1.5 : 1.0);
    }

    /** How long the current health pool lasts against an incoming damage rate. */
    static double surviveSeconds(double health, double incomingDps) {
        if (incomingDps <= 0.05) return 999;
        return health / incomingDps;
    }

    /** Seconds the target survives against our expected damage rate. */
    static double killSeconds(double targetHealth, double expectedDps) {
        if (expectedDps <= 0.05) return 999;
        return targetHealth / expectedDps;
    }

    /**
     * Trade quality: positive when we win the race, negative when we lose it.
     * A small safety margin makes the bot decline a barely-winning trade at low health.
     */
    static double trade(double myHealth, double incomingDps, double theirHealth, double myDps, double margin) {
        double myKill = killSeconds(theirHealth, myDps);
        double theirKill = surviveSeconds(myHealth, incomingDps);
        return clamp((theirKill - myKill + margin) / 3.0, -1, 1);
    }

    static double clamp(double value) {
        return clamp(value, 0, 1);
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
