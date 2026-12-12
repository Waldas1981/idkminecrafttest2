package dev.prism;

/** Only visibility and small range excursions can be temporary. Never acquire another player here. */
final class LockGrace {

    enum State {
        TRACK,
        PAUSE,
        RELEASE,
    }

    static final int TICKS = 40;
    private int missed;

    void clear() {
        missed = 0;
    }

    State update(boolean eligible, double distanceSquared, boolean visible) {
        int range = AutoAim.LOCK_RANGE;
        if (!eligible || distanceSquared > (range + 4) * (range + 4)) return State.RELEASE;
        if (visible && distanceSquared <= range * range) {
            clear();
            return State.TRACK;
        }
        return ++missed <= TICKS ? State.PAUSE : State.RELEASE;
    }
}
