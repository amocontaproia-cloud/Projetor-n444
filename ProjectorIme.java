package dev.lusecurity.hymini;

import android.content.*;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.UUID;
import java.util.concurrent.*;

/** Only a live editor may consume a phone edit. No editor content is read. */
public final class ProjectorIme extends InputMethodService {
    private static ProjectorIme active; // accessed on main thread
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private String field;
    private InputConnection target;
    private TextView caption;
    private String draft = "";

    static boolean allowed(EditorInfo editor) {
        if (editor == null || (editor.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0)
            return false;
        int type = editor.inputType;
        if ((type & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false;
        switch (type & InputType.TYPE_MASK_VARIATION) {
            case InputType.TYPE_TEXT_VARIATION_PASSWORD:
            case InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:
            case InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD:
                return false;
            default: return true;
        }
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }
    @Override public boolean onEvaluateInputViewShown() { return true; }

    @Override public View onCreateInputView() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xff15181d);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad, pad, pad);
        caption = new TextView(this);
        caption.setTextColor(0xffffffff);
        caption.setTextSize(16);
        bar.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        Button swap = new Button(this);
        swap.setText("Trocar teclado");
        swap.setOnClickListener(v -> getSystemService(InputMethodManager.class).showInputMethodPicker());
        bar.addView(swap);
        return bar;
    }

    @Override public void onStartInput(EditorInfo editor, boolean restarting) {
        super.onStartInput(editor, restarting);
        if (!restarting || !allowed(editor) || target != getCurrentInputConnection()) release();
    }

    @Override public void onStartInputView(EditorInfo editor, boolean restarting) {
        super.onStartInputView(editor, restarting);
        SharedPreferences prefs = getSharedPreferences("hy", 0);
        boolean paired = prefs.getBoolean("host", false) && prefs.contains("guest") && Hub.ready;
        if (!paired || !allowed(editor) || getCurrentInputConnection() == null) {
            release();
            if(caption!=null)caption.setText("Use outro teclado neste campo");
            return;
        }
        if (field == null || target != getCurrentInputConnection()) {
            release();
            active = this;
            target = getCurrentInputConnection();
            field = UUID.randomUUID().toString();
            FieldEvents.update(field);
        }
        if(caption!=null)caption.setText("HY Mini   ·   Digite no celular");
    }

    private void release() {
        if (active == this) {
            active = null;
            FieldEvents.update("-");
        }
        field = null;
        target = null;
        draft = "";
    }

    @Override public void onWindowHidden() { release(); super.onWindowHidden(); }
    @Override public void onFinishInputView(boolean finishing) { release(); super.onFinishInputView(finishing); }
    @Override public void onFinishInput() { release(); super.onFinishInput(); }
    @Override public void onDestroy() { release(); super.onDestroy(); }

    static String receive(String auth, String command) {
        String[] parts = command.split(":", 4);
        if (parts.length != 4 || parts[3].length() > 1500) return "INVALID";
        FutureTask<String> task = new FutureTask<>(() -> {
            ProjectorIme ime = active;
            if (ime == null || !parts[1].equals(ime.field) || !Hub.ready ||
                    !auth.equals(ime.getSharedPreferences("hy", 0).getString("guest", ""))) return "CLOSED";
            return ime.apply(parts[2], parts[3]);
        });
        MAIN.post(task);
        try { return task.get(1800, TimeUnit.MILLISECONDS); }
        catch (Exception e) { task.cancel(false); return "ERROR"; }
    }

    private String apply(String operation, String text) {
        EditorInfo info = getCurrentInputEditorInfo();
        if (!allowed(info) || target == null || target != getCurrentInputConnection()
                || !isInputViewShown()) return "CLOSED";
        boolean go = "go".equals(operation);
        boolean edit = "edit".equals(operation);
        boolean close = "close26".equals(operation);
        if (!go && !edit && !close && !"close".equals(operation)) return "INVALID";
        if ((go || edit || close) && !draft.equals(text)) {
            if (!(text.isEmpty() ? target.commitText("",1) : target.setComposingText(text, 1))) return "ERROR";
            draft = text;
        }
        if (edit) return "OK";
        target.finishComposingText();
        if (go) {
            int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
            if (info.actionLabel != null && info.actionId != 0) action = info.actionId;
            if (action <= EditorInfo.IME_ACTION_NONE || !target.performEditorAction(action)) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
            }
        }
        release();
        requestHideSelf(0);
        return "OK";
    }
}
