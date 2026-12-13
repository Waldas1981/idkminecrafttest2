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
    EAT,
    PEARL,
    DRINK,
    PLACE_RAIL,
    PLACE_CART,
    PLACE_WEB,
    IGNITE_CART,
    STEP_BACK,
    STEP_SIDE,
    STEP_SNEAK,
    STEP_AWAY,
}

enum Move {
    STRIKE(0, "Strike", "Basic charged sword hit", SWITCH_SWORD, HIT),
    SWORD_COMBO(0, "Sword combo", "Three hits with a sprint reset", SWITCH_SWORD, HIT, SPRINT_HIT, HIT),
    KNOCKBACK(0, "Knockback", "Sprint hit, then a follow-up", SWITCH_SWORD, SPRINT_HIT, HIT),
    CRIT(0, "Jump crit", "Jump and swing while falling", SWITCH_SWORD, JUMP, FALL, HIT),
    CRIT_CHAIN(0, "Crit chain", "Crit opener, knockback, then a hit", SWITCH_SWORD, JUMP, FALL, HIT, SPRINT_HIT, HIT),
    W_TAP(0, "W-tap", "Sprint into a charged hit", SWITCH_SWORD, SPRINT_HIT),
    BACKSTEP(0, "Backstep", "Hit, step back, sprint in and hit", SWITCH_SWORD, HIT, STEP_BACK, SPRINT_HIT),
    STRAFE(0, "Strafe", "Circle sideways while hitting", SWITCH_SWORD, STEP_SIDE, HIT),
    SHIELD_BREAK(0, "Shield break", "Axe hit, then a sword follow-up", SWITCH_AXE, HIT, SWITCH_SWORD, HIT),
    TOTEM_TAP(0, "Totem tap", "Hold a totem, then hit", TOTEM, SWITCH_SWORD, HIT),
    MACE_SMASH(1, "Mace smash", "Jump, then mace hit on the way down", SWITCH_MACE, JUMP, FALL, HIT),
    MACE_SWORD(1, "Mace > sword", "Mace smash, then a sword follow-up", SWITCH_MACE, JUMP, FALL, HIT, SWITCH_SWORD, HIT),
    CART(2, "TNT minecart", "Rail, TNT minecart, then detonate it", PLACE_RAIL, PLACE_CART, IGNITE_CART),
    CART_COMBO(2, "Cart > sword", "Rail, cart, detonate, sword hit", PLACE_RAIL, PLACE_CART, IGNITE_CART, SWITCH_SWORD, HIT),
    WEB(2, "Cobweb", "Place a cobweb in the block under the player", PLACE_WEB),
    WEB_HIT(2, "Web > hit", "Cobweb at the player, then hit", PLACE_WEB, SWITCH_SWORD, HIT),
    SHIELD(3, "Shield", "Raise a shield and hold it", RAISE_SHIELD),
    GUARD(3, "Guard", "Shield, crouch, then strike", RAISE_SHIELD, STEP_SNEAK, HIT),
    CROUCH(3, "Crouch tap", "Crouch, then hit", STEP_SNEAK, HIT),
    RETREAT(3, "Back off", "Walk backwards out of reach", STEP_AWAY),
    GAP(3, "Golden apple", "Eat a golden apple until it is used", EAT),
    HEAL(3, "Healing potion", "Drink or throw a healing potion", DRINK),
    TURTLE(3, "Turtle Master", "Drink a Turtle Master potion", DRINK),
    ESCAPE(3, "Escape pearl", "Look down and pearl away when in danger", PEARL),
    OFFHAND(3, "Totem of Undying", "Auto: keep a totem in your offhand", TOTEM),
    AUTO_SHIELD(3, "Auto shield", "Auto: hold a shield between moves"),
    WEB_ESCAPE(3, "Break cobweb", "Auto: mine the cobweb you are stuck in"),
    AUTO_TOOL(4, "Auto tool", "Auto: swap to the best tool before breaking"),
    WATER_MLG(4, "Water clutch", "Auto: place water below you in a long fall"),
    PATH_CLEAR(4, "Path clear", "Auto: mine soft blocks blocking the chase");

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
        return (
            this == OFFHAND ||
            this == AUTO_SHIELD ||
            this == WEB_ESCAPE ||
            this == AUTO_TOOL ||
            this == WATER_MLG ||
            this == PATH_CLEAR
        );
    }

    // Never shown or enabled: only fills the gap when nothing else is ready.
    boolean internal() {
        return this == STRIKE;
    }
}
