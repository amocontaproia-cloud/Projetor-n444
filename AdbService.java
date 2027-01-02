package dev.lusecurity.hymini;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import java.io.IOException;
import java.net.*;
import java.security.GeneralSecurityException;
import java.util.ArrayDeque;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** A single foreground service owns the authorized ADB transport, independent of Activity lifetime. */
public final class AdbService extends Service {
    static final String PORT = "adb_port", ENABLED = "adb_keep";
    private static final String STOP = "dev.lusecurity.hymini.STOP_ADB";
    private static final String RECONNECT = "dev.lusecurity.hymini.RECONNECT_ADB";
    private static final int NOTIFICATION = 27;
    private static final long KEEP_ALIVE = TimeUnit.SECONDS.toNanos(12);
    private static final long TAP_AGE = TimeUnit.SECONDS.toNanos(6);
    private static volatile AdbService active;
    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(1);
    private final AtomicInteger pending = new AtomicInteger();
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private android.content.SharedPreferences prefs;
    private volatile AdbClient client;
    private volatile boolean stopped, ready;
    private volatile String status = "Conectando ADB…", report = "";
    private int failures, currentPort;
    private volatile int recoveries;
    private volatile long since;
    private volatile String peerAddress;
    private static long starting;
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.concurrent.atomic.AtomicBoolean switching = new java.util.concurrent.atomic.AtomicBoolean();
    private static final long RESTART_GUARD = 3000;

    static String summary() {
        AdbService service = active;
        if (service == null) return "Serviço ADB parado";
        long start = service.since;
        return service.status + "\nSessão ADB · " + (start==0 ? 0 : TimeUnit.NANOSECONDS.toSeconds(System.nanoTime()-start))
            + " s\nReconexões · " + service.recoveries + "\nComandos pendentes · " + service.pending.get();
    }

    static void clearHistory() {
        AdbService s = active;
        if (s != null) s.enqueue(() -> {
            s.history.clear();
            s.report = "";
            s.recoveries = 0;
        });
    }

    private boolean enqueue(Runnable task) {
        if (stopped) return false;
        try { worker.execute(task); return true; }
        catch (RejectedExecutionException e) { return false; }
    }

    static void selectKeyboard(Main a, boolean hy) {
        AdbService service = active;
        if (service == null || !enabled(a.p) || !service.ready) {
            a.message("Conecte primeiro em Opções → Internet ADB");
            return;
        }
        service.select(hy, false);
    }

    static void autoSelect(Main a) {
        AdbService service = active;
        if (service != null && service.ready && a.visible() && a.p.getBoolean(InputChoice.AUTO,false))
            service.select(true,true);
    }

    private void select(boolean hy, boolean automatic) {
        if (!switching.compareAndSet(false,true)) return;
        if (!enqueue(() -> {
            try {
                if (stopped || !ready || !enabled(prefs) || (automatic &&
                    (Main.foreground == null || !prefs.getBoolean(InputChoice.AUTO,false)))) return;
                String answer = InputChoice.select(client,prefs,peerAddress,hy);
                if (!automatic || !answer.equals("HY Mini já selecionado")) showResult(answer);
            } catch (Exception error) {
                if (!stopped) {
                    CrashLog.event("Troca de teclado · " + reason(error));
                    showResult("Confira o teclado e a versão 2.8 no projetor");
                }
            } finally { switching.set(false); }
        })) switching.set(false);
    }

    private void showResult(String message) {
        MAIN.post(() -> {
            Main a = Main.foreground;
            if (active == this && a != null && a.visible() && a.screen == 2)
                android.widget.Toast.makeText(a,message,android.widget.Toast.LENGTH_LONG).show();
        });
    }
    private long lastResponse;
    private boolean authNeeded;
    private ScheduledFuture<?> wake;
    private boolean scheduled;

    static boolean enabled(SharedPreferences prefs) {
        return prefs.getBoolean(ENABLED, prefs.getInt(PORT, 0) > 0) &&
                prefs.getBoolean("phone", false) && prefs.contains("token");
    }

    static void start(Main activity, boolean reconnect, int port) {
        if (!activity.visible() || !enabled(activity.p)) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (!reconnect && (active != null || now < starting)) return;
        starting = now + RESTART_GUARD;
        Intent intent = new Intent(activity, AdbService.class);
        if (reconnect) intent.setAction(RECONNECT).putExtra("port", port);
        try { activity.startService(intent); }
        catch (RuntimeException error) { starting = 0; CrashLog.event("Início ADB bloqueado"); activity.message("Abra o controle para conectar o ADB"); }
    }

    static void stop(Main activity) {
        starting = 0;
        activity.p.edit().putBoolean(ENABLED, false).apply();
        activity.stopService(new Intent(activity, AdbService.class));
    }

    static String status() {
        AdbService service = active;
        return service == null ? "ADB desativado" : service.status;
    }

    static String details() {
        AdbService service = active;
        return service == null ? "" : service.report;
    }

