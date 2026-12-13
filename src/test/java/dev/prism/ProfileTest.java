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
        var blocking = new ComboPlan(true, true, false, false, true, false);
        check(blocking.score(SHIELD_BREAK) > blocking.score(SWORD_COMBO));
        check(blocking.score(GUARD) > blocking.score(SHIELD));
        check(blocking.score(SHIELD) < blocking.score(SWORD_COMBO));
        var hurt = new ComboPlan(true, true, true, false, false, false);
        check(hurt.score(GAP) > hurt.score(MACE_SMASH));
        check(hurt.score(RETREAT) > hurt.score(GUARD));
        check(hurt.score(SHIELD) > 0);
        check(hurt.score(HEAL) > hurt.score(MACE_SMASH));
        check(hurt.score(TURTLE) > 0);
        var critical = new ComboPlan(true, true, true, true, false, false);
        check(critical.score(GAP) > critical.score(MACE_SMASH));
        check(critical.score(HEAL) > critical.score(SHIELD));
        check(critical.score(ESCAPE) > 0);
        check(critical.score(SWORD_COMBO) == 0);
        check(critical.score(MACE_SMASH) == 0);
        var weak = new ComboPlan(true, true, false, false, false, true);
        var healthy = new ComboPlan(true, true, false, false, false, false);
        check(healthy.score(HEAL) == 0);
        check(healthy.score(ESCAPE) == 0);
        check(healthy.score(WEB) > 0);
        check(weak.score(MACE_SMASH) > healthy.score(MACE_SMASH));
        check(healthy.score(OFFHAND) == 0);
        check(healthy.score(CART) > 0);
        var far = new ComboPlan(true, false, false, false, false, false);
        check(far.score(CRIT) == 0 && far.score(CART) > 0);
        var close = new ComboPlan(true, true, false, false, false, false);
        check(close.score(CRIT_CHAIN) > close.score(SWORD_COMBO));
        check(close.score(KNOCKBACK) > close.score(CROUCH));
        check(close.score(RETREAT) == 0);
        check(close.score(CRIT) < 1_000);
    }

    @Test
    void profile() throws Exception {
        var file = Files.createTempDirectory("prism").resolve("prism.properties");
        var fresh = new Profile(file);
        check(fresh.enabled.isEmpty() && fresh.auto && fresh.combo && fresh.walk && fresh.assist);
        check(fresh.handsFree && fresh.fast && fresh.hud);
        fresh.attacks();
        check(fresh.attacksReady() && !fresh.allReady());
        fresh.matchKit(move -> move == Move.WEB || move == Move.MACE_SMASH || move == Move.AUTO_SHIELD);
        check(fresh.enabled.contains(Move.WEB) && fresh.enabled.contains(Move.MACE_SMASH));
        check(fresh.enabled.contains(Move.AUTO_SHIELD) && fresh.enabled.contains(Move.WEB_ESCAPE));
        check(fresh.enabled.contains(AUTO_TOOL) && fresh.enabled.contains(WATER_MLG));
        check(fresh.enabled.contains(SWORD_COMBO) && fresh.enabled.contains(CART_COMBO));
        fresh.save();
        var loaded = new Profile(file);
        check(loaded.enabled.contains(MACE_SMASH) && loaded.enabled.contains(CART));
        check(loaded.auto && loaded.walk && loaded.combo && loaded.attacksReady());
        loaded.all();
        check(loaded.allReady() && loaded.enabled.contains(GAP) && loaded.enabled.contains(SHIELD));
        check(!loaded.enabled.contains(STRIKE));
        loaded.delay = 4;
        loaded.variation = 2;
        loaded.eatBelow = 70;
        loaded.fast = false;
        check(loaded.waitTicks() >= 4 && loaded.waitTicks() <= 6);
        loaded.save();
        var restored = new Profile(file);
        check(restored.allReady() && restored.delay == 4 && restored.variation == 2);
        check(!restored.fast);
        check(restored.eatBelow == 70);
        restored.hud = false;
        restored.save();
        check(!new Profile(file).hud);
        restored.allOff();
        check(!restored.auto && !restored.walk && !restored.handsFree && restored.enabled.isEmpty());
        check(restored.selected == null);
        restored.save();
        check(!new Profile(file).auto);
        Files.deleteIfExists(file);
    }

    @Test
    void brainOrdering() {
        check(Brain.choose(new Brain.Scene(true, false, false, false, false, true, true, false, false, 20), null) == Brain.Act.BREAKOUT);
        check(Brain.choose(new Brain.Scene(false, true, false, false, false, false, true, false, true, 20), null) == Brain.Act.MLG);
        check(Brain.choose(new Brain.Scene(false, false, true, false, false, true, true, false, false, 20), null) == Brain.Act.DODGE);
        check(Brain.choose(new Brain.Scene(false, false, false, true, false, false, true, false, false, 8), null) == Brain.Act.HEAL);
        check(Brain.choose(new Brain.Scene(false, false, false, true, true, true, true, false, false, 6), null) == Brain.Act.HEAL);
        check(Brain.choose(new Brain.Scene(false, false, false, false, false, true, true, false, false, 20), null) == Brain.Act.FIGHT);
        check(Brain.choose(new Brain.Scene(false, false, false, false, false, false, true, false, false, 20), null) == Brain.Act.CHASE);
        check(Brain.choose(new Brain.Scene(false, false, false, false, false, false, false, false, false, 20), null) == Brain.Act.IDLE);
        check(Brain.label(Brain.Act.BREAKOUT).equals("Breaking out"));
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
        check(engagement.tick(true, true, Engagement.KEEP * Engagement.KEEP + 1) == Engagement.State.WAIT);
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
