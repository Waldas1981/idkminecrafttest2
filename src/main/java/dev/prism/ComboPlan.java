package dev.prism;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Scores enabled moves for the current opponent state, then rotates by attempt history. */
final class ComboPlan {

    private final boolean grounded, close, hurt, critical, blocking, weak;

    ComboPlan(boolean grounded, boolean close, boolean hurt, boolean critical, boolean blocking, boolean weak) {
        this.grounded = grounded;
        this.close = close;
        this.hurt = hurt;
        this.critical = critical;
        this.blocking = blocking;
        this.weak = weak;
    }

    Move best(Set<Move> enabled, Predicate<Move> ready, Map<Move, Integer> attempts) {
        Move best = null;
        int highest = 0;
        int oldest = Integer.MAX_VALUE;
        for (Move move : enabled) {
            int score = score(move);
            if (score == 0) continue;
            int last = move == Move.GAP ? -1 : attempts.getOrDefault(move, 0);
            if ((last < oldest || (last == oldest && score > highest)) && ready.test(move)) {
                oldest = last;
                highest = score;
                best = move;
            }
        }
        return best;
    }

    int score(Move move) {
        // Survive first: at low health or after a totem pops, only recovery counts.
        if (critical) {
            return switch (move) {
                case GAP -> 175;
                case HEAL -> 172;
                case RETREAT -> 168;
                case ESCAPE -> 162;
                case TURTLE -> 140;
                case GUARD, SHIELD -> 130;
                case CROUCH -> 60;
                default -> 0;
            };
        }
        return switch (move) {
            case GAP -> hurt ? 160 : 0;
            case HEAL -> hurt ? 155 : 0;
            case TURTLE -> hurt ? 130 : 0;
            case RETREAT -> hurt ? 150 : 0;
            case GUARD -> hurt ? 125 : blocking ? 85 : 20;
            case SHIELD -> hurt ? 120 : blocking ? 25 : 15;
            case SHIELD_BREAK -> blocking ? 165 : close ? 30 : 0;
            case MACE_SMASH -> close ? (weak ? 135 : 118) : 0;
            case MACE_SWORD -> close ? 112 : 0;
            case CRIT_CHAIN -> close ? (grounded ? 110 : 60) : 0;
            case KNOCKBACK -> close ? 108 : 0;
            case CRIT -> close ? (grounded ? 105 : 90) : 0;
            case SWORD_COMBO -> close ? (grounded ? 100 : 55) : 0;
            case BACKSTEP -> close ? 92 : 0;
            case STRAFE -> close ? 88 : 0;
            case CROUCH -> close ? 70 : 0;
            case WEB_HIT -> close ? 90 : 86;
            case WEB -> close ? 84 : 82;
            case TOTEM_TAP -> close ? 55 : 0;
            case CART_COMBO -> close ? 92 : 86;
            case CART -> close ? 80 : 84;
            default -> 0;
        };
    }
}
