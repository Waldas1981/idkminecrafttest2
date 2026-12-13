package dev.prism;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

final class Profile {

    final EnumSet<Move> enabled = EnumSet.noneOf(Move.class);
    Move selected;
    boolean assist = true;
    boolean handsFree = true;
    boolean fast = true;
    boolean auto = true,
        walk = true,
        combo = true,
        hud = true,
        learning = true;
    int delay = 1,
        variation = 1,
        eatBelow = 60;
    private final Path file;

    Profile(Path file) {
        this.file = file;
        if (!Files.exists(file)) return;
        Properties props = new Properties();
        try (var in = Files.newInputStream(file)) {
            props.load(in);
            assist = Boolean.parseBoolean(props.getProperty("assist", "true"));
            handsFree = Boolean.parseBoolean(props.getProperty("handsFree", "false"));
            fast = Boolean.parseBoolean(props.getProperty("fast", "true"));
            auto = Boolean.parseBoolean(props.getProperty("auto", "false"));
            walk = Boolean.parseBoolean(props.getProperty("walk", "true"));
            combo = Boolean.parseBoolean(props.getProperty("combo", "true"));
            hud = Boolean.parseBoolean(props.getProperty("hud", "true"));
            learning = Boolean.parseBoolean(props.getProperty("learning", "true"));
            delay = read(props, "delay", 1, 10);
            variation = read(props, "variation", 0, 5);
            eatBelow = read(props, "eatBelow", 30, 90);
            for (Move m : Move.values()) {
                if (Boolean.parseBoolean(props.getProperty(m.name()))) {
                    enabled.add(m);
                    if (!m.passive() && m.name().equals(props.getProperty("selected"))) selected = m;
                }
            }
            if (selected == null) cycle();
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Prism: " + e);
        }
    }

    private int read(Properties p, String name, int min, int max) {
        try {
            return Math.clamp(Integer.parseInt(p.getProperty(name, "1")), min, max);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    int waitTicks() {
        return delay + ThreadLocalRandom.current().nextInt(variation + 1);
    }

    void toggle(Move m) {
        if (enabled.remove(m)) {
            if (selected == m) cycle();
        } else {
            enabled.add(m);
            if (!m.passive()) selected = m;
        }
    }

    private static final EnumSet<Move> ATTACKS = EnumSet.of(
        Move.SWORD_COMBO,
        Move.KNOCKBACK,
        Move.CRIT,
        Move.CRIT_CHAIN,
        Move.W_TAP,
        Move.BACKSTEP,
        Move.STRAFE,
        Move.SHIELD_BREAK,
        Move.TOTEM_TAP,
        Move.MACE_SMASH,
        Move.MACE_SWORD,
        Move.CART,
        Move.CART_COMBO,
        Move.WEB,
        Move.WEB_HIT,
        Move.ESCAPE
    );

    boolean attacksReady() {
        return auto && walk && combo && enabled.containsAll(ATTACKS);
    }

    void attacks() {
        enabled.addAll(ATTACKS);
        if (selected == null) selected = Move.SWORD_COMBO;
        auto = combo = walk = true;
    }

    boolean allReady() {
        if (!attacksReady()) return false;
        for (Move move : Move.values()) {
            if (!move.passive() && !move.internal() && !enabled.contains(move)) return false;
        }
        return true;
    }

    void all() {
        attacks();
        for (Move move : Move.values()) if (!move.internal()) enabled.add(move);
    }

    // One-click setup from what the player actually carries.
    void matchKit(java.util.function.Predicate<Move> ready) {
        for (Move move : Move.values()) {
            if (!move.passive() && !move.internal() && ready.test(move)) enabled.add(move);
        }
        enabled.add(Move.AUTO_SHIELD);
        enabled.add(Move.WEB_ESCAPE);
        enabled.add(Move.AUTO_TOOL);
        enabled.add(Move.WATER_MLG);
        enabled.add(Move.PATH_CLEAR);
        auto = true;
        if (selected == null) cycle();
    }

    void allOff() {
        auto = combo = walk = handsFree = false;
        selected = null;
        enabled.clear();
    }

    void cycle() {
        selected = nextAfter(selected);
    }

    Move nextAfter(Move last) {
        Move[] all = Move.values();
        int start = last == null ? 0 : last.ordinal() + 1;
        for (int i = 0; i < all.length; i++) {
            Move m = all[(start + i) % all.length];
            if (!m.passive() && !m.internal() && enabled.contains(m)) return m;
        }
        return null;
    }

    boolean save() {
        Properties props = new Properties();
        props.setProperty("walk", Boolean.toString(walk));
        props.setProperty("combo", Boolean.toString(combo));
        props.setProperty("hud", Boolean.toString(hud));
        props.setProperty("learning", Boolean.toString(learning));
        props.setProperty("assist", Boolean.toString(assist));
        props.setProperty("handsFree", Boolean.toString(handsFree));
        props.setProperty("fast", Boolean.toString(fast));
        props.setProperty("auto", Boolean.toString(auto));
        props.setProperty("delay", "" + delay);
        props.setProperty("variation", "" + variation);
        props.setProperty("eatBelow", "" + eatBelow);
        for (Move m : enabled) props.setProperty(m.name(), "true");
        if (selected != null) props.setProperty("selected", selected.name());
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var out = Files.newOutputStream(temp)) {
                props.store(out, "Prism");
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            System.err.println("Prism: " + e);
            return false;
        }
    }
}
