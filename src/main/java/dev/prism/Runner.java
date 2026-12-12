package dev.prism;

import static dev.prism.Move.*;
import static dev.prism.Step.*;

import dev.prism.bridge.Clicks;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;

/** One crosshair-driven sequence at a time. No synthetic targets or custom packets. */
final class Runner {

    private final Profile profile;
    private final Set<KeyMapping> pressed = new HashSet<>();
    private int index, wait, swapWait, clock, popWindow, airTicks;
    private boolean hadTotem;
    private Player target;
    // Separate from the current move: finishing a combo does not authorize a new opponent.
    private Player locked;
    private final TargetLock selection = new TargetLock();
    private BlockPos digAt, anchor, base;
    private LocalPlayer owner;
    private Move running, lastAuto;
    private AutoAim aim;
    private Placement pending;
    private int pendingUntil;
    private int stalled, cooldown;
    private boolean walking, primed, targetTotem, startedSprint, turningForBlock;
    private final EnumMap<Move, Integer> used = new EnumMap<>(Move.class);
    // Per-lock history is separate from item/action cooldowns, which survive retargeting.
    private final EnumMap<Move, Integer> attempts = new EnumMap<>(Move.class);
    private int ticks;

    boolean automatic() {
        return running != null;
    }

    private void finishAuto() {
        lastAuto = running;
        cooldown = 4 + profile.waitTicks();
        stop();
    }

    private ComboPlan situation(Player other) {
        return new ComboPlan(
            ComboPlan.stance(
                other.onGround(),
                other.getY() - owner.getY(),
                other.getX() - other.xo,
                other.getZ() - other.zo
            ),
            owner.distanceToSqr(other) <= 3.3 * 3.3,
            owner.getHealth() <= owner.getMaxHealth() / 2,
            popWindow > 0,
            other.getHealth() <= 14,
            holdingTotem(other)
        );
    }

    private Move choose(Minecraft mc, Player other) {
        if (profile.combo) {
            Loadout kit = new Loadout(mc, other);
            return situation(other).best(
                profile.enabled,
                m -> profile.canTrack(m) && used.getOrDefault(m, 0) <= ticks && kit.ready(m, null),
                attempts
            );
        }
        Move candidate = lastAuto == null ? profile.selected : profile.nextAfter(lastAuto);
        for (int i = 0; candidate != null && i < profile.enabled.size(); i++) {
            if (profile.canTrack(candidate) && used.getOrDefault(candidate, 0) <= ticks) return candidate;
            candidate = profile.nextAfter(candidate);
        }
        return null;
    }

    // Reuse an observed lift or the last base, without restarting the opener or retargeting.
    private boolean link(Minecraft mc) {
        if (!automatic() || !profile.combo || target.onGround()) return false;
        boolean tap = running == W_TAP || running == TOTEM_TAP;
        if (
            !tap && (running == CHAIN || running.steps[running.steps.length - 1] != BREAK || base == null)
        ) return false;
        Loadout kit = new Loadout(mc, target);
        Move next = situation(target).follow(
            running,
            profile.enabled,
            m -> profile.canTrack(m) && used.getOrDefault(m, 0) <= ticks && kit.ready(m, base),
            attempts
        );
        if (next == null) return false;
        int start = Arrays.asList(next.steps).indexOf(tap ? BASE : CRYSTAL);
        if (start < 0) return false;
        release();
        used.put(running, ticks + 10);
        Prism.notify(mc, running.label + " > " + next.label);
        running = next;
        attempts.put(next, ticks);
        index = start;
        aim = new AutoAim(profile.hitbox);
        stalled = airTicks = 0;
        return true;
    }

    private static boolean holdingTotem(Player player) {
        return totem(player.getOffhandItem()) || totem(player.getMainHandItem());
    }

    Runner(Profile profile) {
        this.profile = profile;
    }

    private void press(KeyMapping key) {
        if (!key.isDown()) {
            pressed.add(key);
            key.setDown(true);
        }
    }

    private void release() {
        for (KeyMapping key : pressed) key.setDown(false);
        pressed.clear();
    }

    private void sprint() {
        if (!owner.isSprinting()) {
            owner.setSprinting(true);
            startedSprint = true;
        }
    }

    private void endSprint() {
        if (startedSprint) owner.setSprinting(false);
        startedSprint = false;
    }

    private void releaseMovement(Minecraft mc) {
        // Movement pulses last one tick even if the configured action delay is longer.
        if (pressed.remove(mc.options.keyUp)) mc.options.keyUp.setDown(false);
        if (pressed.remove(mc.options.keyDown)) mc.options.keyDown.setDown(false);
    }

