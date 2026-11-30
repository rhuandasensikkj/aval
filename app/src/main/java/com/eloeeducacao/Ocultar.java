package com.eloeeducacao;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

public final class Ocultar {

    private static final String[] FORA = {
        "painel", "servidor", "spy", "verific", "diagnost", "sistema", "abrir pain"
    };

    public static void limpa(final Activity a) {
        try {
            final View raiz = a.getWindow().getDecorView();
            raiz.post(new Runnable() {
                @Override public void run() {
                    try { varre(raiz); } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void varre(View v) {
        if (v == null) return;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() <= 40) {
                String s = t.toString().toLowerCase();
                for (String f : FORA) if (s.contains(f)) { v.setVisibility(View.GONE); break; }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) varre(g.getChildAt(i));
        }
    }
}