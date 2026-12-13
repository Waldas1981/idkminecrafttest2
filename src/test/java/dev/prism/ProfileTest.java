package dev.prism;

import static dev.prism.Move.*;

import java.nio.file.Files;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

public final class ProfileTest {

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message + " -> " + condition);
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

    private static Planner.Situation scene(
        boolean hurt,
        boolean critical,
        boolean inReach,
        boolean blocking,
        double health,
        Foe.Snapshot foe
    ) {
        return new Planner.Situation(
            inReach ? 2.5 : 8,
            3.4,
            health,
            20,
            hurt,
            critical,
            inReach,
            blocking,
            2,
            .2,
            20,
            8,
            6,
            foe,
            new ComboPlan(true, inReach, hurt, critical, blocking, false)
        );
    }

    private static Move top(List<Planner.Ranked> ranked) {
        return ranked.get(0).move();
    }

    @Test
    void prediction() {
        double near = Predict.hitChance(1, 3.4, 0, 0);
        double far = Predict.hitChance(3, 3.4, 0, 0);
        check(near > far && far > 0);
        check(Predict.hitChance(4.2, 3.4, 0, 0) == 0);
        check(Predict.hitChance(2, 3.4, 10, 0) < Predict.hitChance(2, 3.4, 0, 0));
        check(Predict.hitChance(2, 3.4, 0, .5) < Predict.hitChance(2, 3.4, 0, 0));
        check(Predict.swingDamage(6, true) > Predict.swingDamage(6, false));
        check(Predict.surviveSeconds(20, 0) == 999);
        check(Predict.trade(20, 0, 20, 8, 0) > 0);
        check(Predict.trade(2, 12, 20, 2, 0) < 0);
    }

    @Test
    void planning() {
        var calm = Foe.Snapshot.UNKNOWN;
        check(top(Planner.rank(List.of(GAP, SWORD_COMBO), scene(false, false, true, false, 20, calm), null)) == SWORD_COMBO);
        check(top(Planner.rank(List.of(GAP, SWORD_COMBO), scene(true, false, true, false, 5, calm), null)) == GAP);
        var shielder = new Foe.Snapshot(.5, .8, .2, .2, 3, 40, .1);
        check(
            top(Planner.rank(List.of(SHIELD_BREAK, SWORD_COMBO), scene(false, false, true, true, 20, shielder), null)) ==
            SHIELD_BREAK
        );
        var runner = new Foe.Snapshot(.3, .1, .1, .7, 4, 40, .1);
        check(top(Planner.rank(List.of(WEB, SWORD_COMBO), scene(false, false, false, false, 20, runner), null)) == WEB);
        var ranked = Planner.rank(List.of(GAP, SWORD_COMBO), scene(true, false, true, false, 5, calm), null);
        check(ranked.get(0).score() > ranked.get(1).score());
        check(!ranked.get(0).reason().isEmpty());
    }

    @Test
    void learning() throws Exception {
        var learner = new Learner();
        check(learner.pick("ctx", List.of("A", "B"), 0) != null);
        for (int i = 0; i < 8; i++) learner.reward("ctx", "A", 1);
        for (int i = 0; i < 8; i++) learner.reward("ctx", "B", -1);
        check(learner.value("ctx", "A") > .9 && learner.value("ctx", "B") < -.9);
        check(learner.pick("ctx", List.of("A", "B"), 0).equals("A"));
        check(learner.pulls("ctx", "A") == 8);
        var file = Files.createTempDirectory("prism-learn").resolve("brain.properties");
        learner.save(file);
        var copy = new Learner();
        copy.load(file);
        check(Math.abs(copy.value("ctx", "A") - learner.value("ctx", "A")) < 1e-9);
        check(copy.pick("ctx", List.of("A", "B"), 0).equals("A"));
    }

    @Test
    void opponent() throws Exception {
        Foe.reset();
        var id = new UUID(9, 9);
        for (int i = 0; i < 40; i++) Foe.observe(id, false, true, false, false, 2.5);
        var shielding = Foe.of(id);
        check(shielding.shieldShare() > .6 && shielding.samples() >= 40, "shield " + shielding.shieldShare());
        for (int i = 0; i < 40; i++) Foe.observe(id, true, false, false, true, 6);
        var running = Foe.of(id);
        check(running.aggression() > .55 && running.retreatShare() > .55, "aggr " + running.aggression());
        check(!running.line().isEmpty());
        var file = Files.createTempDirectory("prism-foe").resolve("foes.properties");
        Foe.save(file);
        Foe.reset();
        Foe.load(file);
        var restored = Foe.of(id);
        check(restored.samples() >= 40 && restored.retreatShare() > .5, "restored " + restored.samples());
        Foe.reset();
    }

    @Test
    void bayes() {
        var beta = new Beta(2, 2);
        check(Math.abs(beta.mean() - .5) < 1e-9);
        for (int i = 0; i < 8; i++) beta.observe(true);
        check(beta.mean() > .8 && beta.sd() < .12);
        check(beta.lower(1) < beta.mean() && beta.upper(1) > beta.mean());
        double before = beta.mean();
        beta.decay(.5);
        check(beta.mean() < before && beta.mean() > .5);
        var random = new java.util.Random(7);
        double total = 0;
        for (int i = 0; i < 4000; i++) total += beta.sample(random);
        check(Math.abs(total / 4000 - beta.mean()) < .04);
        double draw = beta.sample(random);
        check(draw >= 0 && draw <= 1);
    }

    @Test
    void maths() {
        check(Predict.killProbability(.5, 3) > .8 && Predict.killProbability(0, 3) == 0);
        check(Predict.swingsToKill(20, 6) == 4 && Predict.swingsToKill(20, 0) == 999);
        check(Predict.expectedDps(.5, 6, 1) == 3);
        check(Predict.survivalProbability(.5, 6, 6, 1) == .5, "one hit survival");
        check(Predict.survivalProbability(.5, 6, 20, 2) == 1);
        check(Predict.binomial(4, 2) == 6 && Predict.binomial(4, 9) == 0);
        double t = Geometry.interceptTime(10, 0, 0, 0, 2);
        check(Math.abs(t - 5) < 1e-6);
        var lead = Geometry.lead(0, 0, 1, 0, 3);
        check(lead[0] == 3 && lead[1] == 0);
        check(Geometry.facing(0, 3, 0, 10) && !Geometry.facing(3, 0, 0, 10));
        check(Geometry.flankSign(3, 0, 0) == -1);
        var calm = Foe.Snapshot.UNKNOWN;
        var lines = Planner.telemetry(scene(false, false, true, false, 20, calm), null);
        check(lines.size() == 6 && lines.get(0).contains("%"));
    }

    @Test
    void learnerMath() {
        var learner = new Learner();
        for (int i = 0; i < 8; i++) learner.reward("c", "A", .6);
        check(learner.value("c", "A") > .59 && learner.winRate("c", "A") > .8, "win rate");
        for (int i = 0; i < 20; i++) learner.reward("c", "B", -1);
        check(learner.pick("c", List.of("A", "B"), 0).equals("A"));
        check(learner.best("c").equals("A"));
        check(learner.score("c", "A") > learner.value("c", "A"));
        var random = new java.util.Random(3);
        check(learner.pickThompson("c", List.of("A", "B"), random).equals("A"));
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