    private boolean approach(Minecraft mc) {
        double dx = locked.getX() - owner.getX(),
            dz = locked.getZ() - owner.getZ();
        double heading = Math.toDegrees(Math.atan2(-dx, dz));
        boolean advance =
            profile.walk &&
            !mc.options.keyDown.isDown() &&
            Motion.approach(Math.hypot(dx, dz), walking, Motion.yawError(owner.getYRot(), heading)) &&
            Footing.clear(mc, false);
        walking = advance;
        if (advance) {
            press(mc.options.keyUp);
            sprint();
        } else if (!primed) endSprint();
        return advance;
    }

    private void stop() {
        release();
        endSprint();
        walking = primed = false;
        index = wait = airTicks = stalled = 0;
        aim = null;
        pending = null;
        running = null;
        targetTotem = false;
        target = null;
        digAt = anchor = base = null;
    }

    boolean hasSelection() {
        return selection.active();
    }

    // Discard world references and injected controls, but never the selected UUID.
    void pause() {
        stop();
        locked = null;
        owner = null;
        lastAuto = null;
        cooldown = 0;
        hadTotem = false;
        swapWait = popWindow = 0;
    }

    void pauseForRefill() {
        // The inventory opened by Prism interrupts the move, not the player's target choice.
        stop();
    }

    void shutdown() {
        pause();
        selection.clear();
        used.clear();
        attempts.clear();
    }

    private static boolean totem(ItemStack s) {
        return s.getItem() == Items.TOTEM_OF_UNDYING;
    }

