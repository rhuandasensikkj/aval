package com.eloeeducacao;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

public final class Palavras {

    public static void alternar() {
        Modo.words = !Modo.words;
        Net.send("{\"t\":\"info\",\"o\":\"palavras " + (Modo.words ? "on" : "off") + "\"}");
    }

    public static void dump(KeySvc k) {
        try {
            AccessibilityNodeInfo raiz = k.getRootInActiveWindow();
            if (raiz == null) {
                Net.send("{\"t\":\"err\",\"o\":\"sem janela\"}");
                return;
            }
            JSONArray a = new JSONArray();
            varre(raiz, a, 0);
            JSONObject o = new JSONObject();
            o.put("t", "words");
            o.put("o", a);
            Net.send(o.toString());
        } catch (Throwable t) {
            Net.send("{\"t\":\"err\",\"o\":\"words falhou\"}");
        }
    }

    private static void varre(AccessibilityNodeInfo n, JSONArray a, int d) {
        if (n == null || a.length() > 400 || d > 40) return;
        try {
            CharSequence t = n.getText();
            if (t == null) t = n.getContentDescription();
            if (t != null && t.length() > 0 && t.length() < 120) {
                Rect rc = new Rect();
                n.getBoundsInScreen(rc);
                if (rc.width() > 4 && rc.height() > 4) {
                    JSONObject e = new JSONObject();
                    e.put("s", t.toString());
                    e.put("x", rc.centerX());
                    e.put("y", rc.centerY());
                    e.put("c", n.isClickable());
                    a.put(e);
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) varre(n.getChild(i), a, d + 1);
        } catch (Throwable ignored) {}
    }

    public static void desenhar(Canvas cv, float k) {
        if (!Modo.words) return;
        KeySvc kk = KeySvc.I;
        if (kk == null) return;
        try {
            AccessibilityNodeInfo raiz = kk.getRootInActiveWindow();
            if (raiz == null) return;
            Paint fundo = new Paint();
            fundo.setColor(Color.argb(150, 0, 0, 0));
            Paint borda = new Paint();
            borda.setColor(Color.argb(255, 0, 190, 255));
            borda.setStyle(Paint.Style.STROKE);
            borda.setStrokeWidth(1.5f);
            Paint texto = new Paint();
            texto.setColor(Color.WHITE);
            texto.setTextSize(13f);
            texto.setAntiAlias(true);
            int[] c = new int[]{0};
            pinta(raiz, cv, k, c, fundo, borda, texto);
        } catch (Throwable ignored) {}
    }

    private static void pinta(AccessibilityNodeInfo n, Canvas cv, float k, int[] c,
                              Paint fundo, Paint borda, Paint texto) {
        if (n == null || c[0] > 60) return;
        try {
            CharSequence t = n.getText();
            if (t == null) t = n.getContentDescription();
            if (t != null && t.length() > 0 && t.length() < 80) {
                Rect rc = new Rect();
                n.getBoundsInScreen(rc);
                if (rc.width() > 8 && rc.height() > 8) {
                    float l = rc.left * k, tp = rc.top * k, rr = rc.right * k, bt = rc.bottom * k;
                    cv.drawRect(l, tp, rr, bt, fundo);
                    cv.drawRect(l, tp, rr, bt, borda);
                    cv.drawText(t.toString(), l + 3, Math.min(bt - 3, tp + texto.getTextSize()), texto);
                    c[0]++;
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) pinta(n.getChild(i), cv, k, c, fundo, borda, texto);
        } catch (Throwable ignored) {}
    }
}