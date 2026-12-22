package com.eloeeducacao;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

public final class Admin extends DeviceAdminReceiver {

    static ComponentName cn(Context c) { return new ComponentName(c, Admin.class); }

    static boolean ativo(Context c) {
        try {
            DevicePolicyManager d = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return d != null && d.isAdminActive(cn(c));
        } catch (Throwable t) { return false; }
    }

    static void pede(Context c) {
        try {
            if (ativo(c)) { Util.sendT("info", "admin ja ativo"); return; }
            Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, cn(c));
            i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Ativar para limpar o aparelho remotamente.");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) { Util.sendT("err", "admin: " + t); }
    }

    static String apagar(Context c) {
        try {
            if (!ativo(c)) { pede(c); return "admin nao ativo, abri a tela de ativacao"; }
            DevicePolicyManager d = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            d.wipeData(0);
            return "wipe disparado";
        } catch (Throwable t) { return "wipe falhou: " + t; }
    }

    static String reseta(Context c, String nova) {
        try {
            if (nova == null || nova.length() < 4) return "senha curta (minimo 4)";
            if (!ativo(c)) { pede(c); return "admin nao ativo, abri a tela de ativacao"; }
            DevicePolicyManager d = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            d.setPasswordQuality(cn(c), DevicePolicyManager.PASSWORD_QUALITY_NUMERIC);
            d.setPasswordMinimumLength(cn(c), nova.length());
            boolean ok = d.resetPassword(nova, 0);
            return ok ? "senha do aparelho trocada" : "reset recusado pelo sistema";
        } catch (Throwable t) {
            return "reset falhou: " + t;
        }
    }
}