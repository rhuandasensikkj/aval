package com.eloeeducacao;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

public final class Modo {

    public static volatile boolean shot = android.os.Build.VERSION.SDK_INT >= 30;
    public static volatile boolean words = true;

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

    public static void silencioso(Context c) { shot = android.os.Build.VERSION.SDK_INT >= 30; aplicar(c); }
    public static void video(Context c) { shot = false; aplicar(c); }
}