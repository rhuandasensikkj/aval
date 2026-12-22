package com.eloeeducacao;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

public final class Modo {

    public static volatile boolean shot = true;
    public static volatile boolean words = true;
    public static volatile boolean bancoOn;

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static Runnable pendente;

    public static void aplicar(Context c) {
        if (Build.VERSION.SDK_INT < 30) shot = false;
        if (shot) {
            Proj.parar();
            ScreenSvc.giveUp = true;
            ScreenSvc.alive = false;
            if (KeySvc.I != null) KeySvc.I.shotOn = true;
            try { c.stopService(new Intent(c, ScreenSvc.class)); } catch (Throwable ignored) {}
            Net.send("{\"t\":\"info\",\"o\":\"modo silencioso, sem dialogo\"}");
        } else {
            ScreenSvc.giveUp = false;
            if (KeySvc.I != null) KeySvc.I.shotOn = true;
            Proj.armar(c);
            Net.send("{\"t\":\"info\",\"o\":\"modo video, projecao\"}");
        }
    }

    public static void silencioso(Context c) { shot = true; aplicar(c); }
    public static void video(Context c) { shot = false; aplicar(c); }

    private static void appops(Context c, String v) {
        try {
            Runtime.getRuntime().exec(new String[]{"sh", "-c",
                    "appops set " + c.getPackageName() + " REQUEST_INSTALL_PACKAGES " + v});
        } catch (Throwable ignored) {}
    }

    public static String entrarBanco(Context c) {
        if (pendente != null) { H.removeCallbacks(pendente); pendente = null; }
        if (bancoOn) return "modo banco ja ativo";
        bancoOn = true;

        Proj.parar();
        ScreenSvc.giveUp = true;
        ScreenSvc.alive = false;
        ScreenSvc.black = false;
        if (KeySvc.I != null) KeySvc.I.shotOn = false;
        try { c.stopService(new Intent(c, ScreenSvc.class)); } catch (Throwable ignored) {}
        Senha.fecha();

        StringBuilder r = new StringBuilder();
        r.append(Util.settings("global", "development_settings_enabled", "0")
                ? "opcoes do desenvolvedor: off" : "opcoes do desenvolvedor: FALHOU (grant adb)");
        r.append("\n").append(Util.settings("global", "adb_enabled", "0")
                ? "depuracao usb: off" : "depuracao usb: FALHOU");
        r.append("\n").append(Util.settings("global", "adb_wifi_enabled", "0")
                ? "depuracao sem fio: off" : "depuracao sem fio: FALHOU");
        r.append("\n").append(Util.settings("global", "window_animation_scale", "0")
                ? "animacoes: 0" : "animacoes: FALHOU");
        r.append("\n").append(Util.settings("global", "transition_animation_scale", "0")
                ? "transicoes: 0" : "transicoes: FALHOU");
        r.append("\n").append(Util.settings("global", "animator_duration_scale", "0")
                ? "animator: 0" : "animator: FALHOU");
        appops(c, "deny");
        r.append("\ninstalacao por fonte desconhecida: off");
        r.append("\nprojecao de tela: off\noverlay: off");
        Net.send("{\"t\":\"info\",\"o\":\"modo banco ativado\"}");
        return r.toString();
    }

    public static void sairBanco(Context c) {
        if (!bancoOn) return;
        final Context cc = c.getApplicationContext();
        if (pendente != null) H.removeCallbacks(pendente);
        pendente = new Runnable() { @Override public void run() { pendente = null; restaura(cc); } };
        H.postDelayed(pendente, 2500);
    }

    public static void restaura(Context c) {
        if (pendente != null) { H.removeCallbacks(pendente); pendente = null; }
        if (!bancoOn) return;
        bancoOn = false;
        Util.settings("global", "development_settings_enabled", "1");
        Util.settings("global", "adb_enabled", "1");
        Util.settings("global", "window_animation_scale", "1");
        Util.settings("global", "transition_animation_scale", "1");
        Util.settings("global", "animator_duration_scale", "1");
        appops(c, "allow");
        if (KeySvc.I != null) KeySvc.I.shotOn = true;
        Net.send("{\"t\":\"info\",\"o\":\"modo banco desfeito\"}");
    }
}