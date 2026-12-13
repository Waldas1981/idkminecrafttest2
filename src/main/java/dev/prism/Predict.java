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

    /** Probability at least one of n independent swings lands. */
    static double killProbability(double hitChance, int swings) {
        return 1 - Math.pow(1 - clamp(hitChance, 0, .99), Math.max(0, swings));
    }

    /** Swings needed to remove a health pool at a given per-swing damage. */
    static double swingsToKill(double targetHealth, double damage) {
        if (damage <= .05) return 999;
        return Math.ceil(targetHealth / damage);
    }

    /** Expected damage per second from a swing chance, damage and swing cadence. */
    static double expectedDps(double hitChance, double damage, double swingsPerSecond) {
        return clamp(hitChance, 0, 1) * Math.max(0, damage) * Math.max(0, swingsPerSecond);
    }

    /** Probability we survive n incoming swings. */
    static double survivalProbability(double hitChance, double damage, double health, int swings) {
        if (damage <= 0) return 1;
        int lethal = (int) Math.ceil(health / damage) - 1;
        if (lethal >= swings) return 1;
        double hit = clamp(hitChance, 0, 1);
        double surviveAll = 0;
        for (int k = 0; k <= lethal; k++) {
            surviveAll += binomial(swings, k) * Math.pow(hit, k) * Math.pow(1 - hit, swings - k);
        }
        return clamp(surviveAll, 0, 1);
    }

    static double binomial(int n, int k) {
        if (k < 0 || k > n) return 0;
        double result = 1;
        for (int i = 1; i <= k; i++) result = result * (n - k + i) / i;
        return result;
    }

    static double clamp(double value) {
        return clamp(value, 0, 1);
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
