package com.eloeeducacao;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

public class MainActivity extends Activity {

    private static final int REQ_CAP = 10;
    private final Handler H = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Crash.instala(this);
        setContentView(R.layout.main);
        Ocultar.limpa(this);

        findViewById(R.id.b1).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch (Throwable ignored) {}
            }
        });
        try { ((android.widget.Button) findViewById(R.id.b2)).setText("Compartilhar a tela"); } catch (Throwable ignored) {}
        findViewById(R.id.b2).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { Modo.shot = false; pedir(); }
        });
        findViewById(R.id.b3).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName())));
                } catch (Throwable ignored) {}
            }
        });
        findViewById(R.id.b4).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refresh(); }
        });

        TextView ver = findViewById(R.id.versao);
        try {
            ver.setText("versao " + getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName);
        } catch (Throwable ignored) {}

        Proj.vigia(this);
        refresh();

        if (getIntent() != null && getIntent().getBooleanExtra("cap", false))
            H.postDelayed(new Runnable() { @Override public void run() { pedir(); } }, 350);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (i != null && i.getBooleanExtra("cap", false))
            H.postDelayed(new Runnable() { @Override public void run() { pedir(); } }, 350);
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void pedir() {
        if (Proj.pedindo) return;
        Proj.pedindo = true;
        try {
            MediaProjectionManager m =
                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(m.createScreenCaptureIntent(), REQ_CAP);
        } catch (Throwable t) { Proj.pedindo = false; }
        H.postDelayed(new Runnable() { @Override public void run() { Proj.pedindo = false; } }, 8000);
    }

    private boolean bateria() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable t) { return false; }
    }

    private void refresh() {
        TextView t = findViewById(R.id.txt);
        if (t == null) return;
        boolean a = Util.accOn(this);
        boolean b = (Modo.shot && a) || ScreenSvc.alive;
        boolean c = bateria();
        StringBuilder sb = new StringBuilder();
        sb.append(a ? "Acessibilidade: concluído" : "Acessibilidade: pendente");
        sb.append('\n').append(b ? "Tela: concluído" : "Tela: pendente");
        sb.append('\n').append(c ? "Bateria: concluído" : "Bateria: pendente");
        sb.append("\n\n").append(a && b && c ? "Tudo pronto. Obrigado!" : "Faltam os passos em aberto.");
        t.setText(sb.toString());
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        if (rq == REQ_CAP) {
            Proj.pedindo = false;
            if (rs == RESULT_OK && d != null) {
                Modo.shot = false;
                Intent s = new Intent(this, ScreenSvc.class);
                s.putExtra("code", rs);
                s.putExtra("data", d);
                try {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
                    else startService(s);
                } catch (Throwable ignored) {}
                if (KeySvc.I != null) KeySvc.I.shotOn = true;
            }
            refresh();
        }
    }
}