package dev.lusecurity.hymini;

import android.app.Activity;
import android.os.*;
import android.text.InputType;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.IOException;
import javax.net.ssl.SSLSocket;

/** Ephemeral emulator fixture. Never packaged in the distribution APK. */
public final class EditorTest extends Activity {
    private EditText field;
    private TextView state;
    private volatile boolean submitted;

    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (getIntent().getBooleanExtra("notify", false)) {
            FieldEvents.update(java.util.UUID.randomUUID().toString());
            new Handler(Looper.getMainLooper()).postDelayed(() -> FieldEvents.update("-"), 16000);
            finish();
            return;
        }
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(1);
        field = new EditText(this);
        field.setHint("Test editor");
        field.setSingleLine(true);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setOnEditorActionListener((v,a,e) -> {
            submitted = a == EditorInfo.IME_ACTION_SEARCH;
            return true;
        });
        state = new TextView(this);
        layout.addView(state);
        layout.addView(field);
        setContentView(layout);
        field.requestFocus();
        field.postDelayed(() -> getSystemService(InputMethodManager.class)
            .showSoftInput(field, InputMethodManager.SHOW_IMPLICIT), 600);
        new Thread(this::simulatePhone).start();
    }

    private void simulatePhone() {
        try {
            EditorInfo sensitive = new EditorInfo();
            for (int variation : new int[]{129,145,225,18,0}) {
                sensitive.inputType = variation;
                if (ProjectorIme.allowed(sensitive)) throw new IOException("privacy check");
            }
            String host = Link.lanes().get(0).getAddress().getHostAddress();
            String token = getSharedPreferences("hy",0).getString("guest","");
            Link.contact(host, Link.PORT, Hub.id, token, "watch25", false, new Link.Observer() {
                SSLSocket channel;
                public void opened(SSLSocket value) { channel = value; }
                public void changed(String event) throws IOException {
                    if (event.equals("FIELD:-")) return;
                    try {
                        Thread.sleep(650);
                        String prefix = "ime25:" + event.substring(6) + ":";
                        for (String value : new String[]{"Filmes", "Filmes de ação!", "Filmes de ação", "", "ação: café"}) {
                            String reply = Link.request(host, Hub.id, token, prefix+"edit:"+value);
                            if (!reply.equals("OK")) throw new IOException(reply);
                            Thread.sleep(320);
                            java.util.concurrent.FutureTask<String> actual = new java.util.concurrent.FutureTask<>(
                                () -> field.getText().toString());
                            runOnUiThread(actual);
                            if (!value.equals(actual.get())) throw new IOException("editor mismatch");
                        }
                        String reply = Link.request(host, Hub.id, token, prefix+"go:ação: café");
                        Thread.sleep(500);
                        if (!submitted || !reply.equals("OK")) throw new IOException("search action");
                        if (!Link.request(host, Hub.id, token, prefix+"edit:late").equals("CLOSED"))
                            throw new IOException("stale field");
                        runOnUiThread(() -> state.setText("Editor PASS"));
                    } catch (Exception e) {
                        runOnUiThread(() -> state.setText("FAIL " + e.getMessage()));
                    } finally { channel.close(); }
                }
            });
        } catch (Exception ignored) { }
    }
}
