package dev.lusecurity.hymini;

import android.app.Application;
import android.app.AlertDialog;
import android.content.*;
import android.os.Build;
import java.io.*;

/** A small, private last-crash record. It contains stack frames, never typed text or tokens. */
public final class CrashLog extends Application {
    private static final String FILE = "last-crash.txt";

    @Override public void onCreate() {
        super.onCreate();
        Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try (PrintWriter out = new PrintWriter(new FileWriter(new File(getFilesDir(), FILE)))) {
                out.println("HY Mini 2.7 · Android " + Build.VERSION.RELEASE + " · " + Build.MODEL);
                out.println(new java.util.Date());
                Throwable cause = error;
                for (int level = 0; cause != null && level < 4; level++, cause = cause.getCause()) {
                    out.println(cause.getClass().getName());
                    StackTraceElement[] trace = cause.getStackTrace();
                    for (int i = 0; i < Math.min(trace.length, 24); i++) out.println(trace[i]);
                }
            } catch (Throwable ignored) { }
            if (system != null) system.uncaughtException(thread, error);
            else android.os.Process.killProcess(android.os.Process.myPid());
        });
    }

    static void show(Main activity) {
        String report = "Nenhuma falha Java registrada nesta versão.";
        File log = new File(activity.getFilesDir(), FILE);
        if (log.exists()) {
            try (BufferedReader in = new BufferedReader(new FileReader(log))) {
                StringBuilder text = new StringBuilder();
                String line;
                while ((line = in.readLine()) != null && text.length() < 12000) text.append(line).append('\n');
                report = text.toString();
            } catch (IOException ignored) { }
        }
        final String result = report;
        new AlertDialog.Builder(activity).setTitle("Última falha").setMessage(result)
            .setPositiveButton("Copiar", (d,i) -> activity.getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("HY Mini", result)))
            .setNegativeButton("Fechar", null).show();
    }
}