    static boolean send(AdbClient.Button key) {
        AdbService service = active;
        if (service == null || service.stopped || !enabled(service.prefs)) return false;
        if (service.pending.incrementAndGet() > 12) {
            service.pending.decrementAndGet();
            return true;
        }
        long at = System.nanoTime();
        try {
            service.worker.execute(() -> {
                try { service.deliver(key, at); }
                finally { service.pending.decrementAndGet(); }
            });
        } catch (RejectedExecutionException e) { service.pending.decrementAndGet(); return false; }
        return true;
    }

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("hy", 0);
        worker.setRemoveOnCancelPolicy(true);
        starting = 0;
        try {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("adb27", "Controle do projetor", NotificationManager.IMPORTANCE_LOW));
        startForeground(NOTIFICATION, notification());
        active = this;
        CrashLog.event("Serviço ADB iniciado");
        } catch (RuntimeException error) {
            stopped = true;
            CrashLog.loss("Início do serviço ADB · " + error.getClass().getSimpleName());
            Main a = Main.foreground;
            if (a != null && a.visible()) a.message("Android bloqueou o serviço ADB");
            stopSelf();
        }
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 27, new Intent(this, Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 28, new Intent(this, AdbService.class)
            .setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "adb27").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("HY Mini · Controle ativo").setContentText(status).setContentIntent(open)
            .setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,android.R.drawable.ic_menu_close_clear_cancel), "Desconectar", stop).build()).build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (stopped) return START_NOT_STICKY;
        if ((intent != null && STOP.equals(intent.getAction())) || !enabled(prefs)) {
            prefs.edit().putBoolean(ENABLED, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        boolean reconnect = intent != null && RECONNECT.equals(intent.getAction());
        int forced = reconnect ? intent.getIntExtra("port", 0) : 0;
        enqueue(() -> {
            if (stopped) return;
            if (reconnect) {
                authNeeded = false;
                failures = 0;
                closeTransport();
                cancelWake();
                connect(forced, forced == 0);
                plan();
            } else if (!scheduled && !ready && !authNeeded) {
                connect(0, false);
                plan();
            }
        });
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        stopped = true;
        if (active == this) active = null;
        CrashLog.loss(enabled(prefs) ? "Serviço ADB interrompido" : "ADB desligado pelo usuário");
        NetworkClose.later(client);
        worker.shutdownNow();
        super.onDestroy();
    }

    private void emit(String value) {
        if (stopped) return;
        boolean changed = !value.equals(status);
        status = value;
        report = "Reconexões · " + recoveries + "\n" + String.join("\n", history);
        if (!changed) return;
        MAIN.post(() -> {
            if (stopped || active != this) return;
            Main screen = Main.foreground;
            if (screen != null && screen.screen == 2 && enabled(screen.p)) screen.message(status);
            try { getSystemService(NotificationManager.class).notify(NOTIFICATION, notification()); }
            catch (RuntimeException failure) { CrashLog.event("Notificação indisponível"); }
        });
    }

    private void log(String entry) {
        if (history.size() == 8) history.removeFirst();
        history.addLast(entry);
    }

    private void cancelWake() {
        if (wake != null) wake.cancel(false);
        scheduled = false;
    }

    private void closeTransport() {
        AdbClient old = client;
        client = null;
        ready = false;
        since = 0;
        // All calls here are on the service's network worker.
        if (old != null) old.close();
    }

    private void plan() {
        cancelWake();
        if (stopped || authNeeded || !enabled(prefs)) return;
        long delay = ready ? 12 : Math.min(20, 1L << Math.min(failures, 4));
        scheduled = true;
        try { wake = worker.schedule(this::tick, delay, TimeUnit.SECONDS); }
        catch (RejectedExecutionException ignored) { scheduled = false; }
    }

    private void tick() {
        scheduled = false;
        if (stopped || !enabled(prefs)) return;
        if (ready && System.nanoTime() - lastResponse >= KEEP_ALIVE - TimeUnit.SECONDS.toNanos(1)) {
            try {
                client.probe();
                lastResponse = System.nanoTime();
            } catch (Exception e) {
                lost(e);
                connect(0, false);
            }
        } else if (!ready) connect(0, false);
        plan();
    }

    private String verifiedAddress() throws Exception {
        String id = prefs.getString("id", ""), token = prefs.getString("token", "");
        if (id.isEmpty() || token.isEmpty()) throw new IOException("Vínculo ausente");
        String address = prefs.getString("ip", "");
        if (!address.isEmpty()) {
            try {
                if (Link.local(InetAddress.getByName(address)) &&
                        Link.request(address, id, token, "ping").startsWith("Conectado")) return address;
            } catch (Exception ignored) { }
        }
        String[] found = new Discovery(this).find(id, "", "");
        if (!Link.request(found[0], id, token, "ping").startsWith("Conectado"))
            throw new IOException("Projetor não autenticado");
        prefs.edit().putString("ip", found[0]).apply();
        return found[0];
    }

    private boolean connect(int forced, boolean rediscover) {
        if (stopped || authNeeded || !enabled(prefs)) return false;
        closeTransport();
        emit(failures > 0 ? "Reconectando ADB…" : "Conectando ADB…");
        try {
            String address = verifiedAddress();
            if (stopped) return false;
            int saved = prefs.getInt(PORT, 0);
            int port = forced > 0 ? forced : saved;
            if (!rediscover && port > 0) {
                try { return open(address, port); }
                catch (Exception e) {
                    closeTransport();
                    if (authNeeded || stopped || e instanceof GeneralSecurityException || forced > 0) throw e;
                    log("Porta " + port + " · " + reason(e));
                }
            }
            String id = prefs.getString("id", ""), token = prefs.getString("token", "");
            try (AdbDiscovery discovery = new AdbDiscovery(this)) {
                AdbRoute route = discovery.find(address, id, token);
                port = route.select(saved);
                if (port == 0) throw new IOException("ADB clássico indisponível");
            }
            return open(address, port);
        } catch (Exception error) {
            closeTransport();
            failures = Math.min(failures + 1, 10);
            if (failures == 1) CrashLog.loss("Conexão ADB · " + reason(error));
            log(reason(error));
            emit(authNeeded ? "Autorize o ADB e reconecte" : "ADB · aguardando projetor");
            return false;
        }
    }

    private boolean open(String address, int port) throws Exception {
        if (stopped || !enabled(prefs)) return false;
        AdbClient session = new AdbClient();
        client = session;
        session.connect(address, port, getNoBackupFilesDir(), () -> {
            authNeeded = true;
            emit("Autorize no projetor · 45 s");
        });
        if (stopped || !enabled(prefs)) { closeTransport(); return false; }
        authNeeded = false;
        failures = 0;
        currentPort = port;
        peerAddress = address;
        since = System.nanoTime();
        CrashLog.event("ADB conectado");
        ready = true;
        lastResponse = System.nanoTime();
        prefs.edit().putInt(PORT, port).apply();
        emit("ADB ativo · " + currentPort);
        MAIN.post(() -> {
            Main screen = Main.foreground;
            if (active != this || screen == null || !screen.visible() || screen.screen != 2) return;
            if (!screen.searching && !address.equals(screen.address)) screen.search(address,false);
            autoSelect(screen);
        });
        return true;
    }

    private void lost(Exception error) {
        log(reason(error));
        closeTransport();
        CrashLog.loss("ADB · " + reason(error));
        recoveries++;
        failures = Math.min(10, failures + 1);
        emit("Reconectando ADB…");
    }

    private void deliver(AdbClient.Button key, long at) {
        if (stopped || authNeeded || !enabled(prefs) || System.nanoTime() - at > TAP_AGE) return;
        boolean retry = false;
        try {
            if (!ready && failures > 0 && scheduled) return;
            if (!ready && !connect(0, false)) return;
            if (stopped || !enabled(prefs) || System.nanoTime() - at > TAP_AGE) return;
            // An idle connection is checked before the key so retry cannot duplicate a command.
            if (System.nanoTime() - lastResponse > TimeUnit.SECONDS.toNanos(4)) {
                try { client.probe(); }
                catch (Exception error) {
                    lost(error);
                    if (key == AdbClient.Button.POWER || !connect(0, false)) return;
                    retry = true;
                }
            }
            if (stopped || !enabled(prefs) || System.nanoTime() - at > TAP_AGE) return;
            try { client.press(key); }
            catch (AdbClient.Refused error) {
                lost(error);
                if (retry || key == AdbClient.Button.POWER || !connect(0, false) ||
                        System.nanoTime() - at > TAP_AGE) return;
                client.press(key);
            }
            lastResponse = System.nanoTime();
            log(label(key) + " · OK");
            emit("ADB ativo · " + currentPort);
        } catch (AdbClient.Rejected e) {
            log(label(key) + " · recusado");
            emit("ADB ativo · " + currentPort);
        } catch (Exception e) {
            lost(e);
            log(label(key) + " · sem confirmação");
            if (key != AdbClient.Button.POWER) connect(0, false);
        } finally { if (ready || !scheduled) plan(); }
    }

    private String reason(Exception error) {
        if (error instanceof ConnectException) return "Porta recusada";
        if (error instanceof SocketTimeoutException) return "Tempo de resposta esgotado";
        if (error instanceof GeneralSecurityException) return "Falha na autenticação";
        if (error instanceof IOException) return error.getClass().getSimpleName();
        return "Falha " + error.getClass().getSimpleName();
    }

    private static String label(AdbClient.Button key) {
        switch (key) {
            case HOME: return "Início";
            case BACK: return "Voltar";
            case UP: return "Cima";
            case DOWN: return "Baixo";
            case LEFT: return "Esquerda";
            case RIGHT: return "Direita";
            case POWER: return "Energia";
            default: return key.name();
        }
    }
}
