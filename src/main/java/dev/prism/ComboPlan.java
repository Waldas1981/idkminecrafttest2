package dev.prism;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Pure scoring policy. A zero score means wait, not a low-priority action. */
record ComboPlan(Stance stance, boolean close, boolean hurt, boolean popped, boolean vulnerable, boolean totem) {
    enum Stance {
        STILL,
        MOVING,
        AIR,
        LEDGE,
    }

    static Stance stance(boolean grounded, double height, double dx, double dz) {
        if (!grounded) return Stance.AIR;
        if (height >= .9) return Stance.LEDGE;
        return dx * dx + dz * dz < .0025 ? Stance.STILL : Stance.MOVING;
    }

    Move best(Set<Move> enabled, Predicate<Move> ready) {
        return best(enabled, ready, Map.of());
    }

    // Untried moves go first, then least recently attempted. Urgent recovery can interrupt.
    Move best(Set<Move> enabled, Predicate<Move> ready, Map<Move, Integer> attempts) {
        Move best = null;
        int highest = 0;
        int oldest = Integer.MAX_VALUE;
        for (Move m : enabled) {
            int score = score(m);
            if (score == 0) continue;
            int last = switch (m) {
                case GAP, ESCAPE, POTION, BOTH -> -1;
                case GUARD -> hurt ? -1 : attempts.getOrDefault(m, 0);
                default -> attempts.getOrDefault(m, 0);
            };
            if ((last < oldest || (last == oldest && score > highest)) && ready.test(m)) {
                oldest = last;
                highest = score;
                best = m;
            }
        }
        return best;
    }

    private int score(Move m) {
        boolean still = stance == Stance.STILL;
        boolean air = stance == Stance.AIR;
        boolean ledge = stance == Stance.LEDGE;
        boolean melee = close && !air;
        return switch (m) {
            case ESCAPE -> hurt || popped ? 160 : 0;
            case GAP -> hurt ? 155 : 0;
            case POTION -> hurt ? 150 : 0;
            case BOTH -> hurt || popped ? 145 : 0;
            case GUARD -> hurt ? 140 : 25;
            case TIMING -> 135;
            case TH3BES -> ledge && totem ? 130 : 0;
            case LEDGING -> ledge ? 125 : 0;
            case CHAIN -> air ? 120 : totem ? 88 : 60;
            case DOUBLE -> !melee ? 0 : vulnerable || totem ? 115 : still ? 97 : 75;
            case HIT_CRYSTAL -> !melee ? 0 : still ? 105 : 90;
            case BUTTERFLY -> melee ? 94 : 0;
            case W_TAP -> !melee ? 0 : stance == Stance.MOVING ? 100 : 65;
            case TOTEM_TAP -> melee ? 63 : 0;
            case FACE -> air || ledge ? 98 : 81;
            case SAFE -> 78;
            case BURST -> still ? 74 : 72;
            case DOUBLE_ANCHOR -> still ? 77 : 49;
            case RAINBOW -> air ? 96 : 73;
            case DEBUFF -> close ? 42 : 0;
            case FIGHT -> 110;
            case FLASH, DIG_DOWN -> hurt ? 35 : 0;
            case AIR, TOP, BLOCK, CHEST -> 30;
            default -> 0;
        };
    }

    // A lifted target no longer needs a second opening swing.
    Move follow(Move from, Set<Move> enabled, Predicate<Move> ready) {
        return follow(from, enabled, ready, Map.of());
    }

    Move follow(Move from, Set<Move> enabled, Predicate<Move> ready, Map<Move, Integer> attempts) {
        if (stance != Stance.AIR || hurt || popped) return null;
        if (from == Move.W_TAP || from == Move.TOTEM_TAP) {
            return new ComboPlan(Stance.STILL, true, false, false, vulnerable, totem).best(
                enabled,
                m -> (m == Move.HIT_CRYSTAL || m == Move.DOUBLE || m == Move.BUTTERFLY) && ready.test(m),
                attempts
            );
        }
        return from != Move.CHAIN && enabled.contains(Move.CHAIN) && ready.test(Move.CHAIN) ? Move.CHAIN : null;
    }
}
