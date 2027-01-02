package dev.lusecurity.hymini;

import android.net.*;
import java.util.HashSet;
import java.util.Set;

/** Watch local transports even when mobile data remains the default route. */
final class LocalNetwork extends ConnectivityManager.NetworkCallback {
    private final Main activity;
    private final ConnectivityManager manager;
    private final Set<Network> known = new HashSet<>();
    private final Runnable refresh;
    private boolean registered;
    private long initial;

    LocalNetwork(Main activity) {
        this.activity = activity;
        manager = activity.getSystemService(ConnectivityManager.class);
        refresh = () -> {
            if (registered && activity.screen == 2 && activity.p.contains("token"))
                activity.checkLocalNetwork();
        };
    }

    void start() {
        if (registered) return;
        NetworkRequest request = new NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build();
        try {
            initial = android.os.SystemClock.elapsedRealtime();
            manager.registerNetworkCallback(request, this, activity.timer);
            registered = true;
        } catch (RuntimeException ignored) { }
    }

    @Override public void onAvailable(Network network) {
        if (!registered || !known.add(network)) return;
        if (android.os.SystemClock.elapsedRealtime() - initial > 800) schedule();
    }

    @Override public void onLost(Network network) {
        if (registered && known.remove(network)) schedule();
    }

    private void schedule() {
        activity.timer.removeCallbacks(refresh);
        activity.timer.postDelayed(refresh, 900);
    }

    void stop() {
        if (!registered) return;
        registered = false;
        activity.timer.removeCallbacks(refresh);
        known.clear();
        try { manager.unregisterNetworkCallback(this); } catch (RuntimeException ignored) { }
    }
}
