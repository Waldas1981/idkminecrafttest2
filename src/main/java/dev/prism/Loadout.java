package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What the player already carries. Restocking reuses the existing hotbar helpers. */
final class Loadout {

    private final boolean sword, axe, mace, rail, cart, totem, shield, apple;

    Loadout(Minecraft mc) {
        boolean s = false, a = false, m = false;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            s |= sword(stack);
            a |= axe(stack);
            m |= stack.getItem() == Items.MACE;
        }
        sword = s;
        axe = a;
        mace = m;
        rail = has(mc, Items.RAIL);
        cart = has(mc, Items.TNT_MINECART);
        totem = has(mc, Items.TOTEM_OF_UNDYING);
        shield = has(mc, Items.SHIELD);
        apple = has(mc, Items.GOLDEN_APPLE) || has(mc, Items.ENCHANTED_GOLDEN_APPLE);
    }

    private static boolean has(Minecraft mc, Item item) {
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).getItem() == item) return true;
        return false;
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

    static boolean axe(ItemStack stack) {
        Item item = stack.getItem();
        return (
            item == Items.NETHERITE_AXE ||
            item == Items.DIAMOND_AXE ||
            item == Items.IRON_AXE ||
            item == Items.STONE_AXE ||
            item == Items.GOLDEN_AXE ||
            item == Items.WOODEN_AXE ||
            item == Items.COPPER_AXE
        );
    }

    boolean ready(Move move) {
        return switch (move) {
            case SWORD_COMBO, KNOCKBACK, CRIT, CRIT_CHAIN, W_TAP, BACKSTEP, STRAFE -> sword;
            case SHIELD_BREAK -> axe && sword;
            case MACE_SMASH -> mace;
            case MACE_SWORD -> mace && sword;
            case TOTEM_TAP, OFFHAND -> totem;
            case SHIELD, GUARD -> shield;
            case CROUCH, RETREAT -> true;
            case GAP -> apple;
            case CART -> rail && cart;
            case CART_COMBO -> rail && cart && sword;
        };
    }
}
