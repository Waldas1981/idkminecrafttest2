package dev.prism;

import static dev.prism.Move.*;
import static dev.prism.Step.*;

import dev.prism.bridge.Clicks;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * One short weapon sequence at a time. It starts only while Attack is held and the
 * crosshair is on another player. Nothing is remembered after you look away.
 */
final class Runner {

    static final double REACH = 3.4;
    private final Profile profile;
    private final Set<KeyMapping> pressed = new HashSet<>();
    private final Engagement engagement = new Engagement();
    private final EnumMap<Move, Integer> used = new EnumMap<>(Move.class);
    private final EnumMap<Move, Integer> attempts = new EnumMap<>(Move.class);
    private int index, wait, ticks, cooldown, stalled, swapWait, sprintTries, critTries, shieldHold;
    private String lastPrompt;
    private boolean strafeRight;
    private Move running, lastMove;
    private Player target;
    private LocalPlayer owner;
    private BlockPos site;
    private Placement pendingBlock;
    private boolean consumeStarted, hadTotem, webFallback;
    private int popWindow;
    private int pendingUntil;
    private boolean sprinted;
    private static final Path BRAIN = Path.of("config", "prism.learning");
    private static final Path FOES = Path.of("config", "prism.opponents");
    private final Learner learner = new Learner();
    private String why, moveContext, foeLine = "";
    private List<String> mathLines = List.of();
    private double dealt, taken, lastMyHealth = -1, lastTargetHealth = -1, lastDistance = -1;
    private int saveTimer;
    private boolean hitWindow;
    private Brain.Act act = Brain.Act.IDLE;
    private int kills, deaths, webTries, toolSwaps, webEscapes, mineTries;
    private boolean breaking, dead;
    private UUID credited;

    Runner(Profile profile) {
        this.profile = profile;
        try {
            learner.load(BRAIN);
            Foe.load(FOES);
        } catch (RuntimeException e) {
            System.err.println("Prism: learning could not be restored");
        }
    }

    boolean automatic() {
        return running != null;
    }

    boolean engaged() {
        return engagement.active();
    }

    Player target() {
        return target;
    }

    Move move() {
        return running;
    }

    String phase() {
        if (!profile.auto) return "Paused";
        if (act == Brain.Act.BREAKOUT) return "Breaking out";
        if (act == Brain.Act.MLG) return "Water clutch";
        if (act == Brain.Act.DODGE) return "Dodging";
        if (!engagement.active()) return profile.handsFree ? "Scanning" : "Idle";
        if (act == Brain.Act.HEAL) return "Healing";
        if (running != null) return critical() ? "Recovering" : "Fighting";
        if (target != null && owner != null && owner.distanceToSqr(target) > REACH * REACH) return "Chasing";
        return "Ready";
    }

    Brain.Act act() {
        return act;
    }

    int kills() {
        return kills;
    }

    int deaths() {
        return deaths;
    }

    int toolSwaps() {
        return toolSwaps;
    }

    String line() {
        return lastPrompt;
    }

    String why() {
        return why;
    }

    String foeLine() {
        return foeLine;
    }

    List<String> mathLines() {
        return mathLines;
    }

    int learnedArms() {
        return learner.size();
    }

    private void finish(Minecraft mc) {
        if (running != null && profile.learning && moveContext != null) {
            double reward = Math.tanh((dealt * .5 - taken * .35) / 6.0);
            learner.reward(moveContext, running.name(), reward);
        }
        dealt = taken = 0;
        endWalk(mc);
        lastMove = running;
        running = null;
        index = 0;
        wait = 0;
        stalled = 0;
        consumeStarted = false;
        webFallback = false;
        pendingBlock = null;
        site = null;
        cooldown = profile.fast ? 0 : 4 + profile.waitTicks();
    }

    void pause(Minecraft mc) {
        stop(mc);
        owner = mc.player;
    }

    void shutdown(Minecraft mc) {
        pause(mc);
        saveBrain();
        engagement.clear();
        popWindow = 0;
        hadTotem = false;
        used.clear();
        attempts.clear();
        cooldown = 0;
        lastMove = null;
    }

