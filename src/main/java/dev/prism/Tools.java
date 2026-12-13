package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Picks the fastest hotbar tool for a block, the way a player would. */
final class Tools {

    static int best(Minecraft mc, BlockState state) {
        var inv = mc.player.getInventory();
        int slot = inv.getSelectedSlot();
        float speed = -1f;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            float candidate = stack.isEmpty() ? 1f : stack.getDestroySpeed(state);
            if (candidate > speed + 1e-3f) {
                speed = candidate;
                slot = i;
            }
        }
        return slot;
    }

    /** True when the best tool is already held. Swaps once, then reports ready next tick. */
    static boolean equip(Minecraft mc, BlockState state) {
        var inv = mc.player.getInventory();
        int slot = best(mc, state);
        if (inv.getSelectedSlot() == slot) return true;
        inv.setSelectedSlot(slot);
        return false;
    }

    static String label(Minecraft mc) {
        var stack = mc.player.getMainHandItem();
        String name = stack.isEmpty() ? "hand" : stack.getHoverName().getString();
        return name.length() > 18 ? name.substring(0, 18) : name;
    }

    static boolean has(Minecraft mc, Item item) {
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).getItem() == item) return true;
        return false;
    }

    /** Cheap blocks only: plants, snow layers, crops and similar. Never stone or dirt. */
    static boolean soft(Minecraft mc, net.minecraft.core.BlockPos pos) {
        var state = mc.level.getBlockState(pos);
        if (state.isAir()) return false;
        float hardness = state.getDestroySpeed(mc.level, pos);
        return hardness >= 0f && hardness <= 0.1f;
    }
}
