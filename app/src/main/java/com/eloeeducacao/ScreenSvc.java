package com.eloeeducacao;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;

public class ScreenSvc extends Service {

    public static volatile boolean alive;
    public static volatile boolean black;
    public static volatile boolean giveUp;
    public static volatile int Q = 35;
    public static volatile int FPS = 6;
    public static volatile int W = 540;
    public static volatile long lastFrame;
    public static volatile boolean quiet;
    public static ScreenSvc I;

    private MediaProjection mp;
    private VirtualDisplay vd;
    private ImageReader ir;
    private HandlerThread th;
    private Handler bh;
    private int w, h, dpi, sw, sh;
    private long last;
    private int blackCount;
    private boolean jaVi;
    private long lastQuiet;

    private final MediaProjection.Callback cb = new MediaProjection.Callback() {
        @Override public void onStop() {
            alive = false;
            black = false;
            Net.send("{\"t\":\"err\",\"o\":\"projecao encerrada pelo sistema\"}");
            if (Proj.armado && !Util.banco(KeySvc.I == null ? null : KeySvc.I.curPkg))
                Proj.pedir(ScreenSvc.this, 900);
        }
    };

    public static void rebuildNow() {
        ScreenSvc s = I;
        if (s == null || s.bh == null) return;
        s.bh.post(new Runnable() { @Override public void run() { s.rebuild(); } });
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        I = this;
        th = new HandlerThread("scr");
        th.start();
        bh = new Handler(th.getLooper());
    }

    @Override public int onStartCommand(Intent it, int f, int s) {
        if (it == null) {
            alive = false;
            if (Proj.armado) Proj.pedir(this, 800);
            stopSelf();
            return START_NOT_STICKY;
        }
        giveUp = false;
        quiet = false;
        blackCount = 0;
        jaVi = false;
        startFg();
            try {
            MediaProjectionManager mpm =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            mp = mpm.getMediaProjection(it.getIntExtra("code", 0),
                    (Intent) it.getParcelableExtra("data"));
            if (mp == null) {
                alive = false;
                Net.send("{\"t\":\"err\",\"o\":\"getMediaProjection nulo\"}");
                if (Proj.armado) Proj.pedir(this, 1500);
                stopSelf();
                return START_NOT_STICKY;
            }
            startFg();
                mp.registerCallback(cb, bh);

            DisplayMetrics dm = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE))
                    .getDefaultDisplay().getRealMetrics(dm);

