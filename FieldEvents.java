package dev.lusecurity.hymini;

import java.io.*;
import java.net.Socket;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** One paired phone receives only editor lifetime events and acknowledgements. */
final class FieldEvents {
    private static String current = "-";
    private static Session subscriber;

    static synchronized void update(String id) {
        current = id;
        FieldEvents.class.notifyAll();
    }

    static synchronized void stop() {
        if (subscriber != null) subscriber.close();
        subscriber = null;
        FieldEvents.class.notifyAll();
    }

    static void subscribe(Socket socket, BooleanSupplier valid) {
        subscribe(socket, valid, null);
    }

    static synchronized void subscribe(Socket socket, BooleanSupplier valid,
                                       Function<String, String> edits) {
        stop();
        Session session = new Session(socket, valid, edits);
        subscriber = session;
        new Thread(session::events, "HY-Fields").start();
        if (edits != null) new Thread(session::receive, "HY-Text").start();
    }

    private static final class Session {
        final Socket socket;
        final BooleanSupplier valid;
        final Function<String, String> edits;
        private final Object output = new Object();
        private volatile boolean closed;

        Session(Socket socket, BooleanSupplier valid, Function<String, String> edits) {
            this.socket = socket;
            this.valid = valid;
            this.edits = edits;
        }

        void write(String message) throws IOException {
            synchronized (output) {
                DataOutputStream out = new DataOutputStream(socket.getOutputStream());
                out.writeUTF(message);
                out.flush();
            }
        }

        void events() {
            try {
                String sent = null;
                while (valid.getAsBoolean()) {
                    synchronized (FieldEvents.class) {
                        if (subscriber != this) break;
                        if (current.equals(sent)) FieldEvents.class.wait(12000);
                        if (subscriber != this || !valid.getAsBoolean()) break;
                        sent = current;
                    }
                    write("FIELD:" + sent);
                }
            } catch (IOException | InterruptedException ignored) {
            } finally { close(); }
        }

        void receive() {
            try {
                socket.setSoTimeout(0);
                DataInputStream in = new DataInputStream(socket.getInputStream());
                while (valid.getAsBoolean() && !closed && !socket.isClosed()) {
                    String frame = in.readUTF();
                    if (!valid.getAsBoolean() || closed || socket.isClosed()) break;
                    String[] parts = frame.split(":", 3);
                    if (parts.length != 3 || !parts[0].equals("EDIT") ||
                        !parts[1].matches("[0-9]{1,12}") || !parts[2].startsWith("ime25:")) break;
                    String reply = edits.apply(parts[2]);
                    write("ACK:" + parts[1] + ":" + reply);
                }
            } catch (IOException | RuntimeException ignored) {
            } finally { close(); }
        }

        void close() {
            synchronized (this) { if (closed) return; closed=true; }

            NetworkClose.later(socket);
            synchronized (FieldEvents.class) {
                if (subscriber == this) {
                    subscriber = null;
                    FieldEvents.class.notifyAll();
                }
            }
        }
    }
}
