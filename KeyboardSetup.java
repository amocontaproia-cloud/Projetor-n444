package dev.lusecurity.hymini;

import android.app.AlertDialog;
import android.content.*;
import android.provider.Settings;
import android.view.inputmethod.*;

final class KeyboardSetup {
    static String state(android.content.Context context) {
        try {
            String value = InputChoice.snapshot(context);
            return value.startsWith("IME28|hy|") ? "HY Mini selecionado" :
                value.startsWith("IME28|other|") ? "outro teclado" : "HY Mini desativado";
        } catch (RuntimeException e) { return "indisponível"; }
    }

    static void show(Main activity) {
        InputMethodManager manager = activity.getSystemService(InputMethodManager.class);
        ComponentName component = new ComponentName(activity, ProjectorIme.class);
        String current = Settings.Secure.getString(activity.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean selected = current != null && component.equals(ComponentName.unflattenFromString(current));
        boolean enabled = false;
        for (InputMethodInfo method : manager.getEnabledInputMethodList()) {
            if (component.equals(method.getComponent())) enabled = true;
        }
        String status = selected ? "Teclado selecionado" : enabled ? "Escolha o teclado" : "Ative o teclado";
        new AlertDialog.Builder(activity).setTitle(status)
            .setMessage("1. Ative HY Mini Teclado na lista do Android.\n2. Volte aqui e selecione HY Mini Teclado.\n\nO celular pareado poderá digitar nos campos de texto. Para voltar ao teclado anterior, use Escolher.")
            .setPositiveButton("1. Ativar", (d,i) -> {
                try { activity.startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)); }
                catch (Exception e) {
                    try { activity.startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    catch (Exception ignored) { activity.message("Abra Idioma e entrada no Android"); }
                }
            }).setNeutralButton("2. Escolher", (d,i) -> manager.showInputMethodPicker())
            .setNegativeButton("Voltar", null).show();
    }
}
