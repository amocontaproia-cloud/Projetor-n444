package dev.lusecurity.hymini;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import java.io.EOFException;
import java.net.*;
import java.security.GeneralSecurityException;
import java.util.Locale;
import java.util.concurrent.*;

final class AdbMode {
    private static final String PORT = "adb_port";
    private final Main activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private String host;
    private String status = "Aguardando conexão com o HY Mini";
    private AdbClient client;
    private boolean ready;
    private final AdbQueue queue = new AdbQueue();
    private final java.util.ArrayDeque<String> events = new java.util.ArrayDeque<>();
    private boolean sending;
    private long lastResponse;
    private int recoveries;
    private int generation;
    private boolean finding;
    private String details = "";

    AdbMode(Main activity) { this.activity = activity; }

    void reset() {
        disconnect();
        events.clear();
        recoveries = 0;
        details = "";
        host = null;
        status = "Aguardando conexão com o HY Mini";
    }

    void destroy() {
        reset();
        worker.shutdownNow();
    }

    private void disconnect() {
        queue.clear();
        closeTransport();
    }

    private void closeTransport() {
        generation++;
        finding = false;
        if (client != null) client.close();
        client = null;
        ready = false;
        sending = false;
    }

    void forget() {
        disconnect();
        activity.p.edit().remove(PORT).apply();
        status = "Internet ADB desativado no celular";
    }

    // Called only after the paired HY Mini returned an authenticated ping.
    void verified(String address) {
        host = address;
        int port = activity.p.getInt(PORT, 0);
        status = "Pronto para testar";
        if (port != 0) detect();
    }

    void settings() {
        if (host == null) {
            activity.message("Conecte ao HY Mini primeiro");
            return;
        }
        String info = (details.isEmpty() ? host : details) + history();
        AlertDialog.Builder menu = new AlertDialog.Builder(activity)
            .setTitle("Internet ADB")
            .setMessage(status + "\n" + info + "\n\nBusca automática apenas no projetor pareado. Use uma rede de confiança e confirme o aviso no projetor, se aparecer.")
            .setPositiveButton("Testar e ativar", (d, i) -> detect())
            .setNeutralButton("Manual", (d, i) -> manual());
        if (activity.p.contains(PORT) || finding || client != null) {
            menu.setNegativeButton("Desativar", (d, i) -> {
                forget();
                activity.message(status);
            });
        } else {
            menu.setNegativeButton("Fechar", null);
        }
        menu.show();
    }

    private void detect() {
        queue.clear();
        discover();
    }

    private void discover() {
        if (host == null || finding) return;
        closeTransport();
        finding = true;
        int current = generation;
        String address = host;
        String id = activity.p.getString("id", "");
        String token = activity.p.getString("token", "");
        int saved = activity.p.getInt(PORT, 0);
        show("Buscando porta ADB…");
        worker.execute(() -> {
            try (AdbDiscovery discovery = new AdbDiscovery(activity)) {
                AdbRoute route = discovery.find(address, id, token);
                activity.runOnUiThread(() -> {
                    if (current != generation) return;
                    finding = false;
                    details = route.details(saved);
                    int port = route.select(saved);
                    if (port == 0) {
                        show("ADB clássico indisponível");
                        problem();
                    } else {
                        connect(port, false);
                    }
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (current != generation) return;
                    finding = false;
                    details = "Confira a conexão do projetor e escolha Buscar novamente.";
                    show("Falha ao consultar o HY Mini");
                    problem();
                });
            }
        });
    }

