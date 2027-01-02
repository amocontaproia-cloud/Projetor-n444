package dev.lusecurity.hymini;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
import javax.net.ssl.SSLSocket;

/** A single foreground TLS stream carries editor events and edit acknowledgements. */
final class LiveKeyboard {
    private final Main activity;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService listener = Executors.newSingleThreadExecutor();
    private final ExecutorService writes = Executors.newSingleThreadExecutor();
    private volatile int generation;
    private boolean destroyed;
    private volatile SSLSocket socket;
    private String host, id, token, field = "-", next, inFlight;
    private FrameLayout root;
    private LinearLayout dock;
    private EditText input;
    private TextView status;
    private boolean connected, watching, busy, closing, dirty;
    // Short-lived RAM only. An old search cannot be restored into a different editor.
    static final class Draft {
        final String field, text;
        final boolean dirty;
        final long time = SystemClock.elapsedRealtime();
        Draft(String field,String text,boolean dirty) {
            this.field=field; this.text=text; this.dirty=dirty;
        }
    }
    private Draft draft;
    void clearDraft() { draft=null; }
    Object retain() { return draft; }
    void restore(Object value) { if (value instanceof Draft) draft=(Draft)value; }
    String describe(){
        if(!activity.p.getBoolean("live25",true))return "teclado automático desativado";
        return "teclado " + (connected ? (input!=null ? "em edição" : "conectado") :
            watching ? "conectando" : "sem conexão") + " · envios pendentes " + ((busy?1:0)+(next==null?0:1));
    }
    private int failures;
    private long serial, awaiting;
    private Runnable timeout;
    private final Runnable flush = this::send;

    LiveKeyboard(Main activity) { this.activity = activity; }

    void attach(FrameLayout view) { root = view; }

    void verified(String address) {
        reset();
        host = address;
        id = activity.p.getString("id", "");
        token = activity.p.getString("token", "");
        resume();
    }

    void resume() {
        if (destroyed || watching || Main.foreground != activity || host == null ||
                !activity.p.getBoolean("live25", true)) return;
        watching = true;
        int epoch = ++generation;
        String address = host, peer = id, secret = token;
        listener.execute(() -> watch(epoch, address, peer, secret));
    }

    private void watch(int epoch, String address, String peer, String secret) {
        if (generation != epoch) return;
        try {
            Link.contact(address, Link.PORT, peer, secret, "watch26", false, new Link.Observer() {
                public void opened(SSLSocket channel) throws IOException {
                    socket = channel;
                    if (generation != epoch) throw new IOException();
                }

                public void changed(String message) throws IOException {
                    if (generation != epoch) throw new IOException();
                    if (message.startsWith("FIELD:")) {
                        String value = message.substring(6);
                        if (!value.equals("-") && !value.matches("[a-f0-9-]{36}")) throw new IOException();
                        ui.post(() -> field(epoch, value));
                    } else if (message.startsWith("ACK:")) {
                        String[] parts = message.split(":", 3);
                        if (parts.length != 3) throw new IOException();
                        long request;
                        try { request = Long.parseLong(parts[1]); }
                        catch (NumberFormatException e) { throw new IOException(e); }
                        ui.post(() -> acknowledge(epoch, request, parts[2]));
                    } else throw new IOException("Atualize o projetor");
                }
            });
        } catch (Exception ignored) {
            ui.post(() -> {
                if (epoch != generation) return;
                if (connected || failures==0) CrashLog.loss("Teclado · " + ignored.getClass().getSimpleName());
                disconnected();
                long delay = Math.min(4000, 300L << Math.min(failures++, 4));
                ui.postDelayed(() -> { if (epoch == generation) resume(); }, delay);
            });
        }
    }

    private void field(int epoch, String value) {
        if (epoch != generation) return;
        boolean returning = !connected;
        connected = true;
        failures = 0;
        if (!value.equals(field)) {
            dismiss();
            field = value;
            if (!value.equals("-")) open();
            else clearDraft();
        } else if (returning && input != null) {
            note("");
            if (dirty && !closing) { next = "edit"; send(); }
        }
    }

