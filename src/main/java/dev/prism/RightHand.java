package dev.prism;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

/** Only drive the inventory instance we opened. Never pick up or drop a cursor stack. */
final class RightHand {

    private LocalPlayer owner;
    private InventoryScreen screen;
    private int delay,
        destination,
        retry,
        readySlot = -1;
    private boolean swapped, requested, previouslyHeld;

    private boolean main() {
        return owner.getMainArm() == HumanoidArm.RIGHT;
    }

    private boolean holding() {
        return (main() ? owner.getMainHandItem() : owner.getOffhandItem()).getItem() == Items.TOTEM_OF_UNDYING;
    }

    private int source() {
        for (int i = 35; i >= 0; --i) {
            if (owner.getInventory().getItem(i).getItem() == Items.TOTEM_OF_UNDYING) return i < 9 ? 36 + i : i;
        }
        return main() && owner.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING ? 45 : -1;
    }

    void clear() {
        owner = null;
        screen = null;
        readySlot = -1;
        retry = 0;
        previouslyHeld = requested = false;
    }

    void cancel(Minecraft mc) {
        if (screen != null && mc.gui.screen() == screen && safe(mc)) screen.onClose();
        clear();
    }

    boolean busy() {
        return screen != null;
    }

    private boolean safe(Minecraft mc) {
        return (
            mc.player == owner &&
            owner.isAlive() &&
            !owner.isCreative() &&
            !owner.isSpectator() &&
            owner.containerMenu == owner.inventoryMenu &&
            owner.containerMenu.getCarried().isEmpty()
        );
    }

    void advance(Minecraft mc) {
        if (mc.gui.screen() != screen || !safe(mc)) {
            // A replacement screen, cursor interaction or manual close belongs to the player.
            screen = null;
            requested = false;
            return;
        }
        if (--delay > 0) return;
        if (!swapped && !holding()) {
            int slot = source();
            if (slot >= 0 && destination == (main() ? owner.getInventory().getSelectedSlot() : 40)) {
                mc.gameMode.handleContainerInput(
                    owner.inventoryMenu.containerId,
                    slot,
                    destination,
                    ContainerInput.SWAP,
                    owner
                );
                swapped = true;
                delay = 1;
                return;
            }
        }
        boolean equipped = holding();
        if (equipped && main()) readySlot = destination;
        previouslyHeld = equipped;
        requested = false;
        screen.onClose();
        screen = null;
        Prism.notify(mc, equipped ? "Right-hand totem ready" : "Totem swap cancelled");
    }

    boolean begin(Minecraft mc, Profile profile, boolean fighting) {
        if (!profile.enabled.contains(Move.RETOTEM)) {
            clear();
            return false;
        }
        if (owner != mc.player) {
            clear();
            owner = mc.player;
            requested = true;
        }
        if (!safe(mc) || owner.isUsingItem()) return false;
        var inv = owner.getInventory();
        if (holding()) {
            previouslyHeld = true;
            requested = false;
            if (main()) readySlot = inv.getSelectedSlot();
            return false;
        }
        // A deliberate slot change is not a pop. Only restore after an automatic sequence ends.
        if (
            previouslyHeld &&
            (main()
                    ? inv.getSelectedSlot() == readySlot && owner.getMainHandItem().isEmpty()
                    : owner.getOffhandItem().isEmpty())
        ) requested = true;
        previouslyHeld = false;
        if (!requested || fighting || retry-- > 0) return false;
        int slot = source();
        if (slot < 0) {
            retry = 10;
            return false;
        }
        // Keep a held sword or tool on the hotbar when there is room for both.
        if (main() && (slot < 36 || slot == 45) && !owner.getMainHandItem().isEmpty()) {
            for (int i = 8; i >= 0; i--) {
                if (!inv.getItem(i).isEmpty()) continue;
                inv.setSelectedSlot(i);
                break;
            }
        }
        destination = main() ? inv.getSelectedSlot() : 40;
        delay = profile.waitTicks();
        swapped = false;
        screen = new InventoryScreen(owner);
        mc.gui.setScreen(screen);
        return true;
    }

    void restore(LocalPlayer player) {
        if (
            player == owner &&
            main() &&
            readySlot >= 0 &&
            owner.getInventory().getItem(readySlot).getItem() == Items.TOTEM_OF_UNDYING
        ) {
            owner.getInventory().setSelectedSlot(readySlot);
            previouslyHeld = true;
        }
    }
}
