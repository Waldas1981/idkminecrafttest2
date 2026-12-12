package dev.prism;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

final class Profile {

    final EnumSet<Move> enabled = EnumSet.noneOf(Move.class);
    Move selected;
    boolean hitbox = true;
    boolean auto = true,
        walk = true,
        combo = true;
    int delay = 1,
        variation = 1;
    private final Path file;

    Profile(Path file) {
        this.file = file;
        if (!Files.exists(file)) return;
        Properties props = new Properties();
        try (var in = Files.newInputStream(file)) {
            props.load(in);
            hitbox = Boolean.parseBoolean(props.getProperty("hitbox", "true"));
            auto = Boolean.parseBoolean(props.getProperty("auto", "false"));
            walk = Boolean.parseBoolean(props.getProperty("walk", "true"));
            combo = Boolean.parseBoolean(props.getProperty("combo", "true"));
            delay = read(props, "delay", 1, 10);
            variation = read(props, "variation", 0, 5);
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

    private static final EnumSet<Move> PLACEMENT_MOVES = EnumSet.of(
        Move.HIT_CRYSTAL,
        Move.DOUBLE,
        Move.CHAIN,
        Move.W_TAP,
        Move.LEDGING,
        Move.BURST,
        Move.DOUBLE_ANCHOR,
        Move.RAINBOW
    );

    boolean placementReady() {
        return auto && walk && combo && enabled.containsAll(PLACEMENT_MOVES);
    }

    void autoPlace() {
        enabled.addAll(PLACEMENT_MOVES);
        if (selected == null) selected = Move.HIT_CRYSTAL;
        auto = combo = walk = true;
    }

    boolean allCombosReady() {
        if (!placementReady()) return false;
        for (Move move : Move.values()) if (!move.passive() && !enabled.contains(move)) return false;
        return true;
    }

    void allCombos() {
        autoPlace();
        for (Move move : Move.values()) if (!move.passive()) enabled.add(move);
    }

    boolean canTrack(Move move) {
        return (
            !hitbox ||
            switch (move) {
                case DIG_DOWN, FLASH, ESCAPE, FIGHT -> false;
                default -> true;
            }
        );
    }

    void allOff() {
        auto = combo = walk = false;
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
            if (!m.passive() && enabled.contains(m)) {
                return m;
            }
        }
        return null;
    }

    boolean save() {
        Properties props = new Properties();
        props.setProperty("walk", Boolean.toString(walk));
        props.setProperty("combo", Boolean.toString(combo));
        props.setProperty("hitbox", Boolean.toString(hitbox));
        props.setProperty("auto", Boolean.toString(auto));
        props.setProperty("delay", "" + delay);
        props.setProperty("variation", "" + variation);
        for (Move m : enabled) props.setProperty(m.name(), "true");
        if (selected != null) props.setProperty("selected", selected.name());
        try {
            Files.createDirectories(file.getParent());
            try (var out = Files.newOutputStream(file)) {
                props.store(out, "Prism");
            }
            return true;
        } catch (IOException e) {
            System.err.println("Prism: " + e);
            return false;
        }
    }
}
