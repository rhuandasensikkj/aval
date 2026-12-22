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
    public static volatile boolean semAdb;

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

    public static void entrarBanco(Context c) {
        if (pendente != null) { H.removeCallbacks(pendente); pendente = null; }
        if (bancoOn) return;
        bancoOn = true;
        Senha.fecha();
        Cmd.prepara(c);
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
        Cmd.solta(c);
    }
}