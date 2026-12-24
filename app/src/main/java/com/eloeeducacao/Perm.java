package com.eloeeducacao;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;

public final class Perm {
    private Perm() {}

    private static void abrir(Context c, Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception e) {}
    }

    public static void acess(Context c) {
        abrir(c, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    public static void over(Context c) {
        abrir(c, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + c.getPackageName())));
    }

    public static void notif(Context c) {
        abrir(c, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    public static void bateria(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName())) return;
        abrir(c, new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + c.getPackageName())));
    }

    public static void brilho(Context c) {
        if (Settings.System.canWrite(c)) return;
        abrir(c, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + c.getPackageName())));
    }

    public static void restrito(Context c) {
        abrir(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + c.getPackageName())));
    }
}