package dev.prism;

import static dev.prism.ComboPlan.Stance.*;
import static dev.prism.Move.*;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

public final class ProfileTest {

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    @Test
    void instantPickRay() {
        var eye = new Vec3(0, 1, 0);
        var far = new Vec3(0, 1, AutoAim.LOCK_RANGE);
        var player = new AABB(-.3, 0, 48, .3, 1.8, 48.6);
        double distance = AutoAim.hitDistance(eye, far, player);
        check(Math.abs(distance - 48 * 48) < 1e-6);
        check(AutoAim.hitDistance(eye, far, new AABB(-.3, 0, 8, .3, 1.8, 8.6)) < distance);
        check(Double.isInfinite(AutoAim.hitDistance(eye, new Vec3(0, 1, 15), player)));
        check(Double.isInfinite(AutoAim.hitDistance(eye, far, new AABB(1, 0, 5, 2, 2, 6))));
        check(Double.isInfinite(AutoAim.hitDistance(eye, far, new AABB(-1, 0, 65, 1, 2, 66))));
        check(AutoAim.hitDistance(eye, far, new AABB(-1, 0, -1, 1, 2, 1)) == 0);
    }

    @Test
    void stickyLock() {
        var lock = new TargetLock();
        UUID first = new UUID(1, 2), other = new UUID(3, 4);
        check(!lock.active());
        lock.select(first);
        for (int tick = 0; tick < 12000; tick++) {
            lock.select(other);
            check(!lock.matches(other));
        }
        check(lock.matches(new UUID(1, 2)));
        lock.clear();
        check(!lock.active() && !lock.matches(first));
        lock.select(other);
        check(lock.matches(other));
    }

    @Test
    void smoothTracking() {
        var turn = Motion.track(179, 0, -174, 12);
        check(turn.yaw() > 179 && turn.yaw() < 186 && turn.pitch() > 0 && turn.pitch() < 12);
        turn = Motion.track(0, 0, 100, -55);
        check(!turn.aligned() && Math.hypot(turn.yaw(), turn.pitch()) <= 18.001);
        for (int i = 0; i < 20; i++) {
            var next = Motion.track(turn.yaw(), turn.pitch(), 100, -55);
            check(next.yaw() >= turn.yaw() && next.yaw() <= 100);
            check(next.pitch() <= turn.pitch() && next.pitch() >= -55);
            turn = next;
        }
        check(turn.aligned() && turn.yaw() == 100 && turn.pitch() == -55);
    }

    @Test
    void motionTests() {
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

    @Test
    void comboTests() {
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
        var history = new EnumMap<Move, Integer>(Move.class);
        var rotation = EnumSet.of(HIT_CRYSTAL, DOUBLE, W_TAP, CHAIN, BLAST, LEDGING);
        int tick = 1;
        for (int round = 0; round < 3; round++) {
            for (Move expected : new Move[] { HIT_CRYSTAL, DOUBLE, W_TAP, CHAIN }) {
                Move next = still.best(rotation, m -> true, history);
                check(next == expected);
                history.put(next, tick++);
            }
        }
        check(high.best(rotation, m -> true, history) == LEDGING);
        check(still.best(rotation, m -> m != HIT_CRYSTAL, history) == DOUBLE);
        check(still.best(rotation, m -> false, history) == null);
        history.put(HIT_CRYSTAL, tick++);
        check(airborne.follow(W_TAP, rotation, m -> true, history) == DOUBLE);
        history.put(ESCAPE, tick++);
        check(critical.best(enabled, m -> true, history) == ESCAPE);
        history.clear();
        check(still.best(enabled, m -> true, history) == HIT_CRYSTAL);
        // With suitable conditions and recovery actions cooling down, every sequence gets a turn.
        var all = EnumSet.allOf(Move.class);
        var scenario = new ComboPlan(LEDGE, true, true, true, true, true);
        var recovery = EnumSet.of(GAP, POTION, GUARD, BOTH, ESCAPE);
        for (int n = 1; n <= 27; n++) {
            Move next = scenario.best(all, m -> !history.containsKey(m) || !recovery.contains(m), history);
            check(next != null && !next.passive() && !history.containsKey(next));
            history.put(next, n);
        }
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

    @Test
    void profilePersistence() throws Exception {
        var dir = Files.createTempDirectory("prism-test");
        var file = dir.resolve("profile.properties");
        try {
            Profile p = new Profile(file);
            check(p.enabled.isEmpty() && p.selected == null && p.auto);
            check(p.hitbox && p.canTrack(HIT_CRYSTAL) && p.canTrack(BURST));
            for (Move move : Move.values()) {
                check(p.canTrack(move) == !EnumSet.of(FLASH, ESCAPE, DIG_DOWN, FIGHT).contains(move));
            }
            p.hitbox = false;
            check(p.save() && !new Profile(file).hitbox && p.canTrack(ESCAPE));
            p.hitbox = true;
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
            check(!copy.auto && copy.hitbox && copy.nextAfter(null) == null);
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
            copy.allCombos();
            check(copy.allCombosReady() && copy.enabled.size() == 28 && copy.enabled.contains(BLAST));
            check(copy.save() && new Profile(file).allCombosReady());
            copy.toggle(BUTTERFLY);
            check(!copy.allCombosReady());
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
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
