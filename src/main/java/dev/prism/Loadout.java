package dev.prism;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Snapshot for one selection only. Never switch slots while comparing moves. */
final class Loadout {

    private final Minecraft mc;
    private final Player target;
    private final Map<Item, Integer> counts = new IdentityHashMap<>();
    private boolean sword, reserveSword, turtle, weakness;
    private int free;
    private final Map<Item, Integer> reserves = new IdentityHashMap<>();

    Loadout(Minecraft mc, Player target) {
        this.mc = mc;
        this.target = target;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty()) {
                free++;
                continue;
            }
            counts.merge(s.getItem(), s.getCount(), Integer::sum);
            sword |= sword(s);
            turtle |= potion(s, true);
            weakness |= potion(s, false);
        }
        for (int i = 9; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            if (sword(s)) reserveSword = true;
            if (free > 0) {
                turtle |= potion(s, true);
                weakness |= potion(s, false);
            }
            reserves.merge(s.getItem(), s.getCount(), Integer::sum);
        }
    }

    static boolean sword(ItemStack stack) {
        Item item = stack.getItem();
        return (
            item == Items.NETHERITE_SWORD ||
            item == Items.DIAMOND_SWORD ||
            item == Items.IRON_SWORD ||
            item == Items.STONE_SWORD ||
            item == Items.GOLDEN_SWORD ||
            item == Items.WOODEN_SWORD ||
            item == Items.COPPER_SWORD
        );
    }

    static boolean potion(ItemStack s, boolean turtle) {
        if (s.getItem() != (turtle ? Items.POTION : Items.SPLASH_POTION)) return false;
        var c = s.get(DataComponents.POTION_CONTENTS);
        if (c == null) return false;
        var type = c.potion().orElse(null);
        return turtle
            ? type == Potions.TURTLE_MASTER ||
            type == Potions.STRONG_TURTLE_MASTER ||
            type == Potions.LONG_TURTLE_MASTER
            : type == Potions.WEAKNESS || type == Potions.LONG_WEAKNESS;
    }

    private int count(Item item) {
        return counts.getOrDefault(item, 0);
    }

    private boolean available(Item item) {
        return count(item) > 0 || (free > 0 && reserves.getOrDefault(item, 0) > 0);
    }

    private boolean cover() {
        return count(Items.STONE) + count(Items.DIRT) + count(Items.COBBLESTONE) > 0;
    }

    private boolean supplies(int obsidian, int crystals, int anchors, int glowstone, boolean needsSword) {
        Item[] materials = { Items.OBSIDIAN, Items.END_CRYSTAL, Items.RESPAWN_ANCHOR, Items.GLOWSTONE };
        int[] amounts = { obsidian, crystals, anchors, glowstone };
        int slots = free - (needsSword && !sword ? 1 : 0);
        for (int i = 0; i < materials.length; i++) {
            int have = count(materials[i]);
            if (have >= amounts[i]) continue;
            if (have + reserves.getOrDefault(materials[i], 0) < amounts[i]) return false;
            if (have == 0 && --slots < 0) return false;
        }
        return true;
    }

    private boolean base(boolean high, int extra, BlockPos reuse, int crystals, int anchors, boolean needsSword) {
        var pos = reuse != null ? reuse : AutoAim.site(mc, target, high, false, false);
        if (pos == null || AutoAim.allyNearby(mc, pos)) return false;
        var block = mc.level.getBlockState(pos).getBlock();
        boolean existing = block == Blocks.OBSIDIAN || block == Blocks.BEDROCK;
        if (reuse != null && !existing) return false;
        return supplies(extra + (existing ? 0 : 1), crystals, anchors, anchors, needsSword);
    }

    private boolean anchor(int n) {
        var pos = AutoAim.site(mc, target, false, true, false);
        if (pos == null || AutoAim.allyNearby(mc, pos)) return false;
        var state = mc.level.getBlockState(pos);
        boolean existing = state.getBlock() == Blocks.RESPAWN_ANCHOR;
        boolean charged = existing && state.getValue(BlockStateProperties.RESPAWN_ANCHOR_CHARGES) > 0;
        return supplies(0, 0, existing ? n - 1 : n, charged ? n - 1 : n, false);
    }

    private boolean nearbyCrystal() {
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof EndCrystal && e.isAlive() && e.distanceToSqr(mc.player) <= 25) return true;
        return false;
    }

    boolean ready(Move m, BlockPos reuse) {
        return switch (m) {
            case HIT_CRYSTAL, DOUBLE, BUTTERFLY -> (sword || (reserveSword && free > 0)) &&
            base(false, m == Move.BUTTERFLY ? 1 : 0, null, m == Move.HIT_CRYSTAL ? 1 : 2, 0, true);
            case LEDGING, FACE -> base(true, 0, null, 1, 0, false);
            case CHAIN -> base(false, 0, reuse, 1, 0, false);
            case TH3BES -> Placement.anchorsAllowed(mc) && base(true, 0, null, 1, 1, false);
            case SAFE -> cover() && anchor(1);
            case RAINBOW -> anchor(1) && base(false, 0, null, 1, 1, false);
            case BURST -> anchor(1);
            case DOUBLE_ANCHOR -> anchor(2);
            case AIR -> Placement.anchorsAllowed(mc) && supplies(1, 0, 1, 0, false);
            case W_TAP -> sword || (reserveSword && free > 0);
            case TOTEM_TAP -> available(Items.TOTEM_OF_UNDYING);
            case BOTH -> {
                int available = count(Items.TOTEM_OF_UNDYING);
                boolean off = mc.player.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING;
                if (!off && available == 1) for (int i = 9; i < 36; i++) {
                    if (mc.player.getInventory().getItem(i).getItem() == Items.TOTEM_OF_UNDYING) {
                        available++;
                        break;
                    }
                }
                yield available >= (off ? 1 : 2);
            }
            case TIMING -> mc.player.onGround() && nearbyCrystal();
            case DIG_DOWN -> nearbyCrystal();
            case FIGHT -> target.isOnFire();
            case TOP -> (available(Items.STONE) || available(Items.DIRT) || available(Items.COBBLESTONE)) &&
            AutoAim.site(mc, target, false, false, true) != null;
            case BLOCK -> cover() && count(Items.OBSIDIAN) > 0;
            case CHEST -> (available(Items.CHEST) || available(Items.ANVIL)) &&
            AutoAim.site(mc, target, false, false, true) != null;
            case ESCAPE, FLASH -> available(Items.ENDER_PEARL);
            case GUARD -> available(Items.SHIELD);
            case GAP -> available(Items.GOLDEN_APPLE) || available(Items.ENCHANTED_GOLDEN_APPLE);
            case DEBUFF -> weakness;
            case POTION -> turtle;
            default -> false;
        };
    }
}
