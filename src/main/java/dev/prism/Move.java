package dev.prism;

import static dev.prism.Step.*;

enum Step {
    HIT,
    BASE,
    CRYSTAL,
    BREAK,
    ANCHOR,
    CHARGE,
    DETONATE,
    PEARL,
    COVER,
    EXTINGUISH,
    TOTEM,
    BACK,
    FORWARD,
    TAP,
    JUMP,
    SHIELD,
    APPLE,
    TURTLE,
    WEAKNESS,
    CONTAINER,
    DIG,
    OFFHAND,
    WAIT_AIR,
    WAIT_POP,
    AIM_LOW,
    AIM_HIGH,
    LEDGE,
    FIRE,
    LOW,
    ARMOR,
    RESET,
}

enum Move {
    HIT_CRYSTAL(
        0,
        "Hitcrystaling",
        "Sword > airborne target > base > crystal",
        HIT,
        WAIT_AIR,
        BASE,
        CRYSTAL,
        BREAK
    ),
    DOUBLE(0, "D-tap", "Hit > two crystals on one base", HIT, WAIT_AIR, BASE, CRYSTAL, BREAK, CRYSTAL, BREAK),
    BUTTERFLY(
        0,
        "Butterfly",
        "D-tap with a second, raised base",
        HIT,
        WAIT_AIR,
        BASE,
        CRYSTAL,
        BREAK,
        AIM_HIGH,
        BASE,
        CRYSTAL,
        BREAK
    ),
    FACE(0, "Faceplacing", "Aim at face height for a raised base", AIM_HIGH, BASE, CRYSTAL, BREAK),
    LEDGING(0, "Ledging", "Aim at the edge above you", LEDGE, BASE, CRYSTAL, BREAK),
    RAINBOW(
        0,
        "Rainbow Anchoring",
        "Charge and burst, then aim into the crater",
        ANCHOR,
        CHARGE,
        DETONATE,
        BASE,
        CRYSTAL,
        BREAK
    ),
    DOUBLE_ANCHOR(
        0,
        "Double Anchoring",
        "Place, charge and burst twice",
        ANCHOR,
        CHARGE,
        DETONATE,
        ANCHOR,
        CHARGE,
        DETONATE
    ),
    CHAIN(0, "Chainpopping", "Repeat crystal cycles while held", BASE, CRYSTAL, BREAK),
    FLASH(1, "Pearl Flashing", "Look down to throw a pearl at your feet", AIM_LOW, PEARL),
    TOP(1, "Topblocking", "Cover the top face of targeted obsidian", COVER),
    BLOCK(1, "Blocking Off", "Place obsidian and cover its top", BASE, COVER),
    FIRE_TICK(1, "Firetick", "Monitor: show damage timing while burning", FIRE),
    FIGHT(1, "Firefighting", "Aim at the block under a flame", EXTINGUISH),
    TOTEM_TAP(1, "Totem Tapping", "Equip totem, hit and reset sprint", TOTEM, TAP, BACK, FORWARD, TAP),
    W_TAP(1, "W-Tapping", "Sprint hit, backstep, sprint hit", HIT, BACK, FORWARD, HIT),
    TIMING(1, "Jump Timing", "Jump on sight of a targeted crystal", JUMP),
    BURST(2, "Anchor Burst", "Place or reuse an anchor, charge and activate", ANCHOR, CHARGE, DETONATE),
    AIR(2, "Air Placing", "Extend support, then place an anchor", BASE, ANCHOR),
    TH3BES(
        2,
        "Th3bes Anchor",
        "Ledge > crystal > confirm pop with V > anchor",
        LEDGE,
        BASE,
        CRYSTAL,
        BREAK,
        WAIT_POP,
        ANCHOR,
        CHARGE,
        DETONATE
    ),
    BOTH(2, "Double Handing", "Equip offhand and main-hand totems", OFFHAND, TOTEM),
    SAFE(2, "Safe Anchor", "Charge > aim at cover spot > return to anchor", ANCHOR, CHARGE, COVER, DETONATE),
    RETOTEM(2, "Retoteming", "Open inventory and refill your right hand", OFFHAND),
    LOW_GROUND(3, "Low ground", "Monitor: warn at or above a targeted crystal", LOW),
    BLAST(3, "Blast Protection IV", "Monitor: check equipped leggings", ARMOR),
    UNDYING(3, "Totem of Undying", "Auto: swap a totem into your offhand", OFFHAND),
    DIG_DOWN(3, "Dig down", "Look straight down; mine one block", AIM_LOW, DIG),
    GUARD(3, "Shields", "Hold to raise a hotbar shield", SHIELD),
    POTION(3, "Turtle Master", "Hold to drink a Turtle Master potion", TURTLE),
    DEBUFF(3, "Weakness", "Throw a splash potion of Weakness", WEAKNESS),
    GAP(3, "Golden apples", "Hold to eat one golden apple", APPLE),
    CHEST(3, "Containers", "Place chest or anvil on obsidian", CONTAINER),
    ESCAPE(3, "Pearl & reset", "Aim away; throw below half health or after pop", RESET, PEARL);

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
        return this == RETOTEM || this == UNDYING || this == LOW_GROUND || this == BLAST || this == FIRE_TICK;
    }
}
