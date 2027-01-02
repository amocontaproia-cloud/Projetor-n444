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

    AdbMode(Main activity) { this.activity = activity; }

    void reset() {
        disconnect();
        host = null;
        status = "Aguardando conexão com o HY Mini";
    }

    void destroy() {
        reset();
        worker.shutdownNow();
    }

    private void disconnect() {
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
        if (port != 0) connect(port);
    }

    void settings() {
        if (host == null) {
            activity.message("Conecte ao HY Mini primeiro");
            return;
        }
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setSingleLine();
        field.setText(String.valueOf(activity.p.getInt(PORT, 5555)));
        field.setSelectAllOnFocus(true);
        field.setGravity(17);
        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle("Internet ADB")
            .setMessage(status + "\n\nAtive Internet ADB no projetor. Use apenas uma rede de confiança. Se aparecer uma solicitação, confirme no projetor.\n\n" + host + "   ·   Porta")
            .setView(field)
            .setPositiveButton("Testar e ativar", null)
            .setNegativeButton("Fechar", null)
            .setNeutralButton("Desativar", (d, i) -> {
                forget();
                activity.message(status);
            }).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int port;
            try { port = Integer.parseInt(field.getText().toString()); }
            catch (NumberFormatException e) { port = 0; }
            if (port < 1 || port > 65535) {
                field.setError("Use uma porta entre 1 e 65535");
                return;
            }
            dialog.dismiss();
            if (host != null) connect(port);
        });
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
                    show("HY300 · ADB ativo");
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
        if (client == null) {
            if (!activity.p.contains(PORT) || host == null) return false;
            connect(activity.p.getInt(PORT, 5555));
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
                        show("HY300 · ADB ativo");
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
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                new AlertDialog.Builder(activity).setTitle("Internet ADB")
                    .setMessage(reason + "\n\nConfira a opção Internet ADB no projetor. A porta 5555 é uma sugestão. O áudio continua disponível pelo Wi-Fi.")
                    .setPositiveButton("Configurar", (d, i) -> settings())
                    .setNegativeButton("Fechar", null).show();
            }
        });
    }

    private String explain(Exception error) {
        if (error instanceof ConnectException) return "Conexão recusada na porta selecionada";
        if (error instanceof SocketTimeoutException)
            return status.startsWith("Autorize") ? "Autorização não confirmada" : "Sem resposta do ADB";
        if (error instanceof GeneralSecurityException) return "Falha na chave local do celular";
        if (error instanceof EOFException || error instanceof SocketException)
            return "O projetor encerrou a conexão ADB";
        return error.getMessage() == null ? "Falha na conexão ADB" : error.getMessage();
    }
}