    private boolean equip(Minecraft mc) {
        var player = mc.player;
        if (totem(player.getOffhandItem())) return true;
        if (
            swapWait > 0 ||
            player.containerMenu != player.inventoryMenu ||
            !player.containerMenu.getCarried().isEmpty()
        ) return false;
        for (int slot = 35; slot >= 0; slot--) {
            if (profile.enabled.contains(RETOTEM) && slot == player.getInventory().getSelectedSlot()) continue;
            if (!totem(player.getInventory().getItem(slot))) continue;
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

    private void monitor(Minecraft mc) {
        var p = mc.player;
        if (++clock % 10 != 0) return;
        List<String> notes = new ArrayList<>();
        if (
            profile.enabled.contains(LOW_GROUND) &&
            mc.hitResult instanceof EntityHitResult hit &&
            hit.getEntity() instanceof EndCrystal crystal &&
            p.getY() > crystal.getY() - 1
        ) notes.add("Drop lower");
        if (profile.enabled.contains(FIRE_TICK) && p.isOnFire()) notes.add("Burning / hurt timer: " + p.hurtTime);
        if (profile.enabled.contains(BLAST)) {
            var ench = p.getItemBySlot(EquipmentSlot.LEGS).getEnchantments();
            boolean ok = false;
            for (var e : ench.keySet())
                if (e.is(Enchantments.BLAST_PROTECTION) && ench.getLevel(e) >= 4) ok = true;
            if (!ok) notes.add("Check Blast IV legs");
        }
        if (!notes.isEmpty()) Prism.notify(mc, String.join("  /  ", notes));
    }

    void tick(Minecraft mc, boolean targeting) {
        if (profile.enabled.isEmpty()) {
            if (owner != null) pause();
            return;
        }
        if (owner != mc.player) {
            pause();
            owner = mc.player;
        }
        if (swapWait > 0) swapWait--;
        if (popWindow > 0) popWindow--;
        var off = owner.getOffhandItem();
        if (hadTotem && off.isEmpty()) popWindow = 60;
        hadTotem = totem(off);
        if (!hadTotem && profile.enabled.contains(UNDYING)) {
            if (swapWait == 0 && !equip(mc)) swapWait = 5;
        }
        ticks++;
        releaseMovement(mc);
        if (!profile.auto || profile.selected == null || owner.isCreative()) {
            if (locked != null) pause();
            monitor(mc);
            return;
        }
        if (targeting && selection.active()) {
            Prism.notify(mc, "Already locked / @ to stop");
        } else if (targeting) {
            Player picked = AutoAim.pick(mc);
            if (picked == null) {
                Prism.notify(mc, "No visible player within " + AutoAim.LOCK_RANGE + " blocks");
            } else {
                selection.select(picked.getUUID());
                attempts.clear();
                lastAuto = null;
                cooldown = 0;
                Prism.notify(mc, "Locked / @ to stop");
            }
        }
        if (!selection.active()) {
            monitor(mc);
            return;
        }
        // Re-resolve after respawn or unloading, without falling back to a different player.
        Player visible = null;
        for (Player player : mc.level.players()) {
            if (selection.matches(player.getUUID()) && AutoAim.opponent(owner, player) &&
                owner.distanceToSqr(player) <= AutoAim.LOCK_RANGE * AutoAim.LOCK_RANGE &&
                owner.hasLineOfSight(player)) {
                visible = player;
                break;
            }
        }
        if (visible != locked) {
            stop();
            locked = visible;
            cooldown = 0;
        }
        if (locked == null) {
            if (ticks % 40 == 0) Prism.notify(mc, "Waiting for locked player / @ to stop");
            return;
        }
        if (running != null && !profile.enabled.contains(running)) {
            finishAuto();
            return;
        }
        if (
            running != null && owner.distanceToSqr(locked) > 4.5 * 4.5 && pending == null && !owner.isUsingItem()
        ) {
            finishAuto();
        }
        if (running == null) {
            if (cooldown > 0) cooldown--;
            else if (!owner.isUsingItem() && owner.distanceToSqr(locked) <= 4.5 * 4.5) {
                running = choose(mc, locked);
                if (running == null) cooldown = 2;
            }
            if (running == null) {
                AutoAim.track(owner, locked);
                approach(mc);
                monitor(mc);
                return;
            }
            attempts.put(running, ticks);
            target = locked;
            aim = new AutoAim(profile.hitbox);
            wait = profile.waitTicks();
        }
        if (holdingTotem(target)) targetTotem = true;
        Move m = running;
        if (index == m.steps.length && (m == GAP || m == POTION || m == GUARD)) {
            AutoAim.track(owner, locked);
            if (owner.isUsingItem() && (m != GUARD || ++stalled < 40)) {
                return;
            }
            finishAuto();
            return;
        }
        // Camera motion and the action timer run concurrently. Never advance on prediction alone.
        boolean delaying = wait > 0 && --wait > 0;
        if (pending != null) {
            if (!pending.confirmed(mc)) {
                if (ticks >= pendingUntil) {
                    AutoAim.track(owner, locked);
                    Prism.notify(mc, "World change not confirmed - replanning");
                    used.put(m, ticks + 20);
                    finishAuto();
                } else aim.watch(mc, target, pending);
                return;
            }
            pending = null;
        }
        if (delaying) {
            if (profile.hitbox || index == m.steps.length) {
                AutoAim.track(owner, target);
                if (index < m.steps.length && (m.steps[index] == HIT || m.steps[index] == TAP)) approach(mc);
            } else {
                Step next = m.steps[index];
                // Preview only: no slot changes, interactions or sequence advancement.
                aim.prepare(mc, target, m, next, base, anchor);
                if (next == HIT || next == TAP) approach(mc);
            }
            return;
        }
        boolean transition = index == m.steps.length || m.steps[index] == BACK || m.steps[index] == FORWARD;
        if (transition && link(mc)) m = running;
        if (index == m.steps.length) {
            AutoAim.track(owner, target);
            finishAuto();
            return;
        }
        Step step = m.steps[index];
        if (step != DIG) release();
        if (step == WAIT_AIR) {
            endSprint();
            if (target.onGround()) {
                AutoAim.track(owner, target);
                if (++airTicks > 10) {
                    index = m.steps.length;
                    used.put(m, ticks + 20);
                    Prism.notify(mc, "No lift - retry");
                } else Prism.notify(mc, "Waiting for lift");
                return;
            }
            step = m.steps[++index];
        }
        if (target != null && !AutoAim.opponent(owner, target)) {
            index = m.steps.length;
            Prism.notify(mc, "Target gone");
            return;
        }
        if (
            step == DIG &&
            digAt != null &&
            (mc.level.getBlockState(digAt).isAir() || !digAt.equals(owner.blockPosition().below()))
        ) {
            release();
            index = m.steps.length;
            return;
        }
        turningForBlock = false;
        String prompt = aim.prepare(mc, target, m, step, base, anchor);
        if (step == HIT || step == TAP) {
            if (approach(mc)) prompt = "Closing distance";
        } else {
            walking = false;
            endSprint();
        }
        if (step == DIG && prompt != null) release();
        if (prompt == null) prompt = perform(mc, m, step);
        if (profile.hitbox && Placement.handles(step) && !turningForBlock) AutoAim.track(owner, locked);
        if (prompt != null) {
            if (
                automatic() &&
                ++stalled >= (step == DIG ? 80 : step == WAIT_POP || step == HIT || step == TAP ? 40 : 22)
            ) {
                if (profile.combo) used.put(m, ticks + 30);
                finishAuto();
                return;
            }
            Prism.notify(mc, m.label + "  /  " + prompt);
            return;
        }
        stalled = 0;
        index++;
        if (index == m.steps.length) {
            int interval = switch (m) {
                case GAP, POTION, DEBUFF, FLASH, ESCAPE, DIG_DOWN -> 200;
                case BOTH, GUARD -> 60;
                default -> 10;
            };
            used.put(m, ticks + interval);
        }
        wait = profile.waitTicks();
        if (step == BACK) wait = Math.max(2, wait);
        // Start observing lift immediately; a configured delay can exceed the airborne window.
        if (step == JUMP || (index < m.steps.length && m.steps[index] == WAIT_AIR)) wait = 1;
        Prism.notify(mc, m.label + "  " + index + "/" + m.steps.length);
    }

    private void awaitChange(Step step, BlockPos destination) {
        pending = new Placement(step, destination);
        pendingUntil = ticks + Math.max(16, profile.delay + profile.variation + 4);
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
        if (
            owner.containerMenu != owner.inventoryMenu || !owner.containerMenu.getCarried().isEmpty()
        ) return false;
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
        }
        return false;
    }

    private boolean equipAny(Minecraft mc, Item... choices) {
        return restock(mc, s -> {
            for (Item item : choices) if (s.getItem() == item) return true;
            return false;
        });
    }

    // null advances the sequence; otherwise wait for the indicated aim, item or state.
    private String perform(Minecraft mc, Move move, Step step) {
        var p = mc.player;
        var clicks = (Clicks) (Object) mc;
        var entity = mc.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
        var block = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            ? hit
            : null;
        boolean placing = Placement.handles(step);
        if (placing) {
            block = aim.placementHit();
            if (block == null || owner.isUsingItem()) return "Waiting for placement";
        }
        var pos = block == null ? null : block.getBlockPos();
        var kind = pos == null ? null : mc.level.getBlockState(pos).getBlock();
        boolean obsidian = kind == Blocks.OBSIDIAN;
        boolean support = obsidian || kind == Blocks.BEDROCK;
        switch (step) {
            case HIT, TAP -> {
                if (
                    !(entity instanceof Player other) ||
                    !AutoAim.opponent(p, other) ||
                    (target != null && other != target)
                ) return "Aim at opponent";
                if (step == HIT && !restock(mc, Loadout::sword)) return "Need sword";
                if (step == TAP && !equipAny(mc, Items.TOTEM_OF_UNDYING)) return "Need totem";
                if (p.getAttackStrengthScale(0.5f) < 0.95f) return "Recovering";
                // Prime the sprint on the preceding tick so the server sees it before the hit.
                if (!primed) {
                    primed = true;
                    if (
                        profile.walk &&
                        p.distanceToSqr(target) > 2.65 * 2.65 &&
                        !mc.options.keyDown.isDown() &&
                        Footing.clear(mc, false)
                    ) press(mc.options.keyUp);
                    sprint();
                    return "Ready to strike";
                }
                primed = false;
                sprint();
                clicks.prism$attack();
                target = other;
                return null;
            }
            case WAIT_POP -> {
                return targetTotem && !holdingTotem(target) ? null : "Waiting for totem";
            }
            case AIM_LOW -> {
                return p.getXRot() > 70 ? null : "Look down";
            }
            case AIM_HIGH, LEDGE -> {
                return null;
            }
            case BASE -> {
                if (pos == null) return "Aim at base site";
                if (move == BUTTERFLY && pos.equals(base)) {
                    if (block.getDirection() != Direction.UP) return "Aim at top of base";
                    support = false;
                }
                if (support && move != AIR) {
                    base = pos;
                    return null;
                }
                if (!material(mc, Items.OBSIDIAN)) return "Need obsidian";
            }
            case CRYSTAL -> {
                if (!support || !pos.equals(base)) return "Aim at base";
                if (placing && Placement.crystalAt(mc, base)) return "Waiting for clear base";
                if (!material(mc, Items.END_CRYSTAL)) return "Need crystals";
            }
            case BREAK -> {
                if (
                    !(entity instanceof EndCrystal crystal) || !crystal.blockPosition().below().equals(base)
                ) return "Aim at crystal";
                clicks.prism$attack();
                awaitChange(BREAK, base);
                return null;
            }
            case ANCHOR -> {
                if (pos == null) return "Aim at anchor site";
                if (move == AIR && !pos.equals(base)) return "Aim at support";
                if (move == TH3BES && !pos.equals(base)) return "Aim at base";
                if (
                    move == DOUBLE_ANCHOR && pos.equals(anchor) && kind == Blocks.RESPAWN_ANCHOR
                ) return "Waiting for blast";
                if (kind == Blocks.RESPAWN_ANCHOR) {
                    anchor = pos;
                    return null;
                }
                if (!material(mc, Items.RESPAWN_ANCHOR)) return "Need anchor";
            }
            case CHARGE, DETONATE -> {
                if (kind != Blocks.RESPAWN_ANCHOR || !pos.equals(anchor)) return "Aim at anchor";
                int charges = mc.level.getBlockState(pos).getValue(BlockStateProperties.RESPAWN_ANCHOR_CHARGES);
                if (step == CHARGE && charges > 0) return null;
                if (step == DETONATE && charges == 0) return "Waiting for charge";
                if (step == CHARGE && !material(mc, Items.GLOWSTONE)) return "Need glowstone";
                if (
                    step == DETONATE && !select(s -> s.getItem() != Items.GLOWSTONE)
                ) return "Switch off glowstone";
            }
            case COVER, CONTAINER -> {
                if (pos == null) return "Aim at cover site";
                if (move == SAFE) {
                    var cover = pos.relative(block.getDirection());
                    if (
                        pos.equals(anchor) || cover.equals(anchor) || cover.getY() != p.blockPosition().getY()
                    ) return "Aim at leg height";
                } else if (!obsidian || block.getDirection() != Direction.UP) return "Aim at obsidian top";
                if (
                    step == CONTAINER
                        ? !equipAny(mc, Items.CHEST, Items.ANVIL)
                        : !equipAny(mc, Items.COBBLESTONE, Items.STONE, Items.DIRT)
                ) return "Need cover item";
            }
            case EXTINGUISH -> {
                if (
                    pos == null ||
                    mc.level.getBlockState(pos.relative(block.getDirection())).getBlock() != Blocks.FIRE
                ) return "Aim under fire";
                clicks.prism$attack();
                return null;
            }
            case TOTEM -> {
                return material(mc, Items.TOTEM_OF_UNDYING) ? null : "Need totem or free slot";
            }
            case OFFHAND -> {
                return equip(mc) ? null : "Need inventory totem";
            }
            case BACK -> {
                p.setSprinting(false);
                startedSprint = false;
                if (profile.walk && !mc.options.keyUp.isDown() && Footing.clear(mc, true)) press(
                    mc.options.keyDown
                );
                return null;
            }
            case FORWARD -> {
                if (profile.walk && !mc.options.keyDown.isDown() && Footing.clear(mc, false)) {
                    press(mc.options.keyUp);
                    sprint();
                }
                return null;
            }
            case JUMP -> {
                if (!(entity instanceof EndCrystal) || !p.onGround()) return "Look at crystal on ground";
                press(mc.options.keyJump);
                return null;
            }
            case DIG -> {
                if (digAt == null) digAt = p.blockPosition().below();
                if (!digAt.equals(pos)) {
                    release();
                    return mc.level.getBlockState(digAt).isAir() ? null : "Aim at your feet";
                }
                press(mc.options.keyAttack);
                return "Mining";
            }
            case SHIELD, APPLE, TURTLE -> {
                if (step == SHIELD && !equipAny(mc, Items.SHIELD)) return "Need shield";
                if (
                    step == APPLE && !equipAny(mc, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE)
                ) return "Need apple";
                if (step == TURTLE && !restock(mc, s -> Loadout.potion(s, true))) return "Need Turtle Master";
                clicks.prism$use();
                press(mc.options.keyUse);
                return null;
            }
            case WEAKNESS -> {
                if (!restock(mc, s -> Loadout.potion(s, false))) return "Need splash Weakness";
            }
            case RESET -> {
                return popWindow > 0 || p.getHealth() <= p.getMaxHealth() / 2 ? null : "Health above half";
            }
            case PEARL -> {
                if (!equipAny(mc, Items.ENDER_PEARL)) return "Need pearl";
            }
            default -> throw new IllegalStateException(step.name());
        }
        if (placing) {
            boolean newBlock = step == BASE || step == ANCHOR || step == COVER || step == CONTAINER;
            var destination = newBlock ? pos.relative(block.getDirection()) : pos;
            // Only a new block can borrow the camera. Reuse, charge and crystal steps
            // keep tracking the opponent and use the already validated block face.
            if (profile.hitbox && newBlock) {
                turningForBlock = true;
                if (!aim.facePlacement(p)) return "Turning to placement";
            }
            if (!mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, block).consumesAction()) {
                used.put(move, ticks + 15);
                finishAuto();
                return "Placement refused - replanning";
            }
            if (step == BASE) base = destination;
            if (step == ANCHOR) anchor = destination;
            awaitChange(step, destination);
        } else clicks.prism$use();
        return null;
    }
}