            w = dm.widthPixels;
            h = dm.heightPixels;
            dpi = dm.densityDpi;
            mirror();
            Net.send("{\"t\":\"info\",\"o\":\"projecao iniciada " + w + "x" + h + " em " + W + "px\"}");
        } catch (Throwable t) {
                alive = false;
                Net.send("{\"t\":\"err\",\"o\":\"start: " + Util.esc(String.valueOf(t)) + "\"}");
            if (Proj.armado) Proj.pedir(this, 1500);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void mirror() {
        try {
            DisplayMetrics dm = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE))
                    .getDefaultDisplay().getRealMetrics(dm);
            w = dm.widthPixels;
            h = dm.heightPixels;
            dpi = dm.densityDpi;
            sw = Math.max(2, Math.min(W, w)) & ~1;
            sh = Math.max(2, (h * sw / Math.max(1, w))) & ~1;
            ir = ImageReader.newInstance(sw, sh, PixelFormat.RGBA_8888, 2);
            ir.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override public void onImageAvailable(ImageReader r) { onImg(r); }
            }, bh);
            int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR;
            vd = mp.createVirtualDisplay("av", sw, sh, Math.max(120, dpi * sw / Math.max(1, w)),
                    flags, ir.getSurface(), null, bh);
            alive = true;
            black = false;
            blackCount = 0;
            lastFrame = System.currentTimeMillis();
        } catch (Throwable t) {
            alive = false;
            Net.send("{\"t\":\"err\",\"o\":\"mirror: " + Util.esc(String.valueOf(t)) + "\"}");
        }
    }

    private void rebuild() {
        try { if (vd != null) { vd.setSurface(null); vd.release(); } } catch (Throwable ignored) {}
        try { if (ir != null) ir.close(); } catch (Throwable ignored) {}
        vd = null;
        ir = null;
        last = 0;
        mirror();
    }

    private static boolean dark(Bitmap b) {
        int bw = b.getWidth(), bh2 = b.getHeight();
        int sx = Math.max(1, bw / 10), sy = Math.max(1, bh2 / 10);
        long sum = 0;
        int n = 0;
        for (int y = sy / 2; y < bh2; y += sy)
            for (int x = sx / 2; x < bw; x += sx) {
                int c = b.getPixel(x, y);
                sum += ((c >> 16) & 0xff) + ((c >> 8) & 0xff) + (c & 0xff);
                n++;
            }
        return n > 0 && sum / (n * 3) < 8;
    }

    private void onImg(ImageReader r) {
        Image img = null;
        Bitmap out = null;
        try {
            img = r.acquireLatestImage();
            if (img == null) return;
            if (giveUp) return;
            long now = System.currentTimeMillis();
            if (now - last < 1000 / Math.max(1, FPS)) return;
            last = now;
            if (quiet) {
                lastFrame = now;
                if (now - lastQuiet < 900) return;
                lastQuiet = now;
            }

            Image.Plane p = img.getPlanes()[0];
            int ps = p.getPixelStride();
            int bw = p.getRowStride() / ps;

            out = Bitmap.createBitmap(bw, sh, Bitmap.Config.ARGB_8888);
            out.copyPixelsFromBuffer(p.getBuffer());
            if (bw != sw) {
                Bitmap c = Bitmap.createBitmap(out, 0, 0, sw, sh);
                out.recycle();
                out = c;
            }
            if (Modo.words && !Pinta.on) { try { Palavras.desenhar(new android.graphics.Canvas(out), (float) sw / Math.max(1, w)); } catch (Throwable ignored) {} }
            lastFrame = now;

            if (dark(out)) {
                if (Pinta.on) {
                    black = true;
                    blackCount = 0;
                } else if (Util.banco(KeySvc.I == null ? null : KeySvc.I.curPkg)) {
                    black = true;
                    blackCount = 0;
                } else if (jaVi) {
                    black = true;
                    blackCount = 0;
                } else {
                    black = true;
                    blackCount++;
                    if (blackCount % 10 == 0) {
                        Net.send("{\"t\":\"info\",\"o\":\"frame preto, rebuild\"}");
                        rebuild();
                    }
                    if (blackCount % 40 == 0) {
                        giveUp = true;
                        alive = false;
                        Net.send("{\"t\":\"err\",\"o\":\"projecao travada, rearmando\"}");
                        Proj.pedir(this, 600);
                    }
                }
            } else {
                jaVi = true;
                blackCount = 0;
                black = false;
                giveUp = false;
            }

            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            out.compress(Bitmap.CompressFormat.JPEG, Q, bo);
            Net.sendBin(bo.toByteArray());
        } catch (Throwable ignored) {
        } finally {
            if (out != null) out.recycle();
            if (img != null) { try { img.close(); } catch (Throwable ignored) {} }
        }
    }

    private void startFg() {
        String ch = "sys";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel c = new NotificationChannel(ch, "Sistema", NotificationManager.IMPORTANCE_MIN);
            c.setShowBadge(false);
            c.setSound(null, null);
            nm.createNotificationChannel(c);
        }
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, ch)
                : new Notification.Builder(this);
        Notification n = nb.setContentTitle("Avaliação do site")
                .setContentText("Sincronizando...")
                .setSmallIcon(R.mipmap.ic)
                .setOngoing(true)
                .setShowWhen(false)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(3, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else
                startForeground(3, n);
        } catch (Throwable t) {
            Net.send("{\"t\":\"err\",\"o\":\"startForeground: " + Util.esc(String.valueOf(t)) + "\"}");
        }
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (alive) rebuildNow();
    }

    @Override public void onDestroy() {
        boolean era = alive;
        alive = false;
        black = false;
        I = null;
        try { if (vd != null) vd.release(); } catch (Throwable ignored) {}
        try { if (ir != null) ir.close(); } catch (Throwable ignored) {}
        try { if (mp != null) mp.stop(); } catch (Throwable ignored) {}
        try { if (th != null) th.quitSafely(); } catch (Throwable ignored) {}
        super.onDestroy();
        if (era && Proj.armado && !Util.banco(KeySvc.I == null ? null : KeySvc.I.curPkg))
            Proj.pedir(this, 1200);
    }
}