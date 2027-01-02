package dev.lusecurity.hymini;

import android.content.Context;
import android.net.nsd.*;
import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.*;

/** Short NSD session. Serial resolution supports older Android NSD implementations. */
final class AdbDiscovery implements AutoCloseable {
    private final NsdManager manager;
    private final List<NsdManager.DiscoveryListener> listeners = new ArrayList<>();
    private final BlockingQueue<Entry> queue = new LinkedBlockingQueue<>(24);

    private static final class Entry {
        final String type;
        final NsdServiceInfo service;
        Entry(String type, NsdServiceInfo service) {
            this.type = type;
            this.service = service;
        }
    }

    AdbDiscovery(Context context) {
        manager = context.getApplicationContext().getSystemService(NsdManager.class);
    }

    private void listen(String type) {
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            public void onDiscoveryStarted(String name) { }
            public void onDiscoveryStopped(String name) { }
            public void onStartDiscoveryFailed(String name, int error) { }
            public void onStopDiscoveryFailed(String name, int error) { }
            public void onServiceLost(NsdServiceInfo service) { }
            public void onServiceFound(NsdServiceInfo service) {
                queue.offer(new Entry(type, service));
            }
        };
        try {
            manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener);
            listeners.add(listener);
        } catch (RuntimeException ignored) { }
    }

    AdbRoute find(String host, String identity, String token) throws Exception {
        AdbRoute route = new AdbRoute(host);
        long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(2900);
        listen(AdbRoute.CLASSIC);
        listen(AdbRoute.SECURE);
        listen(AdbRoute.PAIR);
        String response = Link.request(host, identity, token, "network");
        if (response.equals("Pareie novamente") || response.equals("Inativo"))
            throw new java.io.IOException("Vínculo indisponível");
        route.receiver(response);
        while (!listeners.isEmpty() && System.nanoTime() < until) {
            Entry entry = queue.poll(until - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (entry == null) break;
            CompletableFuture<NsdServiceInfo> resolved = new CompletableFuture<>();
            try {
                manager.resolveService(entry.service, new NsdManager.ResolveListener() {
                    public void onResolveFailed(NsdServiceInfo info, int error) { resolved.complete(null); }
                    public void onServiceResolved(NsdServiceInfo info) { resolved.complete(info); }
                });
                NsdServiceInfo info = resolved.get(Math.min(TimeUnit.SECONDS.toNanos(1),
                    until - System.nanoTime()), TimeUnit.NANOSECONDS);
                if (info == null) continue;
                InetAddress address = info.getHost();
                if (address != null) route.service(address.getHostAddress(), entry.type, info.getPort());
            } catch (RuntimeException | TimeoutException ignored) { }
        }
        return route;
    }

    public void close() {
        for (NsdManager.DiscoveryListener listener : listeners) {
            try { manager.stopServiceDiscovery(listener); } catch (RuntimeException ignored) { }
        }
        listeners.clear();
    }
}
