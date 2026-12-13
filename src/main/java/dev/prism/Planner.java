package dev.prism;

import static dev.prism.Move.*;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * The reasoning core. It combines the hand-tuned combo priors with a geometric
 * model of the exchange, the opponent's observed habits and what the bandit has
 * learned, then explains the winner in one line.
 */
final class Planner {

    record Situation(
        double distance,
        double reach,
        double health,
        double maxHealth,
        boolean hurt,
        boolean critical,
        boolean inReach,
        boolean blocking,
        double aimError,
        double targetSpeed,
        double theirHealth,
        double myDps,
        double theirDps,
        Foe.Snapshot foe,
        ComboPlan plan
    ) {}

    record Ranked(Move move, double score, String reason) {}

    private static final EnumSet<Move> RECOVERY = EnumSet.of(
        GAP,
        HEAL,
        TURTLE,
        ESCAPE,
        RETREAT,
        SHIELD,
        GUARD
    );

    static boolean recovery(Move move) {
        return RECOVERY.contains(move);
    }

    /** Coarse situation key so learning generalises instead of memorising single fights. */
    static String context(Situation s) {
        Foe.Snapshot foe = s.foe();
        return (
            (s.critical() ? "low" : s.hurt() ? "hurt" : "ok") +
            '|' +
            (s.inReach() ? "reach" : "far") +
            '|' +
            (s.blocking() ? "shield" : "open") +
            '|' +
            (foe.retreatShare() > .35 ? "runner" : "stander")
        );
    }

    static List<Ranked> rank(List<Move> candidates, Situation s, Learner learner) {
        List<Ranked> ranked = new ArrayList<>(candidates.size());
        String context = context(s);
        for (Move move : candidates) {
            double score = score(move, s);
            if (learner != null) score += learner.value(context, move.name()) * 15;
            ranked.add(new Ranked(move, score, reason(move, s)));
        }
        ranked.sort((a, b) -> Double.compare(b.score(), a.score()));
        return ranked;
    }

    static double score(Move move, Situation s) {
        double hp = s.health() / Math.max(1, s.maxHealth());
        Foe.Snapshot foe = s.foe();
        double chance = Predict.hitChance(s.distance(), s.reach(), s.aimError(), s.targetSpeed());
        double exposure = s.inReach() ? 1.0 : .25;
        double risk = s.theirDps() * exposure * (s.blocking() ? 1.15 : 1.0);
        double trade = Predict.trade(s.health(), s.theirDps(), s.theirHealth(), s.myDps(), 0);
        double baseline = s.plan() == null ? 0 : s.plan().score(move) * .35;
        double doubt = foe.uncertainty();

        if (RECOVERY.contains(move)) {
            double value = (1 - hp) * 90 + (s.critical() ? 30 : 0) + (s.hurt() ? 12 : 0);
            if (move == SHIELD || move == GUARD) {
                value = 16 + (s.hurt() ? 18 : 0) + foe.aggression() * 22 + (s.blocking() ? 6 : 0) + foe.uncertainty() * 20;
            }
            if (move == RETREAT) {
                value = (s.critical() ? 48 : 8) + foe.aggression() * 18 + foe.uncertainty() * 10 - s.distance() * 1.2;
            }
            if (move == ESCAPE) value = (s.critical() ? 40 : 0) + (hp < .2 ? 20 : 0);
            if (move == TURTLE) value -= 8;
            value -= s.distance() * 1.1;
            return value + baseline;
        }

        double damage = expectedDamage(move) * chance;
        double tempo = damage * 4.2;
        double safety = trade * 12;
        double penalty = risk * 2.0;
        double lowHealth = hp < .35 ? -26 : hp < .2 ? -24 : 0;
        double killSoon = Predict.killProbability(chance, 3);
        double pressure = killSoon > .55 && trade > 0 ? 10 : 0;
        double caution = defensive(move) ? doubt * 22 : -doubt * 8;
        double utility =
            tempo +
            safety -
            penalty +
            lowHealth +
            matchup(move, s, foe) +
            control(move) +
            baseline +
            pressure +
            caution;
        // A move that cannot connect at this distance is only worth its control value.
        if (chance <= 0.01 && control(move) <= 0) utility -= 30;
        return utility;
    }

    private static boolean defensive(Move move) {
        return move == SHIELD || move == GUARD || move == BACKSTEP || move == RETREAT || move == ESCAPE;
    }

