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
    private int pending;
    private int generation;
    private boolean finding;
    private String details = "";

    AdbMode(Main activity) { this.activity = activity; }

    void reset() {
        disconnect();
        details = "";
        host = null;
        status = "Aguardando conexão com o HY Mini";
    }

    void destroy() {
        reset();
        worker.shutdownNow();
    }

    private void disconnect() {
        generation++;
        finding = false;
        if (client != null) client.close();
        client = null;
        ready = false;
        pending = 0;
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
        String info = details.isEmpty() ? host : details;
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
        if (host == null || finding) return;
        disconnect();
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
                        connect(port);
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
                connect(port);
            }
        });
    }

    private void problem() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity)
            .setTitle(status)
            .setMessage(details + "\n\nO áudio usa o HY Mini. Para navegar, confira Internet ADB ou ative HY Mini Controle no projetor.")
            .setPositiveButton("Configurar", (d, i) -> settings())
            .setNeutralButton("Copiar", (d, i) -> {
                android.content.ClipboardManager clipboard =
                    activity.getSystemService(android.content.ClipboardManager.class);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("HY Mini", status + "\n" + details));
            })
            .setNegativeButton("Fechar", null).show();
    }

    private void show(String text) {
        status = text;
        activity.message(text);
    }

    private void connect(int port) {
        disconnect();
        String address = host;
        AdbClient session = new AdbClient();
        client = session;
        show("Testando ADB · " + port);
        worker.execute(() -> {
            try {
                session.connect(address, port, activity.getNoBackupFilesDir(),
                    () -> activity.runOnUiThread(() -> {
                        if (client == session) show("Autorize no projetor · 45 s");
                    }));
                activity.runOnUiThread(() -> {
                    if (client != session) return;
                    ready = true;
                    activity.p.edit().putInt(PORT, port).apply();
                    show("ADB ativo · " + activity.p.getInt(PORT, 0));
                });
            } catch (Exception error) {
                failure(session, error);
            }
        });
    }

    boolean handle(String operation) {
        AdbClient.Button key;
        try { key = AdbClient.Button.valueOf(operation.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return false; }
        if (finding) return true;
        if (client == null) {
            if (!activity.p.contains(PORT) || host == null) return false;
            detect();
            return true;
        }
        if (!ready || pending >= 5) {
            activity.message(status);
            return true;
        }
        AdbClient session = client;
        pending++;
        worker.execute(() -> {
            try {
                session.press(key);
                activity.runOnUiThread(() -> {
                    if (client == session) {
                        pending--;
                        show("ADB ativo · " + activity.p.getInt(PORT, 0));
                    }
                });
            } catch (Exception error) {
                failure(session, error);
            }
        });
        return true;
    }

    private void failure(AdbClient session, Exception error) {
        session.close();
        activity.runOnUiThread(() -> {
            if (client != session) return;
            String reason = explain(error);
            disconnect();
            show(reason);
            problem();
        });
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
