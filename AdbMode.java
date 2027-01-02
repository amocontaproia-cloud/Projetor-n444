package dev.lusecurity.hymini;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import java.util.Locale;

/** Activity adapter. Transport ownership is in AdbService. */
final class AdbMode {
    private final Main activity;
    private String host;

    AdbMode(Main activity) { this.activity = activity; }

    void reset() { host = null; }
    void destroy() { reset(); }

    void forget() {
        AdbService.stop(activity);
        activity.p.edit().remove(AdbService.PORT).apply();
    }

    void verified(String address) {
        host = address;
        if (AdbService.enabled(activity.p)) AdbService.start(activity, false, 0);
    }

    void settings() {
        boolean enabled = AdbService.enabled(activity.p);
        String address = host == null ? activity.p.getString("ip", "") : host;
        new AlertDialog.Builder(activity).setTitle("Internet ADB")
            .setMessage(AdbService.status() + "\n" + address + "\n" + AdbService.details() +
                "\n\nConexão persistente. Use apenas uma rede de confiança.")
            .setPositiveButton(enabled ? "Reconectar" : "Testar e ativar", (d,i) -> activate(0))
            .setNeutralButton("Manual", (d,i) -> manual())
            .setNegativeButton(enabled ? "Desativar" : "Fechar", (d,i) -> {
                if (enabled) { AdbService.stop(activity); activity.message("ADB desativado"); }
            }).show();
    }

    private void activate(int port) {
        if (!activity.p.contains("token")) { activity.message("Pareie o projetor primeiro"); return; }
        activity.p.edit().putBoolean(AdbService.ENABLED, true).apply();
        AdbService.start(activity, true, port);
    }

    private void manual() {
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setSingleLine();
        field.setText(String.valueOf(activity.p.getInt(AdbService.PORT, 5555)));
        field.setSelectAllOnFocus(true);
        field.setGravity(17);
        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle("Porta do ADB clássico").setView(field)
            .setPositiveButton("Conectar", null).setNegativeButton("Cancelar", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int port = AdbRoute.port(field.getText().toString());
            if (port == 0) { field.setError("Porta inválida"); return; }
            dialog.dismiss();
            activate(port);
        });
    }

    boolean handle(String operation) {
        AdbClient.Button key;
        try { key = AdbClient.Button.valueOf(operation.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return false; }
        if (!AdbService.enabled(activity.p)) return false;
        if (!AdbService.send(key)) {
            AdbService.start(activity, false, 0);
            activity.message("Conectando ADB…");
        }
        return true;
    }
}
