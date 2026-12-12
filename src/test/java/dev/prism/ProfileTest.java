package dev.prism;

import static dev.prism.ComboPlan.Stance.*;
import static dev.prism.Move.*;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.EnumSet;

public final class ProfileTest {

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    private static void holdTests() {
        var hold = new TargetHold<Object>();
        Object first = new Object(),
            other = new Object();
        long tick = 50_000_000L;
        for (int i = 0; i < 60; i++) check(hold.progress(first, i * tick) < 100);
        check(hold.progress(other, 60 * tick) == 0);
        check(hold.progress(null, 61 * tick) == 0);
        check(hold.progress(other, 62 * tick) == 0);
        check(hold.progress(other, 122 * tick) == 0); // Client stalled.
        for (int i = 123; i < 182; i++) check(hold.progress(other, i * tick) < 100);
        check(hold.progress(other, 182 * tick) == 100 && hold.consumed());
        check(hold.progress(first, 183 * tick) == 0 && hold.consumed());
        hold.release();
        check(!hold.consumed() && hold.progress(first, 184 * tick) == 0);
        check(hold.progress(first, 185 * tick) > 0);
        hold.release();
        check(hold.progress(first, 186 * tick) == 0);
    }

    private static void motionTests() {
        check(Motion.yawError(179, -179) == 2 && Motion.yawError(-179, 179) == -2);
        var turn = Motion.turn(179, 0, -179, 0);
        check(turn.aligned() && turn.yaw() == 181);
        turn = Motion.turn(0, 0, 175, -120);
        check(!turn.aligned() && turn.yaw() == 27 && turn.pitch() == -19);
        for (int i = 0; i < 20; i++) {
            var next = Motion.turn(turn.yaw(), turn.pitch(), 175, -120);
            check(next.yaw() >= turn.yaw() && next.yaw() - turn.yaw() <= 27.001 && next.yaw() <= 175);
            check(next.pitch() <= turn.pitch() && turn.pitch() - next.pitch() <= 19.001 && next.pitch() >= -90);
            turn = next;
        }
        check(turn.aligned() && turn.yaw() == 175 && turn.pitch() == -90);
        check(Motion.turnCost(0, 0, 1) == 0);
        check(Motion.turnCost(0, 0, -1) == 1);
        check(Motion.turnCost(179, .01, -1) < .02);
        check(Motion.turnCost(-90, 1, 0) < Motion.turnCost(-90, -1, 0));
        check(Motion.approach(3, false, 5));
        check(!Motion.approach(3, false, 80));
        check(Motion.approach(2.7, true, 0) && !Motion.approach(2.7, false, 0));
        check(!Motion.approach(2.2, true, 0));
    }

