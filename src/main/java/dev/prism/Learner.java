package dev.prism;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Contextual bandit over (situation, move) pairs. Each arm keeps a running mean
 * reward and is scored with UCB1 so unexplored moves still get tried. Values are
 * persisted, so the bot keeps what it learned across sessions.
 */
final class Learner {

    static final class Arm {
        int pulls;
        double total;

        double mean() {
            return pulls == 0 ? 0 : total / pulls;
        }
    }

    private final Map<String, Arm> arms = new HashMap<>();
    private final Map<String, Integer> contexts = new HashMap<>();

    static String key(String context, String arm) {
        return context + '|' + arm;
    }

    double value(String context, String arm) {
        Arm a = arms.get(key(context, arm));
        return a == null || a.pulls == 0 ? 0 : a.mean();
    }

    /** UCB1: mean plus an exploration bonus that shrinks as the context is sampled. */
    double score(String context, String arm) {
        Arm a = arms.get(key(context, arm));
        int total = contexts.getOrDefault(context, 0);
        if (a == null || a.pulls == 0) return 1.5; // optimistic start
        double bonus = Math.sqrt(2 * Math.log(Math.max(2, total)) / a.pulls);
        return a.mean() + bonus;
    }

    void reward(String context, String arm, double reward) {
        double r = Math.max(-1, Math.min(1, reward));
        Arm a = arms.computeIfAbsent(key(context, arm), k -> new Arm());
        a.pulls++;
        a.total += r;
        contexts.merge(context, 1, Integer::sum);
    }

    String pick(String context, List<String> candidates, double epsilon) {
        if (candidates.isEmpty()) return null;
        if (candidates.size() > 1 && ThreadLocalRandom.current().nextDouble() < epsilon) {
            return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        }
        String best = candidates.get(0);
        double top = Double.NEGATIVE_INFINITY;
        for (String candidate : candidates) {
            double score = score(context, candidate);
            if (score > top) {
                top = score;
                best = candidate;
            }
        }
        return best;
    }

    int pulls(String context, String arm) {
        Arm a = arms.get(key(context, arm));
        return a == null ? 0 : a.pulls;
    }

    void save(Path file) {
        Properties props = new Properties();
        for (var entry : arms.entrySet()) {
            props.setProperty(entry.getKey(), entry.getValue().pulls + "," + entry.getValue().total);
        }
        for (var entry : contexts.entrySet()) {
            props.setProperty("ctx!" + entry.getKey(), Integer.toString(entry.getValue()));
        }
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var out = Files.newOutputStream(temp)) {
                props.store(out, "Prism learning");
            }
            Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("Prism: could not save learning: " + e.getMessage());
        }
    }

    void load(Path file) {
        if (!Files.exists(file)) return;
        Properties props = new Properties();
        try (var in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("Prism: could not read learning: " + e.getMessage());
            return;
        }
        for (String name : props.stringPropertyNames()) {
            String raw = props.getProperty(name, "");
            try {
                if (name.startsWith("ctx!")) {
                    contexts.put(name.substring(4), Integer.parseInt(raw.trim()));
                    continue;
                }
                int comma = raw.indexOf(',');
                if (comma < 0) continue;
                Arm arm = arms.computeIfAbsent(name, k -> new Arm());
                arm.pulls = Integer.parseInt(raw.substring(0, comma).trim());
                arm.total = Double.parseDouble(raw.substring(comma + 1).trim());
            } catch (NumberFormatException ignored) {
                // Skip one damaged line instead of losing the whole file.
            }
        }
    }

    int size() {
        return arms.size();
    }
}
