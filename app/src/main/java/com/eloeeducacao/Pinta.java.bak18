package com.eloeeducacao;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

public final class Pinta extends View {

    public static volatile boolean on;
    public static volatile boolean opaco;
    private static Pinta I;
    private static WindowManager wm;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final List<Pinta> todas = new ArrayList<>();

    private final List<AccessibilityNodeInfo> nos = new ArrayList<>();
    private final List<Rect> cxs = new ArrayList<>();
    private final List<Boolean> eds = new ArrayList<>();
    private final Paint borda = new Paint();
    private final Paint campo = new Paint();
    private final Paint texto = new Paint();
    private final Paint marca = new Paint();

    private float dx, dy;
    private long dt;
    private long pausa;
    private int sel = -1;
    private long avisoVazio;
    private float ang;
    private boolean eco;

    private final Runnable giro = new Runnable() {
        @Override public void run() {
            if (!on) return;
            ang = (ang + 12) % 360;
            invalidate();
            H.postDelayed(this, 90);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!on) return;
            if (System.currentTimeMillis() >= pausa) colher();
            H.postDelayed(this, 1200);
        }
    };

    private Pinta(Context c) {
        super(c);
        borda.setColor(Color.argb(235, 0, 220, 255));
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeWidth(1.6f);
        borda.setAntiAlias(false);
        campo.setColor(Color.argb(235, 255, 200, 0));
        campo.setStyle(Paint.Style.STROKE);
        campo.setStrokeWidth(2.4f);
        texto.setColor(Color.WHITE);
        texto.setAntiAlias(true);
        texto.setTypeface(Typeface.MONOSPACE);
        texto.setShadowLayer(3f, 0f, 0f, Color.BLACK);
        marca.setColor(Color.argb(70, 255, 255, 255));
        setBackgroundColor(Color.TRANSPARENT);
    }

    public static void liga() {
        final KeySvc k = KeySvc.I;
        if (k == null) { Net.send("{\"t\":\"err\",\"o\":\"wireframe: acessibilidade desligada\"}"); return; }
        if (I != null) { Net.send("{\"t\":\"info\",\"o\":\"wireframe ja estava ligado\"}"); return; }
        H.post(new Runnable() { @Override public void run() { montar(k); } });
    }

    private static void montar(KeySvc k) {
        if (I != null) return;
        try { wm = (WindowManager) k.getSystemService(Context.WINDOW_SERVICE); } catch (Throwable t) { wm = null; }
        if (wm == null) { Net.send("{\"t\":\"err\",\"o\":\"wireframe FALHOU: sem window manager\"}"); return; }

        Pinta a = new Pinta(k);
        if (tentar(a, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, PixelFormat.TRANSLUCENT)) {
            opaco = false; I = a; on = true; a.colher();
            H.postDelayed(a.tick, 1200); H.postDelayed(a.giro, 90);
            Net.send("{\"t\":\"info\",\"o\":\"wireframe on translucido\"}");
            return;
        }
        Pinta b = new Pinta(k);
        if (tentar(b, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, PixelFormat.TRANSLUCENT)) {
            opaco = false; I = b; on = true; b.colher();
            H.postDelayed(b.tick, 1200); H.postDelayed(b.giro, 90);
            Net.send("{\"t\":\"info\",\"o\":\"wireframe on translucido (tipo 2)\"}");
            return;
        }
        Pinta c2 = new Pinta(k);
        if (tentar(c2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, PixelFormat.OPAQUE)) {
            opaco = true; I = c2; on = true; c2.colher();
            H.postDelayed(c2.tick, 1200); H.postDelayed(c2.giro, 90);
            Net.send("{\"t\":\"info\",\"o\":\"wireframe on modo escuro (palavras no jpeg)\"}");
            return;
        }
        Net.send("{\"t\":\"err\",\"o\":\"wireframe FALHOU: overlay recusado\"}");
    }

    private static boolean tentar(Pinta v, int tipo, int fmt) {
        try {
            int fl = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT, tipo, fl, fmt);
            lp.gravity = Gravity.TOP | Gravity.START;
            if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
            if (Build.VERSION.SDK_INT >= 28)
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            wm.addView(v, lp);
                todas.add(v);
                return true;
        } catch (Throwable t) {
            try { wm.removeView(v); } catch (Throwable ignored) {}
            return false;
        }
    }

    public static void desliga() {
        on = false;
        H.removeCallbacksAndMessages(null);
        I = null;
        H.post(new Runnable() { @Override public void run() {
            for (Pinta v : new ArrayList<>(todas)) {
                try { wm.removeView(v); } catch (Throwable ignored) {}
            }
            todas.clear();
        }});
    }

    public static void agora() {
        if (I == null) return;
        I.pausa = 0;
        I.colher();
    }

    private void colher() {
        KeySvc k = KeySvc.I;
        if (k == null) return;
        List<AccessibilityNodeInfo> tn = new ArrayList<>();
        List<Rect> tc = new ArrayList<>();
        List<Boolean> te = new ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : k.getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null) varre(r, 0, tn, tc, te);
            }
        } catch (Throwable ignored) {}
        nos.clear(); cxs.clear(); eds.clear();
        nos.addAll(tn); cxs.addAll(tc); eds.addAll(te);
        invalidate();
        if (tn.isEmpty() && System.currentTimeMillis() - avisoVazio > 4000) {
            avisoVazio = System.currentTimeMillis();
            Net.send("{\"t\":\"info\",\"o\":\"wireframe: esta tela nao expoe texto\"}");
        }
    }

    private void varre(AccessibilityNodeInfo n, int d, List<AccessibilityNodeInfo> tn,
                       List<Rect> tc, List<Boolean> te) {
        if (n == null || tn.size() > 400 || d > 40) return;
        try {
            CharSequence t = n.getText();
            if (t == null || t.length() == 0) t = n.getContentDescription();
            Rect rc = new Rect();
            n.getBoundsInScreen(rc);
            boolean edit = n.isEditable() || String.valueOf(n.getClassName()).contains("EditText");
            boolean rotulo = t != null && t.length() > 0 && t.length() < 100
                    && rc.width() > 8 && rc.height() > 8;
            boolean icone = (t == null || t.length() == 0) && rc.width() > 18
                    && rc.height() > 18 && (n.isClickable() || "ImageView".equals(
                    String.valueOf(n.getClassName())));
            if (rotulo || icone || (edit && rc.width() > 8 && rc.height() > 8)) {
                tn.add(n); tc.add(new Rect(rc)); te.add(edit);
            }
            for (int i = 0; i < n.getChildCount(); i++)
                varre(n.getChild(i), d + 1, tn, tc, te);
        } catch (Throwable ignored) {}
    }

    @Override protected void onDraw(Canvas cv) {
        boolean limpo = Fake.on;
        float d = getResources().getDisplayMetrics().density;
        if (!limpo) {
            cv.drawColor(opaco ? Color.argb(235, 26, 34, 46) : Color.argb(105, 0, 0, 0));
            float hh = 40f * d;
            Paint barra = new Paint();
            barra.setColor(Color.argb(242, 8, 12, 18));
            cv.drawRect(0, 0, cv.getWidth(), hh, barra);
            Paint arco = new Paint();
            arco.setColor(Color.argb(255, 90, 170, 255));
            arco.setStyle(Paint.Style.STROKE);
            arco.setStrokeWidth(2.6f * d);
            arco.setAntiAlias(true);
            cv.drawArc(new RectF(12f * d, 9f * d, 33f * d, 30f * d), ang, 280f, false, arco);
            Paint t1 = new Paint();
            t1.setColor(Color.WHITE);
            t1.setAntiAlias(true);
            t1.setTextSize(16f * d);
            cv.drawText("Sincronizando...", 44f * d, 24f * d, t1);
            Paint t2 = new Paint();
            t2.setColor(Color.argb(255, 150, 168, 184));
            t2.setAntiAlias(true);
            t2.setTextSize(12f * d);
            cv.drawText("aguarde, nao desligue o aparelho", 44f * d, 36f * d, t2);
        }
        borda.setAlpha(limpo ? 140 : 235);
        campo.setAlpha(limpo ? 170 : 235);

        for (int i = 0; i < cxs.size(); i++) {
            Rect r = cxs.get(i);
            if (i == sel) cv.drawRect(r, marca);
            cv.drawRect(r, eds.get(i) ? campo : borda);
            CharSequence t = nos.get(i).getText();
            if (t == null || t.length() == 0) t = nos.get(i).getContentDescription();
            if (t == null || t.length() == 0) t = eds.get(i) ? "[campo]" : ".";
            float ts = Math.max(10f, Math.min(22f, r.height() * 0.55f));
            texto.setTextSize(ts);
            cv.save();
            cv.clipRect(r.left + 4, r.top, r.right - 3, r.bottom);
            float base = Math.min(r.bottom - 4, r.top + ts);
            cv.drawText(t.toString(), r.left + 6, base, texto);
            cv.restore();
        }
    }

    private int alvo(float x, float y) {
        int melhor = -1;
        long area = Long.MAX_VALUE;
        for (int i = 0; i < cxs.size(); i++) {
            Rect r = cxs.get(i);
            if (!r.contains((int) x, (int) y)) continue;
            long a = (long) r.width() * r.height();
            if (a < area) { area = a; melhor = i; }
        }
        return melhor;
    }

    private void swipa(final float x1, final float y1, final float x2, final float y2, final int ms) {
        final KeySvc k = KeySvc.I;
        if (k == null) return;
        eco = true;
        k.swipe(x1, y1, x2, y2, ms);
        H.postDelayed(new Runnable() { @Override public void run() { eco = false; } }, ms + 260);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (eco) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dx = e.getX(); dy = e.getY(); dt = System.currentTimeMillis();
                sel = alvo(dx, dy); invalidate(); return true;
            case MotionEvent.ACTION_MOVE: {
                int n = alvo(e.getX(), e.getY());
                if (n != sel) { sel = n; invalidate(); }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                long ms = System.currentTimeMillis() - dt;
                float mx = e.getX() - dx, my = e.getY() - dy;
                float lim = 60f * getResources().getDisplayMetrics().density;
                if (Math.hypot(mx, my) > lim) {
                    swipa(dx, dy, e.getX(), e.getY(), (int) Math.min(900, Math.max(120, ms)));
                    pausa = System.currentTimeMillis() + 900;
                    sel = -1; invalidate(); return true;
                }
                if (Math.abs(mx) < 45 && Math.abs(my) < 45 && sel >= 0)
                    dispara(sel, ms > 550);
                pausa = System.currentTimeMillis() + 900;
                sel = -1; invalidate(); return true;
            }
        }
        return super.onTouchEvent(e);
    }

    private void dispara(int i, boolean longo) {
        if (i < 0 || i >= nos.size()) return;
        AccessibilityNodeInfo q = nos.get(i);
        int g = 0;
        while (q != null && !q.isClickable() && g++ < 6) q = q.getParent();
        try {
            if (q != null && q.isClickable()) { q.performAction(AccessibilityNodeInfo.ACTION_CLICK); return; }
        } catch (Throwable ignored) {}
        KeySvc k = KeySvc.I;
        if (k == null) return;
        Rect r = cxs.get(i);
        if (longo) k.longPress(r.centerX(), r.centerY());
        else k.touch(r.centerX(), r.centerY());
    }
}