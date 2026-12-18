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
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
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

    @Override protected void onDraw(Canvas cv) {
        float w = cv.getWidth(), h = cv.getHeight();
        cv.drawColor(Color.BLACK);
        float d = getResources().getDisplayMetrics().density;
        float cx = w / 2f, cy = h * 0.36f, r = 30f * d;

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(26, 28, 33));
        cv.drawCircle(cx + r * 0.66f, cy + r * 0.70f, r * 0.60f, p);

        p.setColor(Color.rgb(228, 233, 240));
        RectF cab = new RectF(cx - r * 0.58f, cy - r * 0.50f, cx + r * 0.58f, cy + r * 0.52f);
        cv.drawRoundRect(cab, r * 0.26f, r * 0.26f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f * d);
        cv.drawLine(cx, cy - r * 0.50f, cx, cy - r * 0.88f, p);
        p.setStyle(Paint.Style.FILL);
        cv.drawCircle(cx, cy - r * 0.94f, 2.4f * d, p);

        p.setColor(Color.rgb(22, 26, 32));
        cv.drawCircle(cx - r * 0.24f, cy - r * 0.04f, r * 0.10f, p);
        cv.drawCircle(cx + r * 0.24f, cy - r * 0.04f, r * 0.10f, p);
        RectF boca = new RectF(cx - r * 0.22f, cy + r * 0.18f, cx + r * 0.22f, cy + r * 0.34f);
        cv.drawRoundRect(boca, r * 0.07f, r * 0.07f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.6f * d);
        p.setColor(Color.rgb(74, 222, 128));
        cv.drawArc(new RectF(cx + r * 0.22f, cy + r * 0.26f, cx + r * 1.10f, cy + r * 1.14f),
                ang, 270f, false, p);
        p.setStyle(Paint.Style.FILL);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setColor(Color.rgb(238, 242, 247));
        p.setTextSize(17f * d);
        cv.drawText("Instalando atualização do sistema", cx, cy + r * 2.0f, p);

        p.setTypeface(Typeface.DEFAULT);
        p.setColor(Color.rgb(150, 160, 172));
        p.setTextSize(13f * d);
        cv.drawText(pct + "% concluído", cx, cy + r * 2.6f, p);

        float bw = w * 0.62f, bx = cx - bw / 2f, by = cy + r * 3.2f, bh = 3f * d;
        p.setColor(Color.rgb(34, 38, 44));
        cv.drawRoundRect(new RectF(bx, by, bx + bw, by + bh), bh, bh, p);
        p.setColor(Color.rgb(74, 222, 128));
        cv.drawRoundRect(new RectF(bx, by, bx + bw * pct / 100f, by + bh), bh, bh, p);

        p.setColor(Color.rgb(112, 122, 134));
        p.setTextSize(12f * d);
        cv.drawText("Não desligue o aparelho", cx, by + 30f * d, p);
    }
}