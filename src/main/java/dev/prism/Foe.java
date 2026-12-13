package dev.prism;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bayesian opponent model. Each habit is a Beta posterior, updated once per
 * observation window and slowly discounted so recent behaviour dominates. The
 * posterior spread is exposed as uncertainty, which the planner uses to stay
 * conservative until it has actually seen enough.
 */
final class Foe {

    record Snapshot(
        double aggression,
        double shieldShare,
        double critShare,
        double retreatShare,
        double distance,
        int samples,
        double uncertainty
    ) {
        static final Snapshot UNKNOWN = new Snapshot(.33, .2, .2, .2, 3, 0, .18);

        String line() {
            return String.format(
                "shield %d%% / crit %d%% / run %d%% / %.1fm / ±%d%%",
                Math.round(shieldShare * 100),
                Math.round(critShare * 100),
                Math.round(retreatShare * 100),
                distance,
                Math.round(uncertainty * 100)
            );
        }
    }

    private static final class Model {
        final Beta aggression = new Beta(3, 6);
        final Beta shield = new Beta(2, 8);
        final Beta crit = new Beta(2, 8);
        final Beta retreat = new Beta(2, 8);
        double distance = 3;
        int samples;
    }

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
            if (parts.length < 10) continue;
            try {
                Model m = new Model();
                set(m.aggression, parts[0], parts[1], 3, 6);
                set(m.shield, parts[2], parts[3], 2, 8);
                set(m.crit, parts[4], parts[5], 2, 8);
                set(m.retreat, parts[6], parts[7], 2, 8);
                m.distance = Double.parseDouble(parts[8]);
                m.samples = Integer.parseInt(parts[9]);
                MEMORY.put(UUID.fromString(name), m);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    private static void set(Beta beta, String alpha, String betaCount, double priorA, double priorB) {
        // Posteriors are restored by observing the difference from the prior counts.
        double a = Double.parseDouble(alpha), b = Double.parseDouble(betaCount);
        int successes = (int) Math.round(Math.max(0, a - priorA));
        int failures = (int) Math.round(Math.max(0, b - priorB));
        for (int i = 0; i < successes; i++) beta.observe(true);
        for (int i = 0; i < failures; i++) beta.observe(false);
    }

    static synchronized void save(Path file) {
        Properties props = new Properties();
        for (var entry : MEMORY.entrySet()) {
            Model m = entry.getValue();
            props.setProperty(
                entry.getKey().toString(),
                m.aggression.alpha() + "," + m.aggression.beta() + "," +
                m.shield.alpha() + "," + m.shield.beta() + "," +
                m.crit.alpha() + "," + m.crit.beta() + "," +
                m.retreat.alpha() + "," + m.retreat.beta() + "," +
                m.distance + "," + m.samples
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

    static void observe(UUID id, boolean hitUs, boolean shielding, boolean airborne, boolean retreating, double distance) {
        if (id == null) return;
        MEMORY.compute(id, (key, old) -> {
            Model model = old == null ? new Model() : old;
            model.aggression.decay(.995);
            model.shield.decay(.995);
            model.crit.decay(.995);
            model.retreat.decay(.995);
            model.aggression.observe(hitUs);
            model.shield.observe(shielding);
            model.crit.observe(hitUs && airborne);
            model.retreat.observe(retreating);
            model.distance = model.distance * .94 + Math.max(1.5, Math.min(8, distance)) * .06;
            model.samples = Math.min(100_000, model.samples + 1);
            return model;
        });
    }

    static Snapshot of(UUID id) {
        Model m = id == null ? null : MEMORY.get(id);
        if (m == null || m.samples < 4) return Snapshot.UNKNOWN;
        double doubt =
            (m.aggression.sd() + m.shield.sd() + m.crit.sd() + m.retreat.sd()) / 4;
        return new Snapshot(
            m.aggression.mean(),
            m.shield.mean(),
            m.crit.mean(),
            m.retreat.mean(),
            m.distance,
            m.samples,
            Math.max(.01, Math.min(.25, doubt))
        );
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
}
