package dev.prism;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Scores enabled moves for the current opponent state, then rotates by attempt history. */
final class ComboPlan {

    private final boolean grounded, close, hurt, blocking, weak;

    ComboPlan(boolean grounded, boolean close, boolean hurt, boolean blocking, boolean weak) {
        this.grounded = grounded;
        this.close = close;
        this.hurt = hurt;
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
        return switch (move) {
            case GAP -> hurt ? 150 : 0;
            case SHIELD -> hurt ? 120 : blocking ? 25 : 0;
            case SHIELD_BREAK -> blocking ? 160 : close ? 30 : 0;
            case MACE_SMASH -> close ? (weak ? 135 : 118) : 0;
            case MACE_SWORD -> close ? 112 : 0;
            case CRIT -> close ? (grounded ? 105 : 90) : 0;
            case SWORD_COMBO -> close ? (grounded ? 100 : 55) : 0;
            case SPRINT_RESET -> close ? (grounded ? 96 : 40) : 0;
            case TOTEM_HIT -> close ? 55 : 0;
            case CART_COMBO -> close ? 92 : 86;
            case CART -> close ? 80 : 84;
            default -> 0;
        };
    }
}
