package dev.prism;

import static dev.prism.Move.*;

import java.nio.file.Files;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

public final class ProfileTest {

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    @Test
    void motion() {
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
        check(Motion.approach(3, false, 5));
        check(!Motion.approach(3, false, 25));
        check(Motion.approach(2.7, true, 0) && !Motion.approach(2.7, false, 0));
        check(!Motion.approach(2.2, true, 0));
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
    void scoring() {
        var blocking = new ComboPlan(true, true, false, true, false);
        check(blocking.score(SHIELD_BREAK) > blocking.score(SWORD_COMBO));
        check(blocking.score(GUARD) > blocking.score(SHIELD));
        check(blocking.score(SHIELD) < blocking.score(SWORD_COMBO));
        var hurt = new ComboPlan(true, true, true, false, false);
        check(hurt.score(GAP) > hurt.score(MACE_SMASH));
        check(hurt.score(RETREAT) > hurt.score(GUARD));
        check(hurt.score(SHIELD) > 0);
        var weak = new ComboPlan(true, true, false, false, true);
        var healthy = new ComboPlan(true, true, false, false, false);
        check(hurt.score(HEAL) > hurt.score(MACE_SMASH));
        check(hurt.score(TURTLE) > 0);
        check(healthy.score(HEAL) == 0);
        check(healthy.score(WEB) > 0);
        check(weak.score(MACE_SMASH) > healthy.score(MACE_SMASH));
        check(healthy.score(OFFHAND) == 0);
        check(healthy.score(CART) > 0);
        check(new ComboPlan(true, false, false, false, false).score(CRIT) == 0);
        var close = new ComboPlan(true, true, false, false, false);
        check(close.score(CRIT_CHAIN) > close.score(SWORD_COMBO));
        check(close.score(KNOCKBACK) > close.score(CROUCH));
        check(close.score(RETREAT) == 0);
        check(new ComboPlan(true, false, false, false, false).score(CART) > 0);
        check(new ComboPlan(false, true, false, true, false).score(CRIT) < 1_000);
    }

    @Test
    void rotation() {
        var plan = new ComboPlan(true, true, false, false, false);
        var enabled = EnumSet.of(SWORD_COMBO, CRIT, MACE_SMASH);
        var attempts = new EnumMap<Move, Integer>(Move.class);
        attempts.put(SWORD_COMBO, 5);
        check(plan.best(enabled, m -> true, attempts) == MACE_SMASH);
        attempts.put(MACE_SMASH, 12);
        check(plan.best(enabled, m -> true, attempts) == CRIT);
        attempts.put(CRIT, 14);
        check(plan.best(enabled, m -> true, attempts) == SWORD_COMBO);
        check(plan.best(enabled, m -> false, attempts) == null);
        check(plan.best(EnumSet.of(GAP), m -> true, attempts) == null);
        check(plan.best(EnumSet.of(OFFHAND), m -> true, attempts) == null);
    }

    @Test
    void profile() throws Exception {
        var file = Files.createTempDirectory("prism").resolve("prism.properties");
        var fresh = new Profile(file);
        check(fresh.enabled.isEmpty() && fresh.auto && fresh.combo && fresh.walk && fresh.assist);
        check(!fresh.handsFree && fresh.fast);
        fresh.attacks();
        check(fresh.attacksReady() && !fresh.allReady());
        fresh.matchKit(move -> move == Move.WEB || move == Move.MACE_SMASH || move == Move.AUTO_SHIELD);
        check(fresh.enabled.contains(Move.WEB) && fresh.enabled.contains(Move.MACE_SMASH));
        check(!fresh.enabled.contains(Move.AUTO_SHIELD));
        check(fresh.enabled.contains(SWORD_COMBO) && fresh.enabled.contains(CART_COMBO));
        fresh.save();
        var loaded = new Profile(file);
        check(loaded.enabled.contains(MACE_SMASH) && loaded.enabled.contains(CART));
        check(loaded.auto && loaded.walk && loaded.combo && loaded.attacksReady());
        loaded.all();
        check(loaded.allReady() && loaded.enabled.contains(GAP) && loaded.enabled.contains(SHIELD));
        loaded.delay = 4;
        loaded.variation = 2;
        loaded.fast = false;
        check(loaded.waitTicks() >= 4 && loaded.waitTicks() <= 6);
        loaded.save();
        var restored = new Profile(file);
        check(restored.allReady() && restored.delay == 4 && restored.variation == 2);
        check(!restored.fast);
        restored.allOff();
        check(!restored.auto && !restored.walk && !restored.handsFree && restored.enabled.isEmpty());
        check(restored.selected == null);
        restored.save();
        check(!new Profile(file).auto);
        Files.deleteIfExists(file);
    }

    @Test
    void engagementMemory() {
        var engagement = new Engagement();
        var first = new UUID(1, 2);
        var second = new UUID(3, 4);
        check(!engagement.active());
        engagement.aim(first);
        check(engagement.active() && engagement.matches(first) && !engagement.matches(second));
        engagement.aim(second);
        check(engagement.matches(second) && !engagement.matches(first));
        engagement.aim(first);
        for (int tick = 0; tick < Engagement.TICKS; tick++) {
            check(engagement.tick(false, false, 0) == Engagement.State.WAIT);
        }
        check(engagement.active());
        check(engagement.tick(false, false, 0) == Engagement.State.DROP);
        check(!engagement.active());
        engagement.aim(first);
        check(engagement.tick(true, true, 4) == Engagement.State.TRACK);
        check(engagement.tick(true, true, 100) == Engagement.State.WAIT);
        check(engagement.tick(true, true, 4) == Engagement.State.TRACK);
        check(engagement.tick(true, false, 4) == Engagement.State.WAIT);
        for (int tick = 0; tick < Engagement.TICKS; tick++) {
            check(engagement.tick(true, true, 4) != Engagement.State.DROP);
        }
        engagement.clear();
        check(!engagement.active());
    }

    @Test
    void cartGround() {
        check(CartSite.overlaps(new BlockPos(0, 0, 0), new AABB(.2, 0, .2, 1.8, 1.8, .8)));
        check(CartSite.overlaps(new BlockPos(0, 0, 0), new AABB(0, 0, 0, 1, 1, 1)));
        check(!CartSite.overlaps(new BlockPos(2, 0, 0), new AABB(0, 0, 0, 1, 2, 1)));
        check(!CartSite.overlaps(new BlockPos(0, 2, 0), new AABB(0, 0, 0, 1, 1, 1)));
        check(!CartSite.overlaps(new BlockPos(0, 0, 0), new AABB(-1, 0, 0, 0, 1, 1)));
    }
}