    private static void comboTests() {
        check(ComboPlan.stance(true, 0, .01, .01) == STILL);
        check(ComboPlan.stance(true, 0, 0, .2) == MOVING);
        check(ComboPlan.stance(false, 1, 0, 0) == ComboPlan.Stance.AIR);
        check(ComboPlan.stance(true, 1, 0, 0) == LEDGE);
        var enabled = EnumSet.of(W_TAP, HIT_CRYSTAL, DOUBLE, LEDGING, CHAIN, GAP, ESCAPE);
        var still = new ComboPlan(STILL, true, false, false, false, false);
        var moving = new ComboPlan(MOVING, true, false, false, false, false);
        var vulnerable = new ComboPlan(STILL, true, false, false, true, false);
        var high = new ComboPlan(LEDGE, true, false, false, false, false);
        var airborne = new ComboPlan(ComboPlan.Stance.AIR, true, false, false, false, false);
        var critical = new ComboPlan(ComboPlan.Stance.AIR, true, true, false, false, false);
        check(still.best(enabled, m -> true) == HIT_CRYSTAL);
        check(still.best(enabled, m -> m == W_TAP) == W_TAP);
        check(still.best(enabled, m -> false) == null);
        var placements = EnumSet.of(CHAIN, DOUBLE_ANCHOR, BURST);
        check(still.best(placements, m -> true) == DOUBLE_ANCHOR);
        check(still.best(placements, m -> m != DOUBLE_ANCHOR) == BURST);
        check(still.best(placements, m -> m == CHAIN) == CHAIN);
        check(Arrays.equals(BURST.steps, new Step[] { Step.ANCHOR, Step.CHARGE, Step.DETONATE }));
        check(moving.best(enabled, m -> true) == W_TAP);
        check(vulnerable.best(enabled, m -> true) == DOUBLE);
        check(high.best(enabled, m -> true) == LEDGING);
        check(airborne.best(enabled, m -> true) == CHAIN);
        check(critical.best(enabled, m -> true) == ESCAPE);
        check(critical.best(enabled, m -> m != ESCAPE) == GAP);
        check(critical.follow(W_TAP, enabled, m -> true) == null);
        check(still.follow(W_TAP, enabled, m -> true) == null);
        check(airborne.follow(W_TAP, enabled, m -> true) == HIT_CRYSTAL);
        check(airborne.follow(HIT_CRYSTAL, enabled, m -> true) == CHAIN);
        check(airborne.follow(CHAIN, enabled, m -> true) == null);
        enabled.remove(CHAIN);
        check(airborne.follow(DOUBLE, enabled, m -> true) == null);
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("prism-test");
        var file = dir.resolve("profile.properties");
        try {
            comboTests();
            motionTests();
            holdTests();
            Profile p = new Profile(file);
            check(p.enabled.isEmpty() && p.selected == null && p.auto);
            int[] counts = new int[4];
            for (Move move : Move.values()) {
                counts[move.section]++;
                p.toggle(move);
                check(p.enabled.contains(move));
                if (move.passive()) check(p.selected == null);
                else check(p.selected == move);
                p.toggle(move);
                check(p.enabled.isEmpty() && p.selected == null);
            }
            check(Arrays.equals(counts, new int[] { 8, 8, 6, 10 }));
            p.toggle(Move.BLAST);
            p.toggle(Move.DOUBLE);
            p.toggle(Move.ESCAPE);
            check(p.nextAfter(Move.ESCAPE) == Move.DOUBLE);
            check(p.nextAfter(Move.DOUBLE) == Move.ESCAPE && p.selected == Move.ESCAPE);
            p.cycle();
            check(p.selected == Move.DOUBLE);
            p.toggle(Move.DOUBLE);
            check(p.selected == Move.ESCAPE);
            p.variation = 0;
            p.delay = 4;
            check(p.waitTicks() == 4 && p.save());
            check(new Profile(file).auto && new Profile(file).walk);
            p.combo = false;
            p.auto = false;
            check(p.save());
            Profile copy = new Profile(file);
            check(!copy.auto && !copy.combo);
            check(copy.enabled.equals(p.enabled) && copy.selected == p.selected && copy.waitTicks() == 4);
            Files.writeString(file, "delay=-1\nvariation=999\nBLAST=true\nselected=BLAST\n");
            copy = new Profile(file);
            check(!copy.auto && copy.nextAfter(null) == null);
            check(copy.selected == null && copy.delay == 1 && copy.variation == 5);
            for (int i = 0; i < 2000; i++) {
                int t = copy.waitTicks();
                check(t >= 1 && t <= 6);
            }
            copy.autoPlace();
            check(
                copy.auto &&
                    copy.combo &&
                    copy.enabled.containsAll(
                        EnumSet.of(
                            W_TAP,
                            HIT_CRYSTAL,
                            DOUBLE,
                            LEDGING,
                            CHAIN,
                            BURST,
                            DOUBLE_ANCHOR,
                            RAINBOW,
                            BLAST
                        )
                    )
            );
            check(copy.selected == Move.HIT_CRYSTAL);
            check(copy.placementReady() && copy.save() && new Profile(file).placementReady());
            copy.toggle(BURST);
            check(!copy.placementReady());
            copy.allOff();
            check(copy.enabled.isEmpty() && !copy.auto && !copy.combo && copy.selected == null);
            check(copy.save());
            Profile disabled = new Profile(file);
            check(
                !disabled.auto &&
                    !disabled.walk &&
                    !disabled.combo &&
                    disabled.enabled.isEmpty() &&
                    disabled.selected == null
            );
            check(
                !disabled.placementReady() && disabled.delay == copy.delay && disabled.variation == copy.variation
            );
            System.out.println("Motion, profile, combo and shutdown persistence tests passed");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
