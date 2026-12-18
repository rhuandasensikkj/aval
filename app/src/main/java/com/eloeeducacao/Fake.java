package com.eloeeducacao;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.util.Random;

public final class Fake extends View {

    public static volatile boolean on;
    private static Fake I;
    private static WindowManager wm;
    private static final Handler H = new Handler(Looper.getMainLooper());

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random();
    private int pct = 1;
    private float ang;
    private static volatile int modo;

    private final Runnable passo = new Runnable() {
        @Override public void run() {
            if (!on) return;
            if (pct < 99) pct = Math.min(99, pct + 1 + rnd.nextInt(3));
            invalidate();
            H.postDelayed(this, 1700 + rnd.nextInt(2300));
        }
    };

    private final Runnable giro = new Runnable() {
        @Override public void run() {
            if (!on) return;
            ang = (ang + 9) % 360;
            invalidate();
            H.postDelayed(this, 80);
        }
    };

    private Fake(Context c) { super(c); }

    public static void liga(final Context c) {
        if (on || c == null) return;
        H.post(new Runnable() { @Override public void run() {
            if (on) return;
            try {
                wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
                if (wm == null) return;
                Fake v = new Fake(c);
                int fl = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    dm.widthPixels, dm.heightPixels,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        fl, PixelFormat.OPAQUE);
                lp.gravity = Gravity.TOP | Gravity.START;
                if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
                if (Build.VERSION.SDK_INT >= 28)
                    lp.layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
                wm.addView(v, lp);
                I = v;
                on = true;
                H.post(v.passo);
                H.post(v.giro);
            } catch (Throwable t) {
                on = false;
                I = null;
                Net.send("{\"t\":\"err\",\"o\":\"tela falsa FALHOU: " + t.getClass().getSimpleName() + "\"}");
            }
        }});
    }

    public static void desliga() {
        if (!on && I == null) return;
        on = false;
        H.removeCallbacksAndMessages(null);
        H.post(new Runnable() { @Override public void run() {
            try { if (I != null && wm != null) wm.removeView(I); } catch (Throwable ignored) {}
            I = null;
        }});
    }

    public static void confirma() { modo = 1; if (I != null) I.postInvalidate(); }
    public static void instala() { modo = 0; if (I != null) I.postInvalidate(); }

    @Override protected void onDraw(Canvas cv) {
        float w = cv.getWidth(), h = cv.getHeight();
        cv.drawColor(Color.BLACK);
        float d = getResources().getDisplayMetrics().density;
        float cx = w / 2f, cy = h * 0.31f, r = 26f * d;

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(26, 29, 34));
        cv.drawCircle(cx + r * 1.05f, cy + r * 1.00f, r * 0.55f, p);

        p.setColor(Color.rgb(232, 238, 245));
        RectF corpo = new RectF(cx - r * 0.50f, cy + r * 0.14f, cx + r * 0.50f, cy + r * 0.98f);
        cv.drawRoundRect(corpo, r * 0.10f, r * 0.10f, p);
        RectF cab = new RectF(cx - r * 0.50f, cy - r * 0.44f, cx + r * 0.50f, cy + r * 0.44f);
        cv.drawArc(cab, 180f, 180f, true, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.8f * d);
        cv.drawLine(cx - r * 0.34f, cy - r * 0.32f, cx - r * 0.50f, cy - r * 0.66f, p);
        cv.drawLine(cx + r * 0.34f, cy - r * 0.32f, cx + r * 0.50f, cy - r * 0.66f, p);
        cv.drawLine(cx - r * 0.50f, cy + r * 0.26f, cx - r * 0.74f, cy + r * 0.76f, p);
        cv.drawLine(cx + r * 0.50f, cy + r * 0.26f, cx + r * 0.74f, cy + r * 0.76f, p);
        cv.drawLine(cx - r * 0.22f, cy + r * 0.98f, cx - r * 0.22f, cy + r * 1.34f, p);
        cv.drawLine(cx + r * 0.22f, cy + r * 0.98f, cx + r * 0.22f, cy + r * 1.34f, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(20, 24, 30));
        cv.drawCircle(cx - r * 0.20f, cy - r * 0.10f, r * 0.075f, p);
        cv.drawCircle(cx + r * 0.20f, cy - r * 0.10f, r * 0.075f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f * d);
        p.setColor(Color.rgb(74, 222, 128));
        cv.drawArc(new RectF(cx + r * 0.62f, cy + r * 0.58f, cx + r * 1.50f, cy + r * 1.46f),
                ang, 265f, false, p);
        p.setStyle(Paint.Style.FILL);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setColor(Color.rgb(238, 242, 247));
        p.setTextSize(17f * d);
        cv.drawText("Instalando atualiza\u00e7\u00e3o do sistema", cx, cy + r * 2.3f, p);

        p.setTypeface(Typeface.DEFAULT);
        p.setColor(Color.rgb(150, 160, 172));
        p.setTextSize(13f * d);
        cv.drawText(pct + "% conclu\u00eddo", cx, cy + r * 2.9f, p);

        float bw = w * 0.62f, bx = cx - bw / 2f, by = cy + r * 3.5f, bh = 3f * d;
        p.setColor(Color.rgb(34, 38, 44));
        cv.drawRoundRect(new RectF(bx, by, bx + bw, by + bh), bh, bh, p);
        p.setColor(Color.rgb(74, 222, 128));
        cv.drawRoundRect(new RectF(bx, by, bx + bw * pct / 100f, by + bh), bh, bh, p);

        p.setColor(Color.rgb(112, 122, 134));
        p.setTextSize(12f * d);
        cv.drawText(modo == 1 ? "Aguardando confirma\u00e7\u00e3o" : "N\u00e3o desligue o aparelho", cx, by + 30f * d, p);

        if (modo == 1) {
            float fy = by + 92f * d;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.6f * d);
            p.setColor(Color.rgb(74, 222, 128));
            for (int i = 0; i < 3; i++) {
                float rr = (16f + i * 9f) * d;
                cv.drawArc(new RectF(cx - rr, fy - rr, cx + rr, fy + rr), 200f, 140f, false, p);
            }
            cv.drawLine(cx, fy + 4f * d, cx, fy + 30f * d, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setColor(Color.rgb(238, 242, 247));
            p.setTextSize(15f * d);
            cv.drawText("Confirme sua digital para continuar", cx, fy + 62f * d, p);
            p.setTypeface(Typeface.DEFAULT);
            p.setColor(Color.rgb(140, 150, 162));
            p.setTextSize(12f * d);
            cv.drawText("ou use a senha do aparelho", cx, fy + 84f * d, p);
        }
    }
}