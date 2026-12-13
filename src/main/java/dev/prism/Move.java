package dev.prism;

import static dev.prism.Step.*;

enum Step {
    HIT,
    SPRINT_HIT,
    JUMP,
    FALL,
    SWITCH_SWORD,
    SWITCH_MACE,
    SWITCH_AXE,
    TOTEM,
    RAISE_SHIELD,
    EAT_APPLE,
    PLACE_RAIL,
    PLACE_CART,
    IGNITE_CART,
}

enum Move {
    SWORD_COMBO(0, "Sword combo", "Sword: hit, sprint reset, hit again", SWITCH_SWORD, HIT, SPRINT_HIT, HIT),
    CRIT(0, "Jump crit", "Jump and swing while falling", SWITCH_SWORD, JUMP, FALL, HIT),
    SPRINT_RESET(0, "W-tap", "Sprint hit, then hit again", SWITCH_SWORD, SPRINT_HIT),
    SHIELD_BREAK(0, "Shield break", "Axe hit into a raised shield", SWITCH_AXE, HIT),
    TOTEM_HIT(0, "Totem tap", "Hold a totem, then hit", TOTEM, SWITCH_SWORD, HIT),
    MACE_SMASH(1, "Mace smash", "Jump, then mace hit on the way down", SWITCH_MACE, JUMP, FALL, HIT),
    MACE_SWORD(1, "Mace > sword", "Mace smash, then a sword follow-up", SWITCH_MACE, JUMP, FALL, HIT, SWITCH_SWORD, HIT),
    CART(2, "TNT minecart", "Rail, TNT minecart, then detonate it", PLACE_RAIL, PLACE_CART, IGNITE_CART),
    CART_COMBO(2, "Cart > sword", "Rail, cart, detonate, sword hit", PLACE_RAIL, PLACE_CART, IGNITE_CART, SWITCH_SWORD, HIT),
    OFFHAND(3, "Totem of Undying", "Auto: keep a totem in your offhand", TOTEM),
    SHIELD(3, "Shield", "Raise a hotbar shield", RAISE_SHIELD),
    GAP(3, "Golden apple", "Eat a golden apple", EAT_APPLE);

    final int section;
    final String label, hint;
    final Step[] steps;

    Move(int section, String label, String hint, Step... steps) {
        this.section = section;
        this.label = label;
        this.hint = hint;
        this.steps = steps;
    }

    boolean passive() {
        return this == OFFHAND;
    }
}
