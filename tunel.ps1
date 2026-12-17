$ErrorActionPreference = "Continue"
$repo = $PSScriptRoot
Set-Location $repo
$tk = (Get-Content (Join-Path $repo "token.txt") -Raw).Trim()
$hostfile = Join-Path $repo "host.txt"
$log = Join-Path $repo "tunel.log"
$ts = "C:\Program Files\Tailscale\tailscale.exe"
$alvo = "srv-01.taild5d6cf.ts.net"

function Loga($m, $c) { $l = "[{0}] {1}" -f (Get-Date -Format "HH:mm:ss"), $m; Add-Content $log $l; Write-Host $l -ForegroundColor $c }
function Vivo($u) { $c = & curl.exe -s -o NUL -w "%{http_code}" --max-time 15 $u 2>$null; return ($c -eq "200") }
function Porta { try { $t = New-Object Net.Sockets.TcpClient; $a = $t.BeginConnect("127.0.0.1",8080,$null,$null); if ($a.AsyncWaitHandle.WaitOne(2000)) { $t.EndConnect($a); $t.Close(); return $true }; $t.Close() } catch {} ; return $false }

function Publica($h) {
    Set-Content $hostfile $h -NoNewline -Encoding ascii
    Set-Content (Join-Path $repo "painel-url.txt") ("https://{0}/?t={1}" -f $h, $tk) -NoNewline -Encoding ascii
    git add -f host.txt 2>&1 | Out-Null
    git -c user.name="aval" -c user.email="aval@local" commit -m "host $h" 2>&1 | Out-Null
    $p = git push origin HEAD:main 2>&1
    if ($LASTEXITCODE -ne 0) {
        Loga "PUSH FALHOU - aparelho novo nao vai achar o host" Red
        $p | ForEach-Object { Loga ("   " + $_) DarkGray }
        Loga "corrija com: git push origin HEAD:main" Yellow
        return $false
    }
    Loga "host publicado: $h" Green
    return $true
}

function Funnel {
    if (-not (Test-Path $ts)) { Loga "tailscale ausente" Yellow; return $null }
    $s = & $ts status --json 2>$null | ConvertFrom-Json
    if (-not $s -or $s.BackendState -ne "Running") { Loga "tailscale desconectado" Yellow; return $null }
    if ($s.Self.DNSName.TrimEnd('.') -ne $alvo) {
        Loga "renomeando maquina para srv-01" Yellow
        & $ts set --hostname "srv-01" 2>&1 | Out-Null
        Start-Sleep 6
        $s = & $ts status --json 2>$null | ConvertFrom-Json
    }
    $n = $s.Self.DNSName.TrimEnd('.')
    if ($n -ne $alvo) { Loga "nome ficou $n (diferente de $alvo)" Yellow }
    $r = & $ts funnel --bg --https=443 8080 2>&1
    Start-Sleep 8
    if (-not (Vivo "https://$n/health?t=$tk")) {
        Loga "funnel nao respondeu" Yellow
        $r | Select-Object -Last 6 | ForEach-Object { Loga ("   " + $_) DarkGray }
        return $null
    }
    Loga "FUNNEL ATIVO E SAUDAVEL: https://$n" Green
    Publica $n | Out-Null
    return $n
}

function Quick {
    $cf = (Get-Command cloudflared -ErrorAction SilentlyContinue).Source
    if (-not $cf) { $cf = "C:\Program Files (x86)\cloudflared\cloudflared.exe" }
    if (-not (Test-Path $cf)) { $cf = "cloudflared" }
    Loga "abrindo quick tunnel" Cyan
    $err = Join-Path $env:TEMP "cf-q.err"
    Remove-Item $err -ErrorAction SilentlyContinue
    $p = Start-Process -FilePath $cf -ArgumentList "tunnel","--no-autoupdate","--protocol","http2","--edge-ip-version","4","--url","http://127.0.0.1:8080" -RedirectStandardError $err -RedirectStandardOutput (Join-Path $env:TEMP "cf-q.out") -PassThru -WindowStyle Hidden
    $h = $null
    for ($i = 0; $i -lt 90; $i++) {
        Start-Sleep -Milliseconds 700
        if (Test-Path $err) { $m = Select-String -Path $err -Pattern "https://([a-z0-9-]+\.trycloudflare\.com)" -AllMatches; if ($m) { $h = $m.Matches[0].Groups[1].Value; break } }
        if ($p.HasExited) { break }
    }
    if (-not $h) { Loga "quick tunnel sem endereco" Yellow; if (-not $p.HasExited) { Stop-Process -Id $p.Id -Force }; return }
    $ok = $false
    for ($i = 0; $i -lt 40; $i++) { Start-Sleep 1; if (Vivo "https://$h/health?t=$tk") { $ok = $true; break } }
    if (-not $ok) { Loga "quick tunnel nao respondeu" Yellow; Stop-Process -Id $p.Id -Force; return }
    Loga "QUICK ATIVO: https://$h" Green
    Publica $h | Out-Null
    Wait-Process -Id $p.Id
    Loga "quick caiu, reabrindo em 3s" Yellow
    Start-Sleep 3
}

Loga "=== tunel iniciado ===" Cyan
while ($true) {
    while (-not (Porta)) { Loga "esperando o servidor na 8080" Yellow; Start-Sleep 2 }
    $f = Funnel
    if ($f) {
        $falhas = 0
        while ($true) {
            Start-Sleep 40
            if (Vivo "https://$f/health?t=$tk") { $falhas = 0; continue }
            $falhas++
            Loga "funnel sem resposta ($falhas/3)" Yellow
            if ($falhas -ge 3) { Loga "trocando para quick tunnel" Red; & $ts funnel reset 2>&1 | Out-Null; break }
            Start-Sleep 15
        }
    }
    Quick
}