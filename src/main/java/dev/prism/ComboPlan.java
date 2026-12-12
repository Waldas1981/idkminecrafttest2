package dev.prism;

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
        Move best = null;
        int highest = 0;
        for (Move m : enabled) {
            int score = score(m);
            if (score > highest && ready.test(m)) {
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
        if (stance != Stance.AIR || hurt || popped) return null;
        if (from == Move.W_TAP || from == Move.TOTEM_TAP) {
            return new ComboPlan(Stance.STILL, true, false, false, vulnerable, totem).best(
                enabled,
                m -> (m == Move.HIT_CRYSTAL || m == Move.DOUBLE || m == Move.BUTTERFLY) && ready.test(m)
            );
        }
        return from != Move.CHAIN && enabled.contains(Move.CHAIN) && ready.test(Move.CHAIN) ? Move.CHAIN : null;
    }
}
