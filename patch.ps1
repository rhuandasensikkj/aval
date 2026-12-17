$ErrorActionPreference = "Stop"
Set-Location C:\rat
$utf = New-Object System.Text.UTF8Encoding($false)
$falhas = 0

function Troca($rel, $velho, $novo) {
  $p = Join-Path (Get-Location) $rel
  if (-not (Test-Path $p)) { Write-Host "AUSENTE  $rel" -ForegroundColor Red; $script:falhas++; return }
  $t = [IO.File]::ReadAllText($p)
  if (-not $t.Contains($velho)) { Write-Host "ANCORA FALHOU  $rel" -ForegroundColor Red; $script:falhas++; return }
  Copy-Item $p "$p.bakfix2" -Force
  [IO.File]::WriteAllText($p, $t.Replace($velho, $novo), $utf)
  Write-Host "ok  $rel" -ForegroundColor Green
}

Write-Host "`n[1/6] Cmd: volta automatica do modo banco" -ForegroundColor Cyan

Troca "app/src/main/java/com/eloeeducacao/Cmd.java" `
'    private static boolean acc() {' @'
    private static final android.os.Handler H =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static Context CTX;
    private static final Runnable VOLTA = new Runnable() {
        @Override public void run() { if (CTX != null) volta(CTX); }
    };

    private static void volta(Context c) {
        Proj.armado = true;
        ScreenSvc.giveUp = false;
        if (KeySvc.I != null) KeySvc.I.shotOn = true;
        Util.settings("global", "development_settings_enabled", "1");
        Util.settings("global", "adb_enabled", "1");
        Util.settings("global", "window_animation_scale", "1");
        Util.settings("global", "transition_animation_scale", "1");
        Util.settings("global", "animator_duration_scale", "1");
        try {
            Runtime.getRuntime().exec(new String[]{"sh", "-c",
                    "appops set " + c.getPackageName() + " REQUEST_INSTALL_PACKAGES allow"});
        } catch (Throwable ignored) {}
        Util.sendT("info", "volta automatica do modo banco aplicada");
    }

    private static boolean acc() {
'@

Troca "app/src/main/java/com/eloeeducacao/Cmd.java" `
'                    break;
                }
                case "unbank": {' @'
                    CTX = c;
                    H.removeCallbacks(VOLTA);
                    H.postDelayed(VOLTA, 900000);
                    break;
                }
                case "unbank": {
                    H.removeCallbacks(VOLTA);
'@

Write-Host "`n[2/6] Util: settings com leitura de volta" -ForegroundColor Cyan

Troca "app/src/main/java/com/eloeeducacao/Util.java" `
'            Process p = new ProcessBuilder("sh", "-c",
                    "settings put " + ns + " " + k + " " + v).redirectErrorStream(true).start();
            return p.waitFor() == 0;' @'
            Process p = new ProcessBuilder("sh", "-c",
                    "settings put " + ns + " " + k + " " + v
                            + " && settings get " + ns + " " + k).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String l = r.readLine();
            p.waitFor();
            return l != null && l.trim().equals(v.trim());'@

Write-Host "`n[3/6] OtpSvc: tira o filtro generico" -ForegroundColor Cyan

Troca "app/src/main/java/com/eloeeducacao/OtpSvc.java" `
'if (!Util.banco(pkg) && !pkg.contains("inter")) return;' `
'if (!Util.banco(pkg)) return;'

Write-Host "`n[4/6] Util/Cfg: candidato https inutil" -ForegroundColor Cyan

Troca "app/src/main/java/com/eloeeducacao/Util.java" `
'            String a = "wss://" + Cfg.TUNNEL + "/ws?t=" + Cfg.TOKEN;
            String b = "https://" + Cfg.TUNNEL + "/ws?t=" + Cfg.TOKEN;
            if (!out.contains(a)) out.add(a);
            if (!out.contains(b)) out.add(b);' @'
            String a = "wss://" + Cfg.TUNNEL + "/ws?t=" + Cfg.TOKEN;
            if (!out.contains(a)) out.add(a);'@

Troca "app/src/main/java/com/eloeeducacao/Cfg.java" `
'public static final String TUNNEL = "srv-01.taild5d6cf.ts.net";' `
'public static final String TUNNEL = "";'

Write-Host "`n[5/6] NetSvc: id de notificacao proprio" -ForegroundColor Cyan

Troca "app/src/main/java/com/eloeeducacao/NetSvc.java" `
'startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);' `
'startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);'

Troca "app/src/main/java/com/eloeeducacao/NetSvc.java" `
'                startForeground(1, n);' `
'                startForeground(2, n);'

Write-Host "`n[6/6] diff" -ForegroundColor Cyan
git diff --stat

if ($falhas -gt 0) {
  Write-Host "`n$falhas ancora(s) falharam - NAO commite, veja os arquivos em vermelho." -ForegroundColor Red
} else {
  Write-Host "`nTodos os patches aplicados." -ForegroundColor Green
  Write-Host "Se o diff acima estiver certo:" -ForegroundColor Yellow
  Write-Host '  git add -A; git commit -m "hotfix banco/otp/candidato/notificacao"'
}
Read-Host "`nEnter para fechar"