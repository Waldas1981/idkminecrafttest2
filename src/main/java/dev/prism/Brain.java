package dev.prism;

/**
 * Utility-based decision layer. Every tick each action is scored from the current
 * situation; the highest score wins. A small bonus for the previous action keeps
 * the behaviour from flapping between two near-equal choices.
 */
final class Brain {

    enum Act {
        BREAKOUT,
        MLG,
        DODGE,
        HEAL,
        FIGHT,
        CHASE,
        IDLE,
    }

    record Scene(
        boolean trapped,
        boolean falling,
        boolean cart,
        boolean hurt,
        boolean critical,
        boolean inReach,
        boolean visible,
        boolean blocking,
        boolean water,
        double health
    ) {}

    static Act choose(Scene s, Act previous) {
        Act[] acts = Act.values();
        double[] score = new double[acts.length];
        // Escape a cobweb or a suffocating block before anything else.
        score[Act.BREAKOUT.ordinal()] = s.trapped() ? 120 : 0;
        // A long fall with a water bucket is survivable, so take it.
        score[Act.MLG.ordinal()] = s.falling() && s.water() ? 110 : 0;
        // A minecart about to detonate is worth more than any hit.
        score[Act.DODGE.ordinal()] = s.cart() ? 100 : 0;
        double heal = 0;
        if (s.hurt()) {
            heal = 55 + (s.critical() ? 35 : 0) - (s.inReach() && !s.critical() ? 15 : 0) + (12 - s.health());
        }
        score[Act.HEAL.ordinal()] = Math.max(heal, 0);
        double fight = s.inReach() ? 60 : 0;
        if (s.critical()) fight -= 30;
        if (s.hurt()) fight -= 10;
        if (s.blocking() && s.inReach()) fight -= 5;
        score[Act.FIGHT.ordinal()] = Math.max(fight, 0);
        score[Act.CHASE.ordinal()] = s.visible() ? 40 : 30;
        score[Act.IDLE.ordinal()] = 1;
        Act best = Act.IDLE;
        double top = -1;
        for (Act act : acts) {
            double value = score[act.ordinal()];
            if (act == previous && value > 0) value += 4;
            if (value > top) {
                top = value;
                best = act;
            }
        }
        return best;
    }

    static String label(Act act) {
        return switch (act) {
            case BREAKOUT -> "Breaking out";
            case MLG -> "Water clutch";
            case DODGE -> "Dodging";
            case HEAL -> "Healing";
            case FIGHT -> "Fighting";
            case CHASE -> "Chasing";
            case IDLE -> "Idle";
        };
    }
}
