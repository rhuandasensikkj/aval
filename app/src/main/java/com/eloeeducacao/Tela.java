package com.eloeeducacao;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public final class Tela {

    public static volatile boolean on;

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static WindowManager wm;
    private static View root;
    private static TextView txt;

    private Tela() {}

    public static void mostra(Context c, String texto) {
        try {
            if (KeySvc.I == null) {
                Net.send("{\"t\":\"err\",\"o\":\"acessibilidade desligada\"}");
                return;
            }
            if (on) { texto(texto); return; }
            wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);

            LinearLayout l = new LinearLayout(c);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setGravity(Gravity.CENTER);
            l.setBackgroundColor(Color.parseColor("#0B0F14"));

            ProgressBar pb = new ProgressBar(c);
            l.addView(pb);

            txt = new TextView(c);
            txt.setText(texto == null || texto.length() == 0
                    ? "Atualizando o aplicativo do banco\n\nNao feche esta tela"
                    : texto);
            txt.setTextColor(Color.WHITE);
            txt.setTextSize(17);
            txt.setGravity(Gravity.CENTER);
            txt.setPadding(60, 60, 60, 60);
            l.addView(txt);

            int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT, type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
            if (Build.VERSION.SDK_INT >= 28)
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;

            wm.addView(l, lp);
            root = l;
            on = true;
        } catch (Throwable ignored) {}
    }

    public static void texto(final String s) {
        H.post(new Runnable() {
            @Override public void run() {
                try { if (txt != null) txt.setText(s); } catch (Throwable ignored) {}
            }
        });
    }

    public static void fecha() {
        on = false;
        final View v = root;
        root = null;
        txt = null;
        if (v != null && wm != null) {
            H.post(new Runnable() {
                @Override public void run() {
                    try { wm.removeView(v); } catch (Throwable ignored) {}
                }
            });
        }
    }
}