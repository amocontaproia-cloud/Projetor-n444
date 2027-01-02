package dev.lusecurity.hymini;

import android.content.Context;
import java.io.*;
import java.util.concurrent.TimeUnit;

/** Read only the receiver's own ADB configuration when Android exposes it. */
final class ReceiverNetwork {
    static String report(Context context) {
        String port = property("service.adb.tcp.port");
        if (port.isEmpty()) port = property("persist.adb.tcp.port");
        return "HY23\n" + AdbRoute.port(port) + "\n" + Access.report(context);
    }

    private static String property(String name) {
        Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/getprop", name).start();
            if (!process.waitFor(350, TimeUnit.MILLISECONDS) || process.exitValue() != 0) return "";
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String value = in.readLine();
                return value == null ? "" : value.trim();
            }
        } catch (IOException | SecurityException ignored) {
            return "";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        } finally {
            if (process != null) process.destroy();
        }
    }
}