    private void stop(Minecraft mc) {
        endWalk(mc);
        shieldHold = 0;
        release(mc);
        target = null;
        running = null;
        index = wait = stalled = 0;
        sprintTries = critTries = 0;
        pendingBlock = null;
        site = null;
        consumeStarted = false;
        webFallback = false;
        breaking = false;
        webTries = 0;
        mineTries = 0;
        dealt = taken = 0;
        lastMyHealth = lastTargetHealth = lastDistance = -1;
        why = null;
        act = Brain.Act.IDLE;
        lastPrompt = null;
    }

    private void say(Minecraft mc, String text) {
        if (text.equals(lastPrompt)) return;
        lastPrompt = text;
        Prism.notify(mc, text);
    }

    private void press(KeyMapping key) {
        if (!key.isDown()) {
            pressed.add(key);
            key.setDown(true);
        }
    }

    private void release(Minecraft mc) {
        if (mc == null) return;
        for (KeyMapping key : List.copyOf(pressed)) {
            if (key == mc.options.keyUp) continue;
            if (key == mc.options.keyUse && shieldHold > 0) continue;
            if (key == mc.options.keyAttack && breaking) continue;
            key.setDown(false);
            pressed.remove(key);
        }
    }

    private void endWalk(Minecraft mc) {
        if (mc == null) return;
        if (pressed.remove(mc.options.keyUp)) mc.options.keyUp.setDown(false);
        if (sprinted && owner != null) owner.setSprinting(false);
        sprinted = false;
    }

    // Hold a shield between moves when the player is close.
    private boolean guard(Minecraft mc) {
        if (!profile.enabled.contains(AUTO_SHIELD) || target == null || shieldHold > 0) return false;
        if (owner.distanceToSqr(target) > 9 || mc.options.keyUse.isDown()) return false;
        if (!equipAny(mc, Items.SHIELD)) return false;
        ((Clicks) (Object) mc).prism$use();
        press(mc.options.keyUse);
        shieldHold = 6;
        return true;
    }

    private BlockPos web(Minecraft mc) {
        var feet = owner.blockPosition();
        if (mc.level.getBlockState(feet).getBlock() == Blocks.COBWEB) return feet;
        if (mc.level.getBlockState(feet.above()).getBlock() == Blocks.COBWEB) return feet.above();
        return null;
    }

    // Swap to the fastest tool, face the block and mine it. Low health is no excuse:
    // a golden apple in hand cannot break a web, so the tool always comes first.
    private boolean escapeWeb(Minecraft mc, BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() != Blocks.COBWEB) return false;
        if (profile.enabled.contains(AUTO_TOOL) && !Tools.equip(mc, state)) {
            toolSwaps++;
            say(mc, "Tool: " + Tools.label(mc));
            return true;
        }
        AutoAim.faceBlock(owner, new Vec3(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
        if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
            // Standing inside the web puts the eye inside it, so the crosshair never hits.
            // After a moment, drive the break directly instead of staring at it.
            if (++mineTries > 30) {
                mc.gameMode.startDestroyBlock(pos, Direction.UP);
                mc.gameMode.continueDestroyBlock(pos, Direction.UP);
                breaking = true;
                say(mc, "Mining the web directly");
                return true;
            }
            say(mc, "Breaking cobweb");
            return true;
        }
        mineTries = 0;
        press(mc.options.keyAttack);
        breaking = true;
        say(mc, "Breaking cobweb with " + Tools.label(mc));
        return true;
    }

    void tick(Minecraft mc) {
        try {
            run(mc);
        } catch (RuntimeException e) {
            // A single bad frame must never take the game down.
            System.err.println("Prism: recovered from a tick failure");
            e.printStackTrace();
            try {
                stop(mc);
            } catch (RuntimeException ignored) {}
        }
    }

