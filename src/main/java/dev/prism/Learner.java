package dev.prism;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Contextual learner. Each arm tracks a reward mean, its variance and a Beta
 * success rate. Selection is UCB1-Tuned, which explores in proportion to how
 * uncertain an arm actually is rather than a flat bonus. Everything persists.
 */
final class Learner {

    static final class Arm {
        int pulls;
        double total;
        double squares;
        final Beta success = new Beta(1, 1);

        double mean() {
            return pulls == 0 ? 0 : total / pulls;
        }

        double variance() {
            if (pulls < 2) return .25;
            double numerator = squares - pulls * mean() * mean();
            return Math.max(0, numerator / (pulls - 1));
        }
    }

    private final Map<String, Arm> arms = new HashMap<>();
    private final Map<String, Integer> contexts = new HashMap<>();

    static String key(String context, String arm) {
        return context + '|' + arm;
    }

    private Arm arm(String context, String arm) {
        return arms.get(key(context, arm));
    }

    double value(String context, String arm) {
        Arm a = arm(context, arm);
        return a == null ? 0 : a.mean();
    }

    double winRate(String context, String arm) {
        Arm a = arm(context, arm);
        return a == null ? .5 : a.success.mean();
    }

    /** UCB1-Tuned: mean + sqrt(ln(N+1)/n * min(1/4, V)). */
    double score(String context, String arm) {
        Arm a = arm(context, arm);
        int total = contexts.getOrDefault(context, 0);
        if (a == null || a.pulls == 0) return 2.0;
        double log = Math.log(Math.max(2, total + 1));
        double v = a.variance() + Math.sqrt(2 * log / a.pulls);
        return a.mean() + Math.sqrt((log / a.pulls) * Math.min(.25, v));
    }

    void reward(String context, String arm, double reward) {
        double r = Math.max(-1, Math.min(1, reward));
        Arm a = arms.computeIfAbsent(key(context, arm), k -> new Arm());
        a.pulls++;
        a.total += r;
        a.squares += r * r;
        a.success.decay(.999);
        a.success.observe(r > 0);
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

    /** Thompson sampling over the success rate, used when variety is wanted. */
    String pickThompson(String context, List<String> candidates, Random random) {
        if (candidates.isEmpty()) return null;
        String best = candidates.get(0);
        double top = -1;
        for (String candidate : candidates) {
            Arm a = arm(context, candidate);
            double draw = a == null ? random.nextDouble() : a.success.sample(random);
            if (draw > top) {
                top = draw;
                best = candidate;
            }
        }
        return best;
    }

    int pulls(String context, String arm) {
        Arm a = arm(context, arm);
        return a == null ? 0 : a.pulls;
    }

    int size() {
        return arms.size();
    }

    /** Highest-value arm in a context, for the telemetry panel. */
    String best(String context) {
        String best = null;
        double top = Double.NEGATIVE_INFINITY;
        for (String key : arms.keySet()) {
            int bar = key.indexOf('|');
            if (bar < 0 || !key.substring(0, bar).equals(context)) continue;
            String arm = key.substring(bar + 1);
            double value = value(context, arm);
            if (value > top) {
                top = value;
                best = arm;
            }
        }
        return best;
    }

    void save(Path file) {
        Properties props = new Properties();
        for (var entry : arms.entrySet()) {
            Arm a = entry.getValue();
            props.setProperty(
                entry.getKey(),
                a.pulls + "," + a.total + "," + a.squares + "," + a.success.alpha() + "," + a.success.beta()
            );
        }
        for (var entry : contexts.entrySet()) props.setProperty("ctx!" + entry.getKey(), Integer.toString(entry.getValue()));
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
                String[] parts = raw.split(",");
                if (parts.length < 5) continue;
                Arm a = arms.computeIfAbsent(name, k -> new Arm());
                a.pulls = Integer.parseInt(parts[0].trim());
                a.total = Double.parseDouble(parts[1].trim());
                a.squares = Double.parseDouble(parts[2].trim());
                int successes = (int) Math.round(Math.max(0, Double.parseDouble(parts[3].trim()) - 1));
                int failures = (int) Math.round(Math.max(0, Double.parseDouble(parts[4].trim()) - 1));
                for (int i = 0; i < successes; i++) a.success.observe(true);
                for (int i = 0; i < failures; i++) a.success.observe(false);
            } catch (NumberFormatException ignored) {
                // One damaged line should not discard the rest of the file.
            }
        }
    }
}
