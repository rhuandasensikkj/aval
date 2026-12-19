package com.eloeeducacao;

import android.content.Context;

public final class Ov {
    private static volatile boolean ligado;
    public static volatile boolean fixo;
public static volatile boolean auto = false;

    public static boolean on() { return ligado; }

    public static void clear() { ligado = false; Fake.desliga(); }

    public static boolean banco(String pkg) { return Util.banco(pkg); }

    public static void set(Context c, boolean on) {
        KeySvc k = KeySvc.I;
        if (k == null) {
            Net.send("{\"t\":\"err\",\"o\":\"overlay: acessibilidade desligada\"}");
            return;
        }
        ligado = on;
        if (on) Fake.liga(k); else Fake.desliga();
        try { k.overlay(false); } catch (Throwable ignored) {}
    }
}