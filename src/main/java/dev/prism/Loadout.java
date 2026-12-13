package dev.prism;

import static dev.prism.Move.*;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;

/** What the player already carries. Restocking reuses the existing hotbar helpers. */
final class Loadout {

    private final boolean sword, axe, mace, rail, cart, totem, shield, apple, web, heal, turtle, pearl;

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
        web = has(mc, Items.COBWEB);
        heal = potion(mc, false);
        turtle = potion(mc, true);
        pearl = has(mc, Items.ENDER_PEARL);
    }

    private static boolean has(Minecraft mc, Item item) {
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).getItem() == item) return true;
        return false;
    }

    private static boolean potion(Minecraft mc, boolean turtle) {
        for (int i = 0; i < 36; i++) if (potion(mc.player.getInventory().getItem(i), turtle)) return true;
        return false;
    }

    static boolean potion(ItemStack stack, boolean turtle) {
        var contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        var type = contents.potion().orElse(null);
        if (type == null) return false;
        if (turtle) {
            return (
                type == Potions.TURTLE_MASTER ||
                type == Potions.STRONG_TURTLE_MASTER ||
                type == Potions.LONG_TURTLE_MASTER
            );
        }
        return (
            type == Potions.HEALING ||
            type == Potions.STRONG_HEALING ||
            type == Potions.REGENERATION ||
            type == Potions.STRONG_REGENERATION ||
            type == Potions.LONG_REGENERATION
        );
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
            case STRIKE, SWORD_COMBO, KNOCKBACK, CRIT, CRIT_CHAIN, W_TAP, BACKSTEP, STRAFE -> sword;
            case SHIELD_BREAK -> axe && sword;
            case MACE_SMASH -> mace;
            case MACE_SWORD -> mace && sword;
            case TOTEM_TAP, OFFHAND -> totem;
            case SHIELD, GUARD -> shield;
            case CROUCH, RETREAT -> true;
            case GAP -> apple;
            case HEAL -> heal;
            case ESCAPE -> pearl;
            case TURTLE -> turtle;
            case WEB, WEB_HIT -> web;
            case AUTO_SHIELD, WEB_ESCAPE, AUTO_TOOL, WATER_MLG, PATH_CLEAR -> true;
            case CART -> rail && cart;
            case CART_COMBO -> rail && cart && sword;
        };
    }
}
