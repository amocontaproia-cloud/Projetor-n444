package dev.lusecurity.hymini;

import java.io.*;
import java.net.Socket;
import java.util.function.BooleanSupplier;

/** A single authenticated subscriber receives opaque session IDs, never field contents. */
final class FieldEvents {
    private static String current = "-";
    private static Socket subscriber;

    static synchronized void update(String id) {
        current = id;
        FieldEvents.class.notifyAll();
    }

    static synchronized void stop() {
        if (subscriber != null) {
            try { subscriber.close(); } catch (IOException ignored) { }
        }
        subscriber = null;
        FieldEvents.class.notifyAll();
    }

    static synchronized void subscribe(Socket socket, BooleanSupplier valid) {
        stop();
        subscriber = socket;
        Thread writer = new Thread(() -> stream(socket, valid), "HY-Fields");
        writer.start();
    }

    private static void stream(Socket socket, BooleanSupplier valid) {
        try (Socket owned = socket) {
            DataOutputStream out = new DataOutputStream(owned.getOutputStream());
            String sent = null;
            while (valid.getAsBoolean()) {
                synchronized (FieldEvents.class) {
                    if (subscriber != owned) break;
                    if (current.equals(sent)) FieldEvents.class.wait(12000);
                    if (subscriber != owned || !valid.getAsBoolean()) break;
                    sent = current;
                }
                out.writeUTF("FIELD:" + sent);
                out.flush();
            }
        } catch (IOException | InterruptedException ignored) {
            // A new foreground controller or an expired connection ends this subscription.
        } finally {
            synchronized (FieldEvents.class) {
                if (subscriber == socket) subscriber = null;
            }
        }
    }
}
