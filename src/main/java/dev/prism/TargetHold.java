package dev.prism;

/** Require continuous samples of the same entity; a frozen client cannot complete a hold. */
final class TargetHold<T> {

    private static final long REQUIRED = 3_000_000_000L;
    private T candidate;
    private long start, last;
    private boolean consumed;

    void release() {
        candidate = null;
        consumed = false;
    }

    boolean consumed() {
        return consumed;
    }

    int progress(T picked, long now) {
        if (consumed) return 0;
        if (picked == null || picked != candidate || now - last > 500_000_000L) {
            candidate = picked;
            start = now;
        }
        last = now;
        if (now - start < REQUIRED) return (int) (((now - start) * 100) / REQUIRED);
        consumed = true;
        candidate = null;
        return 100;
    }
}
