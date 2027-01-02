package dev.lusecurity.hymini;

import java.io.Closeable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** TLS close can perform network I/O. Never call it from the Android UI thread. */
final class NetworkClose {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "HY-Close");
        thread.setDaemon(true);
        return thread;
    });

    static void later(Closeable resource) {
        if (resource != null) WORKER.execute(() -> {
            try { resource.close(); } catch (Exception ignored) { }
        });
    }
}