    private void run(Minecraft mc) {
        ticks++;
        if (profile.enabled.isEmpty()) {
            if (owner != null) pause(mc);
            return;
        }
        if (owner != mc.player) {
            pause(mc);
            owner = mc.player;
        }
        release(mc);
        if (!profile.auto || owner.isCreative() || owner.isSpectator()) {
            stop(mc);
            return;
        }
        var offhand = owner.getOffhandItem();
        if (hadTotem && offhand.isEmpty()) popWindow = 80;
        hadTotem = offhand.getItem() == Items.TOTEM_OF_UNDYING;
        if (popWindow > 0) popWindow--;
        breaking = false;
        if (profile.auto && profile.enabled.contains(WEB_ESCAPE)) {
            BlockPos stuck = web(mc);
            if (stuck != null) {
                // A half-eaten apple is worse than a slow escape: finish the heal first.
                if (hurt() && consuming(mc)) {
                    press(mc.options.keyUse);
                    say(mc, "Finishing the heal, then breaking out");
                    act = Brain.Act.BREAKOUT;
                    return;
                }
                running = null;
                index = wait = stalled = 0;
                shieldHold = 0;
                pendingBlock = null;
                site = null;
                release(mc);
                breaking = true;
                mineTries = 0;
                if (webTries++ == 0) webEscapes++;
                escapeWeb(mc, stuck);
                act = Brain.Act.BREAKOUT;
                return;
            }
            webTries = 0;
        }
        if (profile.auto && profile.enabled.contains(WATER_MLG) && clutch(mc)) {
            act = Brain.Act.MLG;
            return;
        }
        if (swapWait > 0) swapWait--;
        if (shieldHold > 0 && --shieldHold == 0) {
            if (pressed.remove(mc.options.keyUse)) mc.options.keyUse.setDown(false);
        }
        if (profile.enabled.contains(OFFHAND)) equipOffhand(mc);
        if (target != null && (!target.isAlive() || target.isRemoved())) {
            if (credited == null || !credited.equals(target.getUUID())) {
                credited = target.getUUID();
                kills++;
                say(mc, "Kill counted");
            }
        }
        if (owner.isDeadOrDying()) {
            if (!dead) {
                dead = true;
                deaths++;
            }
        } else dead = false;
        Player seen = AutoAim.crosshairTarget(mc);
        if (seen != null) engagement.aim(seen.getUUID());
        boolean held = profile.handsFree || mc.options.keyAttack.isDown();
        if (!held) {
            engagement.clear();
            stop(mc);
            return;
        }
        if (!engagement.active() && profile.handsFree) {
            Player weakest = AutoAim.weakest(mc, AutoAim.SCAN);
            if (weakest != null) engagement.aim(weakest.getUUID());
        }
        if (!engagement.active()) {
            stop(mc);
            return;
        }
        Player remembered = seen;
        if (remembered == null) {
            for (Player other : mc.level.players()) {
                if (engagement.matches(other.getUUID())) {
                    remembered = other;
                    break;
                }
            }
        }
        boolean eligible = remembered != null && AutoAim.opponent(owner, remembered);
        double distance = eligible ? owner.distanceToSqr(remembered) : Double.MAX_VALUE;
        Engagement.State state = engagement.tick(remembered != null, eligible, distance);
        if (state == Engagement.State.DROP) {
            say(mc, "Lost the player");
            stop(mc);
            return;
        }
        if (remembered == null || !eligible) {
            stop(mc);
            return;
        }
        // Too far to hit, but still remembered: keep chasing instead of giving up.
        if (state == Engagement.State.WAIT) {
            target = remembered;
            if (profile.assist) AutoAim.track(owner, target);
            autoMove(mc);
            say(mc, "Chasing " + remembered.getName().getString());
            return;
        }
        if (remembered != target) {
            stop(mc);
            target = remembered;
        }
        observe(mc);
        if (profile.assist) {
            boolean head =
                running == CRIT || running == CRIT_CHAIN || running == MACE_SMASH || running == MACE_SWORD;
            double speed = Math.hypot(target.getDeltaMovement().x, target.getDeltaMovement().z);
            if (speed > .12 && owner.distanceToSqr(target) > 16) AutoAim.trackLead(owner, target, 2);
            else if (head) AutoAim.trackHead(owner, target);
            else AutoAim.track(owner, target);
        }
        act = Brain.choose(scene(mc), act);
        autoMove(mc);
        if (running == null) {
            if (cooldown > 0) {
                cooldown--;
                guard(mc);
                return;
            }
            // Recovery moves do not need reach, so low health still heals or backs off.
            boolean far = owner.distanceToSqr(target) > REACH * REACH;
            if (far && !hurt()) {
                say(mc, "Closing distance");
                guard(mc);
                return;
            }
            running = choose(mc, far, act == Brain.Act.HEAL);
            if (running == null) {
                cooldown = 3;
                guard(mc);
                return;
            }
            index = 0;
            wait = 0;
            stalled = 0;
            site = null;
            pendingBlock = null;
            if (running != STRIKE) attempts.put(running, ticks);
            lastPrompt = null;
            say(mc, running.label);
        }
        Move move = running;
        if (!profile.enabled.contains(move) && move != STRIKE) {
            finish(mc);
            return;
        }
        if (index == move.steps.length) {
            finish(mc);
            return;
        }
        if (pendingBlock != null) {
            if (!pendingBlock.confirmed(mc)) {
                if (ticks >= pendingUntil) {
                    say(mc, "Rail did not appear");
                    used.put(move, ticks + 20);
                    finish(mc);
                }
                return;
            }
            pendingBlock = null;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Step step = move.steps[index];
        String prompt = perform(mc, move, step);
        if (prompt != null) {
            int limit = step == EAT || step == DRINK ? 140 : 40;
            if (++stalled >= limit) {
                used.put(move, ticks + 20);
                say(mc, prompt);
                finish(mc);
            } else say(mc, move.label + " / " + prompt);
            return;
        }
        stalled = 0;
        sprintTries = critTries = 0;
        consumeStarted = false;
        lastPrompt = null;
        index++;
        wait = switch (step) {
            case HIT, SPRINT_HIT -> profile.fast ? 0 : profile.waitTicks();
            case JUMP -> 2;
            case STEP_BACK -> 3;
            case STEP_SIDE -> 1;
            case STEP_SNEAK -> 2;
            case RAISE_SHIELD -> 5;
            case STEP_AWAY -> 2;
            default -> profile.waitTicks();
        };
        if (index == move.steps.length) {
            used.put(move, ticks + 12);
            finish(mc);
        }
    }

    private Move choose(Minecraft mc, boolean far, boolean heal) {
        Loadout kit = new Loadout(mc);
        if (profile.combo) {
            Planner.Situation situation = situation(mc);
            List<Move> candidates = new ArrayList<>();
            for (Move move : profile.enabled) {
                if (move.passive() || move.internal()) continue;
                if ((far || heal) && !recovery(move)) continue;
                if (used.getOrDefault(move, 0) > ticks) continue;
                if (!kit.ready(move)) continue;
                candidates.add(move);
            }
            if (candidates.isEmpty()) return !far && kit.ready(STRIKE) ? STRIKE : null;
            List<Planner.Ranked> ranked = Planner.rank(candidates, situation, profile.learning ? learner : null);
            Planner.Ranked top = ranked.get(0);
            // A little unpredictability: sometimes take a near-equal second choice.
            if (ranked.size() > 1 && ThreadLocalRandom.current().nextDouble() < .12) {
                Planner.Ranked second = ranked.get(1);
                if (second.score() > top.score() * .9) top = second;
            }
            why = top.reason();
            moveContext = Planner.context(situation);
            mathLines = Planner.telemetry(situation, profile.learning ? learner : null);
            return top.move();
        }
        Move candidate = lastMove == null ? profile.selected : profile.nextAfter(lastMove);
        for (int i = 0; candidate != null && i < profile.enabled.size(); i++) {
            if ((!far || recovery(candidate)) && (!heal || recovery(candidate)) && used.getOrDefault(candidate, 0) <= ticks) {
                why = "fixed order";
                moveContext = "fixed";
                return candidate;
            }
            candidate = profile.nextAfter(candidate);
        }
        if (!far && kit.ready(STRIKE)) return STRIKE;
        return null;
    }

    private Planner.Situation situation(Minecraft mc) {
        double distance = Math.sqrt(owner.distanceToSqr(target));
        Foe.Snapshot foe = Foe.of(target.getUUID());
        double speed = Math.hypot(target.getDeltaMovement().x, target.getDeltaMovement().z);
        double theirDps = 6.0 * (.4 + foe.aggression());
        return new Planner.Situation(
            distance,
            REACH,
            owner.getHealth(),
            owner.getMaxHealth(),
            hurt(),
            critical(),
            distance <= REACH,
            target.isBlocking(),
            AutoAim.aimError(owner, target),
            speed,
            target.getHealth(),
            8.0,
            theirDps,
            foe,
            plan()
        );
    }

    private void observe(Minecraft mc) {
        if (target == null || owner == null) return;
        double mine = owner.getHealth(), theirs = target.getHealth();
        if (lastMyHealth >= 0 && mine < lastMyHealth) {
            taken += lastMyHealth - mine;
            hitWindow = true;
        }
        if (lastTargetHealth >= 0 && theirs < lastTargetHealth) dealt += lastTargetHealth - theirs;
        double distance = Math.sqrt(owner.distanceToSqr(target));
        if (ticks % 4 == 0) {
            Foe.observe(
                target.getUUID(),
                hitWindow,
                target.isBlocking(),
                !target.onGround(),
                lastDistance > 0 && distance > lastDistance + .05,
                distance
            );
            hitWindow = false;
            foeLine = Foe.of(target.getUUID()).line();
        }
        lastDistance = distance;
        lastMyHealth = mine;
        lastTargetHealth = theirs;
        if (++saveTimer >= 1200) {
            saveTimer = 0;
            saveBrain();
        }
    }

    private void saveBrain() {
        try {
            learner.save(BRAIN);
            Foe.save(FOES);
        } catch (RuntimeException e) {
            System.err.println("Prism: learning could not be saved");
        }
    }

    // Low health or a freshly popped totem means recovery takes priority over attacking.
    private boolean critical() {
        return popWindow > 0 || owner.getHealth() <= owner.getMaxHealth() * .35f;
    }

    // Hearts scanned against the configured eat threshold.
    private boolean hurt() {
        return owner.getHealth() <= owner.getMaxHealth() * profile.eatBelow / 100f;
    }

    private static boolean recovery(Move move) {
        return (
            move == GAP ||
            move == HEAL ||
            move == TURTLE ||
            move == ESCAPE ||
            move == RETREAT ||
            move == SHIELD ||
            move == GUARD
        );
    }

    private ComboPlan plan() {
        return new ComboPlan(
            target.onGround(),
            owner.distanceToSqr(target) <= REACH * REACH,
            hurt(),
            critical(),
            target.isBlocking(),
            target.getHealth() <= 10
        );
    }

    // Hands-free movement: close in, space at low health, circle in reach, jump obstacles.
    private boolean minecart(Minecraft mc) {
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == owner || entity instanceof Player || !entity.isAlive() || entity.isRemoved()) continue;
            // Minecarts are small, low entities; items are far smaller and mobs are taller.
            var box = entity.getBoundingBox();
            if (box.getXsize() < .6 || box.getYsize() > 1.2) continue;
            if (entity.distanceToSqr(owner) < 16) return true;
        }
        return false;
    }

    // Water bucket under the feet during a long fall.
    private boolean clutch(Minecraft mc) {
        if (owner.onGround() || owner.isInWater() || owner.isInLava() || owner.fallDistance < 3f) return false;
        if (!Tools.has(mc, Items.WATER_BUCKET)) return false;
        var below = owner.blockPosition().below();
        var face = Placement.trace(mc, below, true);
        if (face == null) return false;
        if (!AutoAim.faceBlock(owner, face.getLocation())) return false;
        if (!mc.gameMode.useItemOn(owner, InteractionHand.MAIN_HAND, face).consumesAction()) return false;
        say(mc, "Water clutch");
        return true;
    }

    private boolean consuming(Minecraft mc) {
        if (!owner.isUsingItem()) return false;
        var item = owner.getUseItem().getItem();
        return item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE || item == Items.POTION;
    }

    private Brain.Scene scene(Minecraft mc) {
        boolean falling =
            !owner.onGround() && !owner.isInWater() && !owner.isInLava() && owner.fallDistance > 3f;
        return new Brain.Scene(
            web(mc) != null,
            falling,
            minecart(mc),
            hurt(),
            critical(),
            target != null && owner.distanceToSqr(target) <= REACH * REACH,
            target != null,
            target != null && target.isBlocking(),
            Tools.has(mc, Items.WATER_BUCKET),
            owner.getHealth()
        );
    }

    // Vegetation in the way is mined with the best tool instead of walked into.
    private boolean blocked(Minecraft mc) {
        if (!profile.enabled.contains(PATH_CLEAR)) return false;
        if (!owner.horizontalCollision || !owner.onGround()) return false;
        var front = owner.getDirection();
        for (int dy = 0; dy <= 1; dy++) {
            var pos = owner.blockPosition().above(dy).relative(front);
            if (!Tools.soft(mc, pos)) continue;
            var state = mc.level.getBlockState(pos);
            if (profile.enabled.contains(AUTO_TOOL) && !Tools.equip(mc, state)) {
                toolSwaps++;
                return true;
            }
            AutoAim.faceBlock(owner, new Vec3(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
            if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
                say(mc, "Aim at leaves");
                return true;
            }
            press(mc.options.keyAttack);
            breaking = true;
            say(mc, "Clearing the path");
            return true;
        }
        return false;
    }

    private void autoMove(Minecraft mc) {
        if (!profile.walk || target == null || owner == null) return;
        if (act == Brain.Act.DODGE || minecart(mc)) {
            if (Footing.clear(mc, true)) press(mc.options.keyDown);
            say(mc, "TNT minecart - backing off");
            return;
        }
        if (blocked(mc)) return;
        if (act == Brain.Act.HEAL) {
            if (owner.distanceToSqr(target) < 36 && Footing.clear(mc, true)) press(mc.options.keyDown);
            return;
        }
        double distance = Math.hypot(target.getX() - owner.getX(), target.getZ() - owner.getZ());
        boolean forward = false, backward = false, left = false, right = false;
        if (critical()) {
            backward = distance < 5.5 && Footing.clear(mc, true) && !mc.options.keyUp.isDown();
        } else if (distance > 2.5) {
            forward = Footing.clear(mc, false) && !mc.options.keyDown.isDown();
        } else if (distance < 1.2) {
            backward = Footing.clear(mc, true);
        } else if (Footing.clear(mc, false)) {
            // Circle toward the side they are not facing, flipping every two seconds.
            int sign = Geometry.flankSign(
                owner.getX() - target.getX(),
                owner.getZ() - target.getZ(),
                target.getYRot()
            );
            if ((ticks / 40) % 2 == 1) sign = -sign;
            left = sign > 0;
            right = !left;
        }
        if (forward) {
            press(mc.options.keyUp);
            if (!owner.isSprinting()) {
                owner.setSprinting(true);
                sprinted = true;
            }
        } else if (pressed.remove(mc.options.keyUp)) mc.options.keyUp.setDown(false);
        if (backward) press(mc.options.keyDown);
        if (left) press(mc.options.keyLeft);
        if (right) press(mc.options.keyRight);
        if (owner.onGround() && (owner.horizontalCollision || target.getY() - owner.getY() > .8)) {
            press(mc.options.keyJump);
        }
    }

    private boolean equipOffhand(Minecraft mc) {
        var player = mc.player;
        if (player.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING) return true;
        if (
            swapWait > 0 ||
            player.containerMenu != player.inventoryMenu ||
            !player.containerMenu.getCarried().isEmpty()
        ) return false;
        for (int slot = 35; slot >= 0; slot--) {
            if (player.getInventory().getItem(slot).getItem() != Items.TOTEM_OF_UNDYING) continue;
            if (slot == player.getInventory().getSelectedSlot()) continue;
            mc.gameMode.handleContainerInput(
                player.containerMenu.containerId,
                slot < 9 ? 36 + slot : slot,
                40,
                ContainerInput.SWAP,
                player
            );
            swapWait = profile.waitTicks() + 1;
            return true;
        }
        return false;
    }

    private boolean select(Predicate<ItemStack> matches) {
        if (matches.test(owner.getMainHandItem())) return true;
        var inv = owner.getInventory();
        for (int i = 0; i < 9; i++) if (matches.test(inv.getItem(i))) {
            inv.setSelectedSlot(i);
            return matches.test(owner.getMainHandItem());
        }
        return false;
    }

    private boolean material(Minecraft mc, Item item) {
        return restock(mc, s -> s.getItem() == item);
    }

    private boolean restock(Minecraft mc, Predicate<ItemStack> matches) {
        if (select(matches)) return true;
        if (owner.containerMenu != owner.inventoryMenu || !owner.containerMenu.getCarried().isEmpty()) {
            return false;
        }
        var inv = owner.getInventory();
        for (int source = 9; source < 36; source++) {
            if (!matches.test(inv.getItem(source))) continue;
            for (int dest = 0; dest < 9; dest++) {
                if (!inv.getItem(dest).isEmpty()) continue;
                mc.gameMode.handleContainerInput(
                    owner.inventoryMenu.containerId,
                    source,
                    dest,
                    ContainerInput.SWAP,
                    owner
                );
                return select(matches);
            }
            // No empty slot: replace the held slot as a last resort.
            mc.gameMode.handleContainerInput(
                owner.inventoryMenu.containerId,
                source,
                inv.getSelectedSlot(),
                ContainerInput.SWAP,
                owner
            );
            return select(matches);
        }
        return false;
    }

    private boolean equipAny(Minecraft mc, Item... choices) {
        return restock(mc, s -> {
            for (Item item : choices) if (s.getItem() == item) return true;
            return false;
        });
    }

    private Entity cart(Minecraft mc) {
        if (site == null) return null;
        var pos = site.above();
        Entity best = null;
        double nearest = 4.0;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == owner || entity instanceof Player || !entity.isAlive() || entity.isRemoved()) continue;
            double distance = entity.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
            if (distance < nearest) {
                nearest = distance;
                best = entity;
            }
        }
        return best;
    }

    // null advances the sequence; otherwise wait for the indicated aim, item or state.
    private String perform(Minecraft mc, Move move, Step step) {
        var p = mc.player;
        var clicks = (Clicks) (Object) mc;
        switch (step) {
            case HIT, SPRINT_HIT -> {
                if (!(mc.hitResult instanceof EntityHitResult hit) || hit.getEntity() != target) {
                    return "Aim at player";
                }
                boolean crit = move == CRIT || move == MACE_SMASH || move == MACE_SWORD;
                if (crit && (p.onGround() || p.fallDistance <= 0f)) return "Wait for fall";
                // A sprint cannot persist while standing still; fall back to a normal swing.
                if (crit && p.isSprinting() && critTries < 3) {
                    p.setSprinting(false);
                    sprinted = false;
                    critTries++;
                    return "Steady for crit";
                }
                if (step == SPRINT_HIT && !p.isSprinting() && sprintTries < 6) {
                    p.setSprinting(true);
                    sprinted = true;
                    press(mc.options.keyUp);
                    sprintTries++;
                    return "Sprinting";
                }
                if (p.getAttackStrengthScale(0.5f) < 0.95f) return "Recovering";
                clicks.prism$attack();
                if (pressed.remove(mc.options.keyUp)) mc.options.keyUp.setDown(false);
            }
            case JUMP -> {
                if (!p.onGround()) return "Wait for ground";
                press(mc.options.keyJump);
            }
            case FALL -> {
                if (p.onGround() || p.fallDistance <= 0f) return "Wait for fall";
            }
            case SWITCH_SWORD -> {
                if (!restock(mc, Loadout::sword)) return "Need sword";
            }
            case SWITCH_MACE -> {
                if (!restock(mc, s -> s.getItem() == Items.MACE)) return "Need mace";
            }
            case SWITCH_AXE -> {
                if (!restock(mc, Loadout::axe)) return "Need axe";
            }
            case TOTEM -> {
                if (!equipOffhand(mc)) return "Need a totem in your inventory";
            }
            case RAISE_SHIELD -> {
                if (!equipAny(mc, Items.SHIELD)) return "Need shield";
                clicks.prism$use();
                press(mc.options.keyUse);
                shieldHold = 5;
            }
            case STEP_BACK -> {
                if (!Footing.clear(mc, true)) return "No room behind";
                press(mc.options.keyDown);
            }
            case STEP_SIDE -> {
                strafeRight = !strafeRight;
                press(strafeRight ? mc.options.keyRight : mc.options.keyLeft);
            }
            case STEP_SNEAK -> press(mc.options.keyShift);
            case STEP_AWAY -> {
                if (owner.distanceToSqr(target) > 25) return null;
                if (!Footing.clear(mc, true)) return "No room behind";
                press(mc.options.keyDown);
                return "Backing off";
            }
            case PEARL -> {
                if (!material(mc, Items.ENDER_PEARL)) return "Need pearl";
                if (target != null && !AutoAim.faceEscape(p, target)) return "Turning away";
                else if (target == null && !AutoAim.faceDown(p)) return "Looking down";
                clicks.prism$use();
            }
            case EAT, DRINK -> {
                boolean eat = step == EAT;
                String label = eat ? "Eating" : "Drinking";
                if (!consumeStarted) {
                    boolean ready = eat
                        ? equipAny(mc, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE)
                        : restock(mc, s -> Loadout.potion(s, move == TURTLE));
                    if (!ready) return eat ? "Need apple" : "Need potion";
                    if (owner.isUsingItem()) return "Busy";
                    clicks.prism$use();
                    press(mc.options.keyUse);
                    consumeStarted = true;
                    return label;
                }
                if (owner.isUsingItem()) {
                    press(mc.options.keyUse);
                    return label;
                }
                consumeStarted = false;
            }
            case PLACE_RAIL -> {
                if (site == null) site = CartSite.find(mc, target);
                if (site == null) return "Need clear ground";
                if (!material(mc, Items.RAIL)) return "Need rails";
                var face = Placement.trace(mc, site, true);
                if (face == null) return "Turn to the ground";
                if (!AutoAim.faceBlock(p, face.getLocation())) return "Turning to ground";
                if (!mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, face).consumesAction()) {
                    return "Rail refused";
                }
                pendingBlock = new Placement(site.above(), Blocks.RAIL);
                pendingUntil = ticks + 20;
            }
            case PLACE_WEB -> {
                // Cobwebs have no collision, so the block under the player is a valid site.
                if (webFallback) {
                    if (site == null) site = CartSite.find(mc, target);
                } else site = CartSite.findFeet(mc, target);
                if (site == null && !webFallback) {
                    webFallback = true;
                    site = CartSite.find(mc, target);
                }
                if (site == null) return "Need clear ground";
                if (!material(mc, Items.COBWEB)) return "Need cobwebs";
                var face = Placement.trace(mc, site, true);
                if (face == null) return "Turn to the ground";
                if (!AutoAim.faceBlock(p, face.getLocation())) return "Turning to ground";
                if (!mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, face).consumesAction()) {
                    if (!webFallback) {
                        webFallback = true;
                        site = null;
                        return "Trying ground beside";
                    }
                    return "Web refused";
                }
                pendingBlock = new Placement(site.above(), Blocks.COBWEB);
                pendingUntil = ticks + 20;
            }
            case PLACE_CART -> {
                if (site == null) return "No rail";
                var pos = site.above();
                if (mc.level.getBlockState(pos).getBlock() != Blocks.RAIL) return "Waiting for rail";
                if (!material(mc, Items.TNT_MINECART)) return "Need TNT minecart";
                var face = Placement.trace(mc, pos, .1, false);
                if (face == null) return "Aim at rail";
                if (!AutoAim.faceBlock(p, face.getLocation())) return "Turning to rail";
                if (!mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, face).consumesAction()) {
                    return "Minecart refused";
                }
            }
            case IGNITE_CART -> {
                Entity cart = cart(mc);
                if (cart == null) return "Waiting for minecart";
                if (!AutoAim.faceEntity(p, cart)) return "Turning to minecart";
                if (!(mc.hitResult instanceof EntityHitResult hit) || hit.getEntity() != cart) {
                    return "Aim at minecart";
                }
                clicks.prism$attack();
            }
        }
        return null;
    }
}