    private static double expectedDamage(Move move) {
        return switch (move) {
            case STRIKE -> 6;
            case SWORD_COMBO -> 15;
            case KNOCKBACK -> 11;
            case CRIT -> 9.5;
            case CRIT_CHAIN -> 18;
            case W_TAP, BACKSTEP -> 11;
            case STRAFE -> 12;
            case SHIELD_BREAK -> 15;
            case TOTEM_TAP, CROUCH -> 6;
            case MACE_SMASH -> 17;
            case MACE_SWORD -> 22;
            case CART -> 14;
            case CART_COMBO -> 18;
            case WEB -> 3;
            case WEB_HIT -> 8;
            default -> 0;
        };
    }

    private static double matchup(Move move, Situation s, Foe.Snapshot foe) {
        double value = 0;
        if (foe.shieldShare() > .35) {
            if (move == SHIELD_BREAK) value += 22;
            else if (move == MACE_SMASH || move == MACE_SWORD) value += 8;
            else if (move == WEB || move == WEB_HIT) value += 6;
            else if (move == SWORD_COMBO) value -= 6;
        }
        if (foe.retreatShare() > .35) {
            if (move == WEB || move == WEB_HIT || move == CART || move == CART_COMBO) value += 10;
        }
        if (foe.critShare() > .3) {
            if (move == SHIELD || move == GUARD) value += 8;
            else if (move == BACKSTEP) value += 6;
        }
        if (foe.aggression() > .6) {
            if (move == BACKSTEP || move == SHIELD || move == GUARD) value += 8;
            else if (move == CRIT || move == CRIT_CHAIN) value -= 6;
        }
        if (s.blocking() && move == SHIELD_BREAK) value += 12;
        if (foe.distance() > 4 && (move == WEB || move == CART)) value -= 8;
        return value;
    }

    private static double control(Move move) {
        return switch (move) {
            case WEB, WEB_HIT -> 8;
            case CART, CART_COMBO -> 7;
            default -> 0;
        };
    }

    static String reason(Move move, Situation s) {
        Foe.Snapshot foe = s.foe();
        String hp = Math.round(100 * s.health() / Math.max(1, s.maxHealth())) + "%";
        if (move == GAP || move == HEAL || move == TURTLE) return "HP " + hp + " - heal first";
        if (move == ESCAPE) return "HP " + hp + " - pearl out";
        if (move == RETREAT) return "HP " + hp + " - reset the fight";
        if (move == SHIELD || move == GUARD) {
            return foe.aggression() > .55 ? "they swing a lot - block it" : "cover the gap";
        }
        if (move == SHIELD_BREAK && (foe.shieldShare() > .3 || s.blocking())) {
            return "shield " + Math.round(foe.shieldShare() * 100) + "% - axe first";
        }
        if ((move == WEB || move == CART) && foe.retreatShare() > .35) {
            return "they run - trap the ground";
        }
        if (!s.inReach()) return "out of reach - close in";
        if (s.aimError() > 8) return "crosshair off - steady the aim";
        if (move == MACE_SMASH || move == MACE_SWORD) return "mace beats their armour";
        return "best expected trade at " + String.format("%.1f", s.distance()) + "m";
    }

    /** The numbers behind the choice, for the Math tab. */
    static java.util.List<String> telemetry(Situation s, Learner learner) {
        double chance = Predict.hitChance(s.distance(), s.reach(), s.aimError(), s.targetSpeed());
        double dps = Predict.expectedDps(chance, 8, .7);
        double trade = Predict.trade(s.health(), s.theirDps(), s.theirHealth(), s.myDps(), 0);
        double swings = Predict.swingsToKill(s.theirHealth(), 8 * .7);
        double killThree = Predict.killProbability(chance, 3);
        double surviveTwo = Predict.survivalProbability(.6, 6, s.health(), 2);
        Foe.Snapshot foe = s.foe();
        String best = learner == null ? "-" : learner.best(context(s));
        return java.util.List.of(
            String.format("hit %.0f%%   aim %.1f deg   range %.2f / %.2f", chance * 100, s.aimError(), s.distance(), s.reach()),
            String.format("dps %.1f vs %.1f   trade %+.2f", dps, s.theirDps(), trade),
            String.format("kill in 3 swings %.0f%%   need %.0f swings", killThree * 100, swings),
            String.format("survive 2 hits %.0f%%   hp %.0f / %.0f", surviveTwo * 100, s.health(), s.maxHealth()),
            String.format(
                "foe shield %.2f±%.2f  crit %.2f  run %.2f",
                foe.shieldShare(),
                foe.uncertainty(),
                foe.critShare(),
                foe.retreatShare()
            ),
            String.format(
                "arms %d   best %s   context %s",
                learner == null ? 0 : learner.size(),
                best == null ? "-" : best,
                context(s)
            )
        );
    }
}
