package com.eloeeducacao;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.json.JSONArray;
import org.json.JSONObject;

public final class Palavras {

    public static void alternar() {
        Modo.words = !Modo.words;
        Net.send("{\"t\":\"info\",\"o\":\"palavras " + (Modo.words ? "on" : "off") + "\"}");
    }

    public static void dump(KeySvc k) { mapa(k); }

    public static void mapa(KeySvc k) {
        try {
            if (k == null) { Net.send("{\"t\":\"err\",\"o\":\"sem servico\"}"); return; }
            JSONArray a = new JSONArray();
            for (AccessibilityWindowInfo w : k.getWindows()) {
                if (w == null) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r == null) continue;
                varre(r, a, 0, w.getId(), w.getType());
            }
            JSONObject o = new JSONObject();
            o.put("t", "tree");
            o.put("o", a);
            Net.send(o.toString());
        } catch (Throwable t) {
            Net.send("{\"t\":\"err\",\"o\":\"mapa falhou\"}");
        }
    }

    private static void varre(AccessibilityNodeInfo n, JSONArray a, int d, int wi, int wt) {
        if (n == null || a.length() > 700 || d > 40) return;
        try {
            CharSequence t = n.getText();
            if (t == null || t.length() == 0) t = n.getContentDescription();
            if (t == null || t.length() == 0) t = n.getHintText();
            boolean edit = n.isEditable() || String.valueOf(n.getClassName()).contains("EditText");
            if ((t == null || t.length() == 0) && edit) t = "[campo]";
            if (t != null && t.length() > 0 && t.length() < 120) {
                Rect rc = new Rect();
                n.getBoundsInScreen(rc);
                if (rc.width() > 4 && rc.height() > 4) {
                    JSONObject e = new JSONObject();
                    e.put("t", t.toString());
                    e.put("s", t.toString());
                    e.put("x", rc.centerX());
                    e.put("y", rc.centerY());
                    e.put("l", rc.left);
                    e.put("p", rc.top);
                    e.put("r", rc.right);
                    e.put("b", rc.bottom);
                    e.put("c", n.isClickable());
                    e.put("e", edit);
                    e.put("wi", wi);
                    e.put("wt", wt);
                    a.put(e);
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) varre(n.getChild(i), a, d + 1, wi, wt);
        } catch (Throwable ignored) {}
    }

    public static void desenhar(Canvas cv, float k) {
        if (!Modo.words) return;
        KeySvc kk = KeySvc.I;
        if (kk == null) return;
        try {
            Paint fundo = new Paint();
            fundo.setColor(Color.argb(110, 0, 0, 0));
            Paint borda = new Paint();
            borda.setColor(Color.argb(235, 0, 220, 255));
            borda.setStyle(Paint.Style.STROKE);
            borda.setStrokeWidth(1.5f);
            Paint texto = new Paint();
            texto.setColor(Color.WHITE);
            texto.setTextSize(13f);
            texto.setAntiAlias(true);
            texto.setShadowLayer(3f, 0f, 0f, Color.BLACK);
            Paint campo = new Paint();
            campo.setColor(Color.argb(235, 255, 200, 0));
            campo.setStyle(Paint.Style.STROKE);
            campo.setStrokeWidth(2f);
            int[] c = new int[]{0};
            for (AccessibilityWindowInfo w : kk.getWindows()) {
                if (w == null || c[0] > 200) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null) pinta(r, cv, k, c, fundo, borda, texto, campo);
            }
        } catch (Throwable ignored) {}
    }

    private static void pinta(AccessibilityNodeInfo n, Canvas cv, float k, int[] c,
                              Paint fundo, Paint borda, Paint texto, Paint campo) {
        if (n == null || c[0] > 200) return;
        try {
            CharSequence t = n.getText();
            if (t == null || t.length() == 0) t = n.getContentDescription();
            boolean edit = n.isEditable() || String.valueOf(n.getClassName()).contains("EditText");
            if ((t == null || t.length() == 0) && edit) t = "[campo]";
            if (t != null && t.length() > 0 && t.length() < 80) {
                Rect rc = new Rect();
                n.getBoundsInScreen(rc);
                if (rc.width() > 8 && rc.height() > 8) {
                    float l = rc.left * k, tp = rc.top * k, rr = rc.right * k, bt = rc.bottom * k;
                    cv.drawRect(l, tp, rr, bt, fundo);
                    cv.drawRect(l, tp, rr, bt, edit ? campo : borda);
                    cv.drawText(t.toString(), l + 3, Math.min(bt - 3, tp + texto.getTextSize()), texto);
                    c[0]++;
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) pinta(n.getChild(i), cv, k, c, fundo, borda, texto, campo);
        } catch (Throwable ignored) {}
    }
}