    private void disconnected() {
        watching = connected = false;
        socket = null;
        if (timeout != null) ui.removeCallbacks(timeout);
        busy = false;
        awaiting = 0;
        if (input == null) return;
        if (closing) {
            closing = false;
            next = null;
            input.setEnabled(true);
            note("Confira a pesquisa antes de repetir");
        } else {
            if ("edit".equals(inFlight)) dirty = true;
            note("Reconectando…");
        }
        inFlight = null;
    }

    void pause() {
        if (input != null && !closing && !field.equals("-"))
            draft = new Draft(field, input.getText().toString(),dirty || busy);
        generation++;
        watching = connected = false;
        SSLSocket old = socket;
        socket = null;
        NetworkClose.later(old);
        ui.removeCallbacksAndMessages(null);
        dismiss();
        field = "-";
        failures = 0;
    }

    void reset() { pause(); host = id = token = null; }
    void detach(){ reset();clearDraft();root=null; }
    void destroy() { destroyed = true; reset(); listener.shutdown(); writes.shutdown(); root=null; }

    private void dismiss() {
        ui.removeCallbacks(flush);
        if (timeout != null) ui.removeCallbacks(timeout);
        EditText old = input;
        input = null;
        if (old != null) {
            old.setOnEditorActionListener(null);
            if (old.isAttachedToWindow() && old.getWindowToken()!=null) {
                try { activity.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(old.getWindowToken(), 0); }
                catch (RuntimeException error) { CrashLog.event("Android não ocultou o teclado"); }
            }
        }
        if (dock != null && dock.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup) dock.getParent()).removeView(dock);
        dock = null;
        input = null;
        status = null;
        next = inFlight = null;
        awaiting = 0;
        closing = busy = dirty = false;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(activity.dp(radius));
        return d;
    }

    private TextView action(String text, String label) {
        TextView button = new TextView(activity);
        button.setText(text);
        button.setTextSize(21);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(0xfff4f4f6);
        button.setContentDescription(label);
        button.setBackground(shape(0xff34363b, 22));
        button.setFocusable(true);
        return button;
    }

    private void open() {
        if (root == null || Main.foreground != activity || activity.isFinishing() ||
                activity.isDestroyed()) return;
        dock = new LinearLayout(activity);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(10));
        dock.setBackground(shape(0xff1b1d21, 22));
        dock.setElevation(activity.dp(12));
        dock.setClickable(true);

        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        dock.addView(row, -1, -2);
        TextView close = action("×", "Fechar teclado remoto");
        row.addView(close, activity.dp(44), activity.dp(44));
        close.setOnClickListener(v -> finish("close26"));

        input = new EditText(activity);
        input.setHint("Pesquisar no projetor");
        input.setContentDescription("Pesquisa no projetor");
        input.setSingleLine(true);
        input.setTextSize(17);
        input.setTextColor(0xfff9f9fb);
        input.setHintTextColor(0xffaaadb3);
        input.setPadding(activity.dp(14), 0, activity.dp(10), 0);
        input.setBackground(shape(0xff34363b, 22));
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING |
                EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1500)});
        LinearLayout.LayoutParams fieldLayout = new LinearLayout.LayoutParams(0, activity.dp(48), 1);
        fieldLayout.setMargins(activity.dp(8), 0, activity.dp(8), 0);
        row.addView(input, fieldLayout);

        TextView search = action("↵", "Pesquisar");
        search.setTextColor(0xff202226);
        search.setBackground(shape(0xfff1f1f4, 22));
        row.addView(search, activity.dp(44), activity.dp(44));
        search.setOnClickListener(v -> finish("go"));
        status = new TextView(activity);
        status.setTextSize(11);
        status.setTextColor(0xffb3b7be);
        status.setGravity(Gravity.CENTER);
        status.setVisibility(View.GONE);
        dock.addView(status, -1, -2);

        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        position.setMargins(activity.dp(8), 0, activity.dp(8), activity.dp(4));
        root.addView(dock, position);
        EditText editor = input;
        Draft previous = draft;
        clearDraft();
        if (previous!=null && field.equals(previous.field) && SystemClock.elapsedRealtime()-previous.time < 300000) {
            editor.setText(previous.text);
            editor.setSelection(editor.length());
            if (previous.dirty) { dirty = true; next = "edit"; ui.post(flush); }
        }
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int count, int after) { }
            public void onTextChanged(CharSequence s, int i, int before, int count) { }
            public void afterTextChanged(Editable value) {
                if (closing || input != editor) return;
                dirty = true;
                next = "edit";
                // Do not debounce every letter. Coalesce only while the last value is in flight.
                if (!busy) { ui.removeCallbacks(flush); ui.post(flush); }
            }
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (v==input && (event == null || event.getAction() == KeyEvent.ACTION_DOWN)) finish("go");
            return true;
        });
        editor.requestFocus();
        editor.postDelayed(() -> {
            if (editor == input && activity.visible() && editor.isAttachedToWindow()) {
                try { activity.getSystemService(InputMethodManager.class).showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT); }
                catch (RuntimeException e) { note("Toque no campo para digitar"); }
            }
        }, 60);
    }

    boolean back() {
        if (input == null) return false;
        finish("close26");
        return true;
    }

    private void note(String message) {
        if (status == null) return;
        status.setText(message);
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void finish(String action) {
        if (closing || input == null) return;
        if (!connected) {
            note("Aguarde a reconexão");
            return;
        }
        clearDraft();
        closing = true;
        next = action;
        input.setEnabled(false);
        ui.removeCallbacks(flush);
        send();
    }

    private void send() {
        SSLSocket channel = socket;
        if (destroyed || !connected || channel == null || busy || next == null || input == null) return;
        busy = true;
        int epoch = generation;
        long request = awaiting = ++serial;
        String action = inFlight = next, session = field;
        next = null;
        String value = input.getText().toString();
        if (action.equals("edit")) dirty = false;
        timeout = () -> {
            if (epoch == generation && awaiting == request) {
                NetworkClose.later(channel);
            }
        };
        ui.postDelayed(timeout, 3500);
        writes.execute(() -> {
            if (epoch != generation) return;
            try {
                DataOutputStream out = new DataOutputStream(channel.getOutputStream());
                // Close keeps the most recent text too, even if the last edit was pending.
                out.writeUTF("EDIT:" + request + ":ime25:" + session + ":" + action + ":" + value);
                out.flush();
            } catch (IOException | RuntimeException e) {
                NetworkClose.later(channel);
            }
        });
    }

    private void acknowledge(int epoch, long request, String result) {
        if (epoch != generation || request != awaiting || input == null) return;
        if (timeout != null) ui.removeCallbacks(timeout);
        String action = inFlight;
        busy = false;
        awaiting = 0;
        inFlight = null;
        if ("CLOSED".equals(result)) { dismiss(); return; }
        if (!"OK".equals(result)) {
            closing = false;
            dirty = true;
            next = null;
            input.setEnabled(true);
            note("Confira o campo no projetor");
        } else if (!"edit".equals(action)) {
            dismiss();
        } else if (next != null) {
            send();
        } else {
            note("");
        }
    }

    void options() {
        boolean enabled = activity.p.getBoolean("live25", true);
        new AlertDialog.Builder(activity).setTitle("Teclado automático")
            .setMessage("No projetor, abra o HY Mini e escolha Teclado. Ative e selecione HY Mini Teclado. Mantenha este controle aberto no celular.\n\nNão use para informações privadas.")
            .setPositiveButton(enabled ? "Desativar" : "Ativar", (d,i) -> {
                activity.p.edit().putBoolean("live25", !enabled).apply();
                if (enabled) {
                    activity.p.edit().putBoolean(InputChoice.AUTO,false).apply();
                    pause();clearDraft();
                } else resume();
            }).setNegativeButton("Voltar", null).show();
    }
}
