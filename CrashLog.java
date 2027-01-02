package dev.lusecurity.hymini;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

/** Private, bounded history. Callers pass fixed event labels, never network payloads. */
public final class CrashLog extends Application {
    private static final String FILE = "last-crash.txt";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static SharedPreferences records;
    static final int EXPORT = 280;
    static final String VERSION = "HY Mini 2.8";
    private static String stamp(long ms) {
        return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(new Date(ms));
    }

    @Override public void onCreate() {
        super.onCreate();
        records = getSharedPreferences("health", MODE_PRIVATE);
        Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try (PrintWriter out = new PrintWriter(new FileWriter(new File(getFilesDir(), FILE)))) {
                out.println(VERSION + " · " + stamp(System.currentTimeMillis()));
                out.println("Thread " + (thread == Looper.getMainLooper().getThread() ? "principal" : "auxiliar") + " #" + thread.getId());
                Throwable cause = error;
                for (int level = 0; cause != null && level < 4; level++, cause = cause.getCause()) {
                    out.println(cause.getClass().getName());
                    StackTraceElement[] trace = cause.getStackTrace();
                    for (int i = 0; i < Math.min(trace.length, 30); i++) out.println(trace[i]);
                }
            } catch (Throwable ignored) { /* Preserve the original uncaught exception. */ }
            if (system != null) system.uncaughtException(thread, error);
            else android.os.Process.killProcess(android.os.Process.myPid());
        });
    }

    static void event(String name) { add(name, false); }
    static void loss(String name) { add(name, true); }
    private static synchronized void add(String name, boolean loss) {
        String entry = stamp(System.currentTimeMillis()) + "  " + name;
        String old = records.getString("events", "");
        String[] lines = old.split("\n", 20);
        StringBuilder log = new StringBuilder(entry);
        for(int i=0;i<Math.min(lines.length,19);i++)
            if (!lines[i].isEmpty()) log.append('\n').append(lines[i]);
        SharedPreferences.Editor edit = records.edit().putString("events",log.toString());
        if (loss) edit.putString("loss", entry);
        edit.apply();
    }

    private static String cause(int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_CRASH: return "Falha Java";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Falha nativa";
            case ApplicationExitInfo.REASON_ANR: return "App sem resposta (ANR)";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "Pouca memória";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "Parada solicitada pelo usuário";
            case ApplicationExitInfo.REASON_USER_STOPPED: return "Perfil de usuário encerrado";
            case ApplicationExitInfo.REASON_SIGNALED: return "Sinal do sistema";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "Uso excessivo de recursos";
            case ApplicationExitInfo.REASON_PACKAGE_UPDATED: return "Atualização";
            default: return "Outro motivo (" + reason + ")";
        }
    }

    private static String report(Context c, String state) {
        StringBuilder b = new StringBuilder(VERSION + " · " + stamp(System.currentTimeMillis()) +
            "\n" + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE +
            " (API " + Build.VERSION.SDK_INT + ")\n" + state +
            "\nMemória do processo (PSS) · " + Debug.getPss()/1024 + " MiB" +
            "\nCPU acumulada · " + android.os.Process.getElapsedCpuTime() + " ms" +
            "\nÚltima desconexão · " + records.getString("loss","sem registro") +
            "\n\nEventos recentes\n" + records.getString("events","Sem eventos") +
            "\n\nEncerramentos informados pelo Android\n");
        int start = b.length();
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                long since = records.getLong("since",0);
                for (ApplicationExitInfo e : c.getSystemService(ActivityManager.class)
                        .getHistoricalProcessExitReasons(c.getPackageName(),0,6)) {
                    if (e.getTimestamp() > since)
                        b.append(stamp(e.getTimestamp())).append("  ").append(cause(e.getReason())).append('\n');
                }
            } catch (RuntimeException e) { b.append("Histórico do sistema indisponível\n"); }
        } else b.append("Requer Android 11\n");
        if (b.length() == start) b.append("Sem registro recente\n");
        b.append("\nÚltima falha Java\n");
        try (BufferedReader in = new BufferedReader(new FileReader(new File(c.getFilesDir(), FILE)))) {
            String line;
            while ((line = in.readLine()) != null && b.length() < 15000) b.append(line).append('\n');
        } catch (FileNotFoundException e) { b.append("Sem registro local"); }
          catch (IOException e) { b.append("Erro de leitura"); }
        return b.toString();
    }

    static void show(Main a) {
        String snapshot = (a.screen == 1 ? "Projetor · " + (Hub.ready ? "receptor ativo" : "receptor parado")
            + "\nTeclado · " + KeyboardSetup.state(a) + "\nADB · controlado pelo celular"
            : "Celular · " + a.live.describe() + "\n" + AdbService.summary()) +
            "\nTarefas locais pendentes · " + (a.work.getActiveCount()+a.work.getQueue().size());
        int epoch = a.version;
        IO.execute(() -> {
            String result = report(a.getApplicationContext(),snapshot);
            a.runOnUiThread(() -> {
                if (a.visible() && a.version == epoch) display(a,result);
            });
        });
    }

    private static void display(Main a, String text) {
        new AlertDialog.Builder(a).setTitle("Diagnóstico").setMessage(text)
            .setPositiveButton("Copiar", (d,i) -> {
                try {
                    a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(VERSION,text));
                    a.message("Diagnóstico copiado");
                } catch (RuntimeException e) { a.message("Não foi possível copiar"); }
            }).setNeutralButton("Exportar TXT", (d,i) -> {
                try {
                    a.exportText = text;
                    a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                        .putExtra(Intent.EXTRA_TITLE, "HY-Mini-2.8.txt"), EXPORT);
                } catch (RuntimeException e) { a.exportText=null; a.message("Sem seletor de arquivos. Use Copiar."); }
            }).setNegativeButton("Limpar histórico", (d,i) -> a.confirm("Apagar os registros locais e ocultar os anteriores do Android?", () -> {
                records.edit().clear().putLong("since",System.currentTimeMillis()).apply();
                AdbService.clearHistory();
                IO.execute(() -> {
                    File f = new File(a.getFilesDir(),FILE);
                    boolean ok = !f.exists() || f.delete();
                    a.runOnUiThread(() -> { if(a.visible()) a.message(ok?"Histórico limpo":"Erro ao apagar registro"); });
                });
            })).show();
    }

    static void save(Main a, android.net.Uri uri, String text) {
        if (uri == null || text == null) { a.message("Abra o diagnóstico novamente"); return; }
        IO.execute(() -> {
            String result = "Relatório exportado";
            try (OutputStream out = a.getContentResolver().openOutputStream(uri,"wt")) {
                if (out == null) throw new IOException();
                out.write(text.getBytes(StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) { result = "Falha ao exportar. Use Copiar."; }
            String message = result;
            a.runOnUiThread(() -> { if (!a.isDestroyed() && !a.isFinishing()) a.message(message); });
        });
    }
}
