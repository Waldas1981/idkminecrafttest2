package dev.prism;

import java.util.Objects;
import java.util.UUID;

/** In-memory selection. Entity instances are temporary; the selected player's UUID is not. */
final class TargetLock {
    private UUID selected;

    boolean active() {
        return selected != null;
    }

    void select(UUID id) {
        if (!active()) selected = Objects.requireNonNull(id);
    }

    boolean matches(UUID id) {
        return active() && selected.equals(id);
    }

    void clear() {
        selected = null;
    }
}
