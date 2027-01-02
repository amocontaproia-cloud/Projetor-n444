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
            new Handler(Looper.getMainLooper()).postDelayed(() -> FieldEvents.update("-"), 25000);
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
            Link.contact(host, Link.PORT, Hub.id, token, "watch26", false, new Link.Observer() {
                SSLSocket channel;
                public void opened(SSLSocket value) { channel = value; }
                String prefix;
                int step;
                long start;
                final String[] values = {"Filmes 🎞️", "Filmes de ação!", "Filmes de ação", "", "ação: café"};
                void send(String action, String value) throws IOException {
                    java.io.DataOutputStream out = new java.io.DataOutputStream(channel.getOutputStream());
                    out.writeUTF("EDIT:" + step + ":" + prefix + action + ":" + value);
                    out.flush();
                }
                void checkText(String expected) throws Exception {
                    java.util.concurrent.FutureTask<String> actual = new java.util.concurrent.FutureTask<>(
                        () -> field.getText().toString());
                    runOnUiThread(actual);
                    if (!expected.equals(actual.get(2, java.util.concurrent.TimeUnit.SECONDS)))
                        throw new IOException("editor mismatch");
                }
                public void changed(String event) throws IOException {
                    try {
                        if (event.startsWith("FIELD:")) {
                            if (prefix == null && !event.equals("FIELD:-")) {
                                prefix = "ime25:" + event.substring(6) + ":";
                                start = System.nanoTime();
                                send("edit", values[0]);
                            }
                            return;
                        }
                        if (!event.equals("ACK:" + step + ":" + (step == 6 ? "CLOSED" : "OK")))
                            throw new IOException(event);
                        if (step < values.length) {
                            checkText(values[step]);
                            step++;
                            if (step < values.length) send("edit", values[step]);
                            else send("go", values[values.length - 1]);
                        } else if (step == 5) {
                            if (!submitted) throw new IOException("search action");
                            step++;
                            send("edit", "late");
                        } else {
                            long ms = (System.nanoTime() - start) / 1000000;
                            runOnUiThread(() -> state.setText("Editor PASS · " + ms + " ms"));
                            channel.close();
                        }
                    } catch (Exception e) {
                        runOnUiThread(() -> state.setText("FAIL " + e.getMessage()));
                        channel.close();
                    }
                }

            });
        } catch (Exception ignored) { }
    }
}
