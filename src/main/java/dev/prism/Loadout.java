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

/** Snapshot for one selection only. Never switch slots while comparing moves. */
final class Loadout {

    private final Minecraft mc;
    private final Player target;
    private final Map<Item, Integer> counts = new IdentityHashMap<>();
    private boolean sword, turtle, weakness;

    Loadout(Minecraft mc, Player target) {
        this.mc = mc;
        this.target = target;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            counts.merge(s.getItem(), s.getCount(), Integer::sum);
            sword |= sword(s);
            turtle |= potion(s, true);
            weakness |= potion(s, false);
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

    private boolean cover() {
        return count(Items.STONE) + count(Items.DIRT) + count(Items.COBBLESTONE) > 0;
    }

    private boolean base(boolean high, int extra, BlockPos reuse) {
        var pos = reuse != null ? reuse : AutoAim.site(mc, target, high, false, false);
        if (pos == null || AutoAim.allyNearby(mc, pos)) return false;
        var block = mc.level.getBlockState(pos).getBlock();
        boolean existing = block == Blocks.OBSIDIAN || block == Blocks.BEDROCK;
        return (reuse == null || existing) && count(Items.OBSIDIAN) >= extra + (existing ? 0 : 1);
    }

    private boolean anchor(int n) {
        if (count(Items.RESPAWN_ANCHOR) < n || count(Items.GLOWSTONE) < n) return false;
        var pos = AutoAim.site(mc, target, false, true, false);
        return pos != null && !AutoAim.allyNearby(mc, pos);
    }

    private boolean nearbyCrystal() {
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof EndCrystal && e.isAlive() && e.distanceToSqr(mc.player) <= 25) return true;
        return false;
    }

    boolean ready(Move m, BlockPos reuse) {
        int crystals = count(Items.END_CRYSTAL);
        return switch (m) {
            case HIT_CRYSTAL, DOUBLE, BUTTERFLY -> sword &&
            crystals >= (m == Move.HIT_CRYSTAL ? 1 : 2) &&
            base(false, m == Move.BUTTERFLY ? 1 : 0, null);
            case LEDGING, FACE -> crystals > 0 && base(true, 0, null);
            case CHAIN -> crystals > 0 && base(false, 0, reuse);
            case TH3BES -> crystals > 0 && base(true, 0, null) && anchor(1);
            case SAFE -> cover() && anchor(1);
            case RAINBOW -> crystals > 0 && anchor(1) && base(false, 0, null);
            case DOUBLE_ANCHOR -> anchor(2);
            case AIR -> count(Items.OBSIDIAN) > 0 && count(Items.RESPAWN_ANCHOR) > 0;
            case W_TAP -> sword;
            case TOTEM_TAP -> count(Items.TOTEM_OF_UNDYING) > 0;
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
            case TOP -> cover() && AutoAim.site(mc, target, false, false, true) != null;
            case BLOCK -> cover() && count(Items.OBSIDIAN) > 0;
            case CHEST -> (count(Items.CHEST) + count(Items.ANVIL) > 0) &&
            AutoAim.site(mc, target, false, false, true) != null;
            case ESCAPE, FLASH -> count(Items.ENDER_PEARL) > 0;
            case GUARD -> count(Items.SHIELD) > 0;
            case GAP -> count(Items.GOLDEN_APPLE) + count(Items.ENCHANTED_GOLDEN_APPLE) > 0;
            case DEBUFF -> weakness;
            case POTION -> turtle;
            default -> false;
        };
    }
}