    private void manual() {
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setSingleLine();
        field.setText(String.valueOf(activity.p.getInt(PORT, 5555)));
        field.setSelectAllOnFocus(true);
        field.setGravity(17);
        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle("Porta do ADB clássico")
            .setMessage(host)
            .setView(field)
            .setPositiveButton("Conectar", null)
            .setNegativeButton("Cancelar", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int port = AdbRoute.port(field.getText().toString());
            if (port == 0) {
                field.setError("Porta inválida ou reservada pelo HY Mini");
                return;
            }
            dialog.dismiss();
            if (host != null) {
                details = host + " · Porta manual " + port;
                queue.clear();
                connect(port, false);
            }
        });
    }

    private void problem() {
        queue.clear();
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity)
            .setTitle(status)
            .setMessage(details + history() + "\n\nO áudio usa o HY Mini. Para navegar, confira Internet ADB ou ative HY Mini Controle no projetor.")
            .setPositiveButton("Configurar", (d, i) -> settings())
            .setNeutralButton("Copiar", (d, i) -> {
                android.content.ClipboardManager clipboard =
                    activity.getSystemService(android.content.ClipboardManager.class);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("HY Mini", status + "\n" + details + history()));
            })
            .setNegativeButton("Fechar", null).show();
    }

    private void show(String text) {
        status = text;
        activity.message(text);
    }

    private void log(String text) {
        if (events.size() == 5) events.removeFirst();
        events.addLast(text);
    }

    private String history() {
        if (events.isEmpty()) return "";
        return "\n\nReconexões · " + recoveries + "\n" + String.join("\n", events);
    }

    private void connect(int port, boolean fastRecovery) {
        closeTransport();
        String address = host;
        String id = activity.p.getString("id", "");
        String token = activity.p.getString("token", "");
        AdbClient session = new AdbClient();
        client = session;
        show((fastRecovery ? "Reconectando · " : "Testando ADB · ") + port);
        worker.execute(() -> {
            try {
                if (fastRecovery && !Link.request(address, id, token, "ping").startsWith("Conectado"))
                    throw new java.io.IOException("Vínculo indisponível");
                session.connect(address, port, activity.getNoBackupFilesDir(),
                    () -> activity.runOnUiThread(() -> {
                        if (client == session) show("Autorize no projetor · 45 s");
                    }));
                activity.runOnUiThread(() -> {
                    if (client != session) return;
                    ready = true;
                    lastResponse = System.nanoTime();
                    activity.p.edit().putInt(PORT, port).apply();
                    show("ADB ativo · " + port);
                    pump();
                });
            } catch (Exception error) {
                session.close();
                activity.runOnUiThread(() -> {
                    if (client != session) return;
                    String reason = explain(error);
                    log("Porta " + port + " · " + reason);
                    closeTransport();
                    if (fastRecovery && !status.startsWith("Autorize") &&
                            !(error instanceof GeneralSecurityException)) {
                        discover();
                    } else {
                        show(reason);
                        problem();
                    }
                });
            }
        });
    }

    boolean handle(String operation) {
        AdbClient.Button key;
        try { key = AdbClient.Button.valueOf(operation.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return false; }
        if (host == null || (!finding && client == null && !activity.p.contains(PORT))) return false;
        if (!ready && (key == AdbClient.Button.POWER || status.startsWith("Autorize"))) {
            activity.message("Aguarde o ADB ficar ativo");
            return true;
        }
        if (!queue.add(key, System.nanoTime())) {
            activity.message("Aguarde os toques anteriores");
            return true;
        }
        if (client == null && !finding) discover();
        else pump();
        return true;
    }

    private void pump() {
        if (sending || !ready || client == null) return;
        long now = System.nanoTime();
        AdbQueue.Tap tap = queue.next(now);
        if (tap == null) return;
        sending = true;
        AdbClient session = client;
        boolean idle = now - lastResponse > TimeUnit.SECONDS.toNanos(4);
        worker.execute(() -> {
            boolean sent = false;
            try {
                if (idle) session.probe();
                sent = true;
                session.press(tap.key);
                activity.runOnUiThread(() -> {
                    if (client != session) return;
                    lastResponse = System.nanoTime();
                    sending = false;
                    queue.completed();
                    long ms = TimeUnit.NANOSECONDS.toMillis(lastResponse - tap.time);
                    log(label(tap.key) + " · OK · " + ms + " ms");
                    show("ADB ativo · " + activity.p.getInt(PORT, 0));
                    pump();
                });
            } catch (Exception error) {
                boolean attempted = sent;
                activity.runOnUiThread(() -> failed(session, tap, attempted, error));
            }
        });
    }

    private void failed(AdbClient session, AdbQueue.Tap tap, boolean sent, Exception error) {
        if (client != session) return;
        sending = false;
        String key = label(tap.key);
        log(key + " · " + explain(error));
        if (sent && error instanceof AdbClient.Rejected) {
            queue.completed();
            show(key + " · recusado");
            pump();
            return;
        }
        boolean retry = queue.retry(tap, sent, error);
        closeTransport();
        if (!retry) {
            String warning = sent && !(error instanceof AdbClient.Refused)
                ? "Sem confirmação. Confira a tela antes de repetir."
                : "Toque não executado.";
            log(key + " · " + warning);
            android.widget.Toast.makeText(activity, key + " · " + warning,
                android.widget.Toast.LENGTH_LONG).show();
        }
        if (tap.key == AdbClient.Button.POWER) {
            show("Energia · confira a projeção");
            return;
        }
        recoveries++;
        connect(activity.p.getInt(PORT, 5555), true);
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
            case RECENT: return "Recentes";
            case NOTICE: return "Notificações";
            case PLAY: return "Reprodução";
            case PREV: return "Anterior";
            case NEXT: return "Próximo";
            case REW: return "Retroceder";
            case FF: return "Avançar";
            case STOP: return "Parar";
            default: return key.name();
        }
    }

    private String explain(Exception error) {
        if (error instanceof ConnectException) return "Conexão ADB recusada";
        if (error instanceof SocketTimeoutException)
            return status.startsWith("Autorize") ? "Autorização não confirmada" : "Sem resposta do ADB";
        if (error instanceof GeneralSecurityException) return "Falha na chave local do celular";
        if (error instanceof EOFException || error instanceof SocketException)
            return "O projetor encerrou a conexão ADB";
        return error.getMessage() == null ? "Falha na conexão ADB" : error.getMessage();
    }
}
