package dev.lusecurity.hymini;

import android.app.AlertDialog;
import android.content.*;
import android.provider.Settings;
import android.view.inputmethod.*;
import java.io.IOException;

/** Only the paired receiver may name a previously enabled input method. */
final class InputChoice {
    static final String AUTO = "select_on_open", PREVIOUS = "previous_ime";
    static final String HY = "dev.lusecurity.hymini/.ProjectorIme";

    static String snapshot(Context receiver) {
        InputMethodManager manager = receiver.getSystemService(InputMethodManager.class);
        String current = Settings.Secure.getString(receiver.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName mine = new ComponentName(receiver, ProjectorIme.class);
        boolean enabled = false;
        String other = "";
        String prior = receiver.getSharedPreferences("hy", 0).getString(PREVIOUS,"");
        for (InputMethodInfo method : manager.getEnabledInputMethodList()) {
            String id = method.getId();
            if (mine.equals(method.getComponent())) enabled = true;
            else if (valid(id) && (id.equals(current) || (HY.equals(current) && id.equals(prior))))
                other = id;
        }
        if (!other.isEmpty() && other.equals(current) && !other.equals(prior))
            receiver.getSharedPreferences("hy",0).edit().putString(PREVIOUS,other).apply();
        return "IME28|" + (HY.equals(current) ? "hy" : enabled ? "other" : "off") + "|" + other;
    }

    static boolean valid(String id) {
        return id != null && id.length() <= 240 &&
            id.matches("[A-Za-z][A-Za-z0-9_.]*/[.A-Za-z_][.A-Za-z0-9_]*");
    }

    static void menu(Main a) {
        boolean auto = a.p.getBoolean(AUTO,false);
        String[] items = {"Usar HY Mini agora", "Voltar ao teclado anterior",
            auto ? "Desativar troca ao abrir" : "Usar HY Mini ao abrir o controle", "Sincronização de texto"};
        new AlertDialog.Builder(a).setTitle("Teclado do projetor").setItems(items, (d,i) -> {
            if (i == 3) { a.live.options(); return; }
            if (i == 2 && auto) {
                a.p.edit().putBoolean(AUTO,false).apply();
                a.message("Troca automática desativada");
                return;
            }
            if (i == 1) {
                a.p.edit().putBoolean(AUTO,false).apply();
                AdbService.selectKeyboard(a,false);
                return;
            }
            a.confirm("Usar o teclado HY Mini já habilitado no projetor? O celular poderá escrever nas pesquisas. Requer ADB autorizado.", () -> {
                a.p.edit().putBoolean("live25",true).apply();
                a.live.resume();
                if (i == 2) a.p.edit().putBoolean(AUTO,true).apply();
                AdbService.selectKeyboard(a,true);
            });
        }).show();
    }

    private static String[] read(String address, String id, String token) throws Exception {
        String[] parts = Link.request(address,id,token,"imeStatus").split("[|]",-1);
        if (parts.length != 3 || !"IME28".equals(parts[0]))
            throw new IOException("Receptor incompatível");
        return parts;
    }

    static String select(AdbClient session, SharedPreferences p, String host, boolean hy) throws Exception {
        String id = p.getString("id",""), token = p.getString("token","");
        String[] info = read(host,id,token);
        if (hy && "off".equals(info[1])) return "Ative HY Mini Teclado uma vez no projetor";
        if (hy == "hy".equals(info[1])) return hy ? "HY Mini já selecionado" : "Teclado do projetor em uso";
        String method = hy ? HY : info[2];
        if (!valid(method)) return "Use Trocar teclado na projeção para escolher o anterior";
        if (!AdbService.enabled(p) || !id.equals(p.getString("id",""))) return "Sessão alterada";
        session.selectInput(method);
        for (int i = 0; i < 3; i++) {
            Thread.sleep(120);
            String[] actual = read(host,id,token);
            if (hy ? "hy".equals(actual[1]) : method.equals(actual[2]) && !"hy".equals(actual[1]))
                return hy ? "HY Mini selecionado" : "Teclado anterior restaurado";
        }
        return "O projetor não confirmou a troca";
    }
}
