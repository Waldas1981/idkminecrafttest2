package dev.prism;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player behaviour model built from what we can actually see: how often they
 * land hits, how much they shield, whether they crit or run away, and the range
 * they like to fight at. Exponentially weighted so recent habits dominate.
 */
final class Foe {

    record Snapshot(
        double aggression,
        double shieldShare,
        double critShare,
        double retreatShare,
        double distance,
        int samples
    ) {
        static final Snapshot UNKNOWN = new Snapshot(.35, .15, .15, .15, 3, 0);

        String line() {
            return String.format(
                "shield %d%% / crit %d%% / run %d%% / %.1fm",
                Math.round(shieldShare * 100),
                Math.round(critShare * 100),
                Math.round(retreatShare * 100),
                distance
            );
        }
    }

    private record Model(double aggression, double shield, double crit, double retreat, double distance, int samples) {}

    private static final Map<UUID, Model> MEMORY = new ConcurrentHashMap<>();
    private static boolean loaded;

    static synchronized void load(Path file) {
        if (loaded || !Files.exists(file)) {
            loaded = true;
            return;
        }
        loaded = true;
        Properties props = new Properties();
        try (var in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("Prism: could not read opponents: " + e.getMessage());
            return;
        }
        for (String name : props.stringPropertyNames()) {
            String[] parts = props.getProperty(name, "").split(",");
            if (parts.length < 6) continue;
            try {
                MEMORY.put(
                    UUID.fromString(name),
                    new Model(
                        Double.parseDouble(parts[0]),
                        Double.parseDouble(parts[1]),
                        Double.parseDouble(parts[2]),
                        Double.parseDouble(parts[3]),
                        Double.parseDouble(parts[4]),
                        Integer.parseInt(parts[5])
                    )
                );
            } catch (IllegalArgumentException ignored) {}
        }
    }

    static synchronized void save(Path file) {
        Properties props = new Properties();
        for (var entry : MEMORY.entrySet()) {
            Model m = entry.getValue();
            props.setProperty(
                entry.getKey().toString(),
                m.aggression() + "," + m.shield() + "," + m.crit() + "," + m.retreat() + "," + m.distance() + "," + m.samples()
            );
        }
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var out = Files.newOutputStream(temp)) {
                props.store(out, "Prism opponents");
            }
            Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("Prism: could not save opponents: " + e.getMessage());
        }
    }

    /** One observation window. Weight 0.06 keeps roughly the last 15 seconds dominant. */
    static void observe(UUID id, boolean hitUs, boolean shielding, boolean airborne, boolean retreating, double distance) {
        if (id == null) return;
        double w = .06;
        MEMORY.compute(id, (key, old) -> {
            Model base = old == null ? new Model(.35, .15, .15, .15, distance, 0) : old;
            double aggression = mix(base.aggression(), hitUs ? 1 : 0, w);
            double shield = mix(base.shield(), shielding ? 1 : 0, w);
            double crit = mix(base.crit(), hitUs && airborne ? 1 : 0, w);
            double retreat = mix(base.retreat(), retreating ? 1 : 0, w);
            double range = clampRange(mix(base.distance(), distance, w));
            return new Model(aggression, shield, crit, retreat, range, Math.min(10_000, base.samples() + 1));
        });
    }

    static Snapshot of(UUID id) {
        Model m = id == null ? null : MEMORY.get(id);
        if (m == null || m.samples() < 4) return Snapshot.UNKNOWN;
        return new Snapshot(m.aggression(), m.shield(), m.crit(), m.retreat(), m.distance(), m.samples());
    }

    /** Test hook: forget everything, including the one-time load flag. */
    static synchronized void reset() {
        MEMORY.clear();
        loaded = false;
    }

    static void forget(UUID id) {
        if (id != null) MEMORY.remove(id);
    }

    static int size() {
        return MEMORY.size();
    }

    private static double mix(double old, double sample, double w) {
        return old * (1 - w) + sample * w;
    }

    private static double clampRange(double value) {
        return Math.max(1.5, Math.min(8, value));
    }
}
