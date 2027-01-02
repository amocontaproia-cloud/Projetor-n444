package dev.lusecurity.hymini;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

/** Owned by the UI thread. Only the head can be in flight. */
final class AdbQueue {
    private static final int LIMIT = 12;
    private static final long MAX_AGE = TimeUnit.SECONDS.toNanos(6);

    static final class Tap {
        final AdbClient.Button key;
        final long time;
        boolean retried;

        Tap(AdbClient.Button key, long time) {
            this.key = key;
            this.time = time;
        }
    }

    private final ArrayDeque<Tap> taps = new ArrayDeque<>();

    boolean add(AdbClient.Button key, long now) {
        if (taps.size() >= LIMIT) return false;
        taps.addLast(new Tap(key, now));
        return true;
    }

    Tap next(long now) {
        while (!taps.isEmpty() && now - taps.getFirst().time > MAX_AGE) taps.removeFirst();
        return taps.peekFirst();
    }

    void completed() { taps.removeFirst(); }
    void clear() { taps.clear(); }

    // Never replay a key if the remote side may already have acted on it.
    boolean retry(Tap tap, boolean sent, Exception error) {
        if (tap != taps.peekFirst() || tap.retried || tap.key == AdbClient.Button.POWER ||
                (sent && !(error instanceof AdbClient.Refused))) {
            clear();
            return false;
        }
        tap.retried = true;
        return true;
    }
}
