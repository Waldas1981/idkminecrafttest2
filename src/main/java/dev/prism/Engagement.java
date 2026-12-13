package dev.prism;

import java.util.Objects;
import java.util.UUID;

/**
 * Keeps the same player for a short while after the crosshair or range is lost.
 * It never acquires a different player; only a new crosshair pick can switch.
 */
final class Engagement {

    static final int TICKS = 120;
    static final double KEEP = 24.0;

    enum State {
        TRACK,
        WAIT,
        DROP,
    }

    private UUID id;
    private int misses;

    boolean active() {
        return id != null;
    }

    void aim(UUID player) {
        id = Objects.requireNonNull(player);
        misses = 0;
    }

    boolean matches(UUID player) {
        return active() && id.equals(player);
    }

    State tick(boolean present, boolean eligible, double distanceSquared) {
        if (present && eligible && distanceSquared <= KEEP * KEEP) {
            misses = 0;
            return State.TRACK;
        }
        if (++misses > TICKS) {
            clear();
            return State.DROP;
        }
        return State.WAIT;
    }

    int misses() {
        return misses;
    }

    void clear() {
        id = null;
        misses = 0;
    }
}
