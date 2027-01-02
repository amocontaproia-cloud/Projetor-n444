package dev.lusecurity.hymini;

import android.app.AlertDialog;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
import javax.net.ssl.SSLSocket;

/** Foreground-only event stream, independent of the navigation queue. */
final class LiveKeyboard {
    private final Main activity;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService listener = Executors.newSingleThreadExecutor();
    private final ExecutorService edits = Executors.newSingleThreadExecutor();
    private volatile int generation;
    private volatile SSLSocket socket;
    private String host, id, token, field = "-";
    private AlertDialog dialog;
    private EditText input;
    private TextView hint;
    private boolean busy, closing;
    private String next;
    private final Runnable flush = this::send;

    LiveKeyboard(Main activity) { this.activity = activity; }

    void verified(String address) {
        reset();
        host = address;
        id = activity.p.getString("id", "");
        token = activity.p.getString("token", "");
        resume();
    }

    void resume() {
        if (Main.foreground != activity || host == null || !activity.p.getBoolean("live25", true)) return;
        final int epoch = ++generation;
        String address = host, peer = id, secret = token;
        listener.execute(() -> watch(epoch, address, peer, secret));
    }

    private void watch(int epoch, String address, String peer, String secret) {
        if (generation != epoch) return;
        try {
            Link.contact(address, Link.PORT, peer, secret, "watch25", false, new Link.Observer() {
                public void opened(SSLSocket channel) throws IOException {
                    socket = channel;
                    if (generation != epoch) throw new IOException();
                }

                public void changed(String message) throws IOException {
                    if (generation != epoch || !message.startsWith("FIELD:")) throw new IOException();
                    String value = message.substring(6);
                    if (!value.equals("-") && !value.matches("[a-f0-9-]{36}")) throw new IOException();
                    ui.post(() -> {
                        if (epoch != generation || field.equals(value)) return;
                        dismiss();
                        field = value;
                        if (!value.equals("-")) open();
                    });
                }
            });
        } catch (Exception ignored) {
            ui.post(() -> {
                if (epoch != generation) return;
                dismiss();
                field = "-";
                ui.postDelayed(() -> { if (epoch == generation) resume(); }, 5000);
            });
        }
    }

    void pause() {
        generation++;
        SSLSocket old = socket;
        socket = null;
        if (old != null) try { old.close(); } catch (IOException ignored) { }
        ui.removeCallbacksAndMessages(null);
        dismiss();
        field = "-";
    }

    void reset() { pause(); host = id = token = null; }
    void destroy() { reset(); listener.shutdownNow(); edits.shutdownNow(); }

    private void dismiss() {
        ui.removeCallbacks(flush);
        if (dialog != null) dialog.dismiss();
        dialog = null;
        input = null;
        hint = null;
        next = null;
        closing = busy = false;
    }

    private void open() {
        if (Main.foreground != activity || activity.isFinishing() || activity.isDestroyed()) return;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = activity.dp(22);
        panel.setPadding(pad, activity.dp(12), pad, activity.dp(4));
        input = new EditText(activity);
        input.setHint("Digite para pesquisar");
        input.setSingleLine(true);
        input.setTextSize(21);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1500)});
        panel.addView(input, -1, -2);
        hint = new TextView(activity);
        hint.setText("O texto aparece no projetor enquanto você digita.");
        hint.setTextSize(14);
        panel.addView(hint, -1, -2);
        dialog = new AlertDialog.Builder(activity)
            .setTitle("Pesquisa no projetor").setView(panel)
            .setNegativeButton("Fechar", null).setPositiveButton("Pesquisar", null).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d -> finish("close"));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int count, int after) { }
            public void onTextChanged(CharSequence s, int i, int before, int count) { }
            public void afterTextChanged(Editable value) {
                if (closing || input == null) return;
                next = "edit";
                hint.setText("Sincronizando…");
                ui.removeCallbacks(flush);
                ui.postDelayed(flush, 90);
            }
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) finish("go");
            return true;
        });
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v -> finish("go"));
        dialog.getButton(-2).setOnClickListener(v -> finish("close"));
        input.post(() -> {
            if (input != null) activity.getSystemService(InputMethodManager.class)
                .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void finish(String action) {
        if (closing || input == null) return;
        closing = true;
        next = action;
        input.setEnabled(false);
        ui.removeCallbacks(flush);
        send();
    }

    private void send() {
        if (busy || next == null || input == null) return;
        busy = true;
        int epoch = generation;
        String action = next, session = field, address = host, peer = id, secret = token;
        next = null;
        String value = action.equals("close") ? "" : input.getText().toString();
        edits.execute(() -> {
            if (epoch != generation) return;
            String reply;
            try {
                reply = Link.request(address, peer, secret, "ime25:" + session + ":" + action + ":" + value);
            } catch (Exception e) { reply = "ERROR"; }
            String result = reply;
            ui.post(() -> {
                if (epoch != generation || !session.equals(field) || input == null) return;
                busy = false;
                if ("CLOSED".equals(result)) { dismiss(); return; }
                if (!"OK".equals(result)) {
                    closing = false;
                    next = null;
                    input.setEnabled(true);
                    hint.setText("Sem confirmação. Confira o campo no projetor.");
                } else if (!action.equals("edit")) {
                    dismiss();
                } else if (next != null) send();
                else hint.setText("Enviado ao projetor");
            });
        });
    }

    void options() {
        boolean enabled = activity.p.getBoolean("live25", true);
        new AlertDialog.Builder(activity).setTitle("Teclado automático")
            .setMessage("No projetor, abra o HY Mini e escolha Teclado. Ative e selecione HY Mini Teclado. Mantenha este controle aberto no celular.\n\nFunciona em campos de texto compatíveis. Não use para informações privadas.")
            .setPositiveButton(enabled ? "Desativar" : "Ativar", (d,i) -> {
                activity.p.edit().putBoolean("live25", !enabled).apply();
                if (enabled) pause(); else resume();
            }).setNegativeButton("Voltar", null).show();
    }
}
