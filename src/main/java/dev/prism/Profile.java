package dev.prism;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

final class Profile {

    final EnumSet<Move> enabled = EnumSet.noneOf(Move.class);
    Move selected;
    int delay = 1,
        variation = 1;
    private final Path file;

    Profile(Path file) {
        this.file = file;
        if (!Files.exists(file)) return;
        Properties props = new Properties();
        try (var in = Files.newInputStream(file)) {
            props.load(in);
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

    void cycle() {
        Move[] all = Move.values();
        int start = selected == null ? 0 : selected.ordinal() + 1;
        selected = null;
        for (int i = 0; i < all.length; i++) {
            Move m = all[(start + i) % all.length];
            if (!m.passive() && enabled.contains(m)) {
                selected = m;
                break;
            }
        }
    }

    boolean save() {
        Properties props = new Properties();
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
