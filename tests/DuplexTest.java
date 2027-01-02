package dev.lusecurity.hymini;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Exercise persistent TLS, edit/ack interleaving, and reconnect after socket loss. */
public final class DuplexTest {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("hy-duplex").toFile();
        Identity identity = new Identity(dir);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        String field = UUID.randomUUID().toString();
        String[] text = {""};
        List<Long> latency = new ArrayList<>();
        try (SSLServerSocket server = identity.open(InetAddress.getLoopbackAddress(), 0)) {
            for (int pass = 0; pass < 3; pass++) {
                LinkedBlockingQueue<String> received = new LinkedBlockingQueue<>();
                CompletableFuture<SSLSocket> client = new CompletableFuture<>();
                Future<?> reader = pool.submit(() -> {
                    try {
                        Link.contact("127.0.0.1", server.getLocalPort(), identity.fingerprint,
                            "test-secret", "watch26", false, new Link.Observer() {
                                public void opened(SSLSocket socket) { client.complete(socket); }
                                public void changed(String message) { received.add(message); }
                            });
                    } catch (IOException expected) { }
                    return null;
                });
                SSLSocket peer = (SSLSocket)server.accept();
                peer.startHandshake();
                DataInputStream in = new DataInputStream(peer.getInputStream());
                if (!"test-secret".equals(in.readUTF()) || !"watch26".equals(in.readUTF())) throw new AssertionError();
                peer.setTcpNoDelay(true);
                FieldEvents.update(field);
                FieldEvents.subscribe(peer, () -> true, command -> {
                    String[] parts = command.split(":", 4);
                    if (!field.equals(parts[1])) return "CLOSED";
                    text[0] = parts[3];
                    return "OK";
                });
                if (!("FIELD:" + field).equals(received.poll(3, TimeUnit.SECONDS))) throw new AssertionError();
                SSLSocket socket = client.get(3, TimeUnit.SECONDS);
                DataOutputStream out = new DataOutputStream(socket.getOutputStream());
                for (int i = 0; i < 4000; i++) {
                    String value = i % 2 == 0 ? "ação: café 😊 " + i : "";
                    long start = System.nanoTime();
                    out.writeUTF("EDIT:" + i + ":ime25:" + field + ":edit:" + value);
                    out.flush();
                    if (!("ACK:" + i + ":OK").equals(received.poll(3, TimeUnit.SECONDS))) throw new AssertionError();
                    if (!value.equals(text[0])) throw new AssertionError();
                    latency.add(System.nanoTime() - start);
                }
                out.writeUTF("EDIT:5000:ime25:old:edit:late");
                out.flush();
                if (!"ACK:5000:CLOSED".equals(received.poll(3, TimeUnit.SECONDS))) throw new AssertionError();
                // Simulate transport being interrupted while holding the editor open.
                FieldEvents.stop();
                reader.get(3, TimeUnit.SECONDS);
            }
            Collections.sort(latency);
            System.out.printf(Locale.ROOT, "PASS: %d edits, 3 separate TLS sessions, p50 %.2f ms, p95 %.2f ms (local JVM transport only)%n",
                latency.size(), latency.get(latency.size()/2)/1e6, latency.get(latency.size()*95/100)/1e6);
        } finally {
            FieldEvents.stop();
            pool.shutdownNow();
            Files.delete(dir.toPath().resolve("local-v2.bin"));
            Files.delete(dir.toPath());
        }
    }
}
