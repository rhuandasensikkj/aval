$repo = $PSScriptRoot
Set-Location $repo
$tf = Join-Path $repo "token.txt"
if (-not (Test-Path $tf)) { Set-Content $tf "k7r2m9x4v1n8b5q3z6w0t9y2" -NoNewline -Encoding ascii }
$env:AVAL_TOKEN = (Get-Content $tf -Raw).Trim()

Get-Process python, py, cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force
& "C:\Program Files\Tailscale\tailscale.exe" funnel reset 2>$null | Out-Null
Start-Sleep 2

$raw = "https://raw.githubusercontent.com/rhuandasendasikkj/aval/main/host.txt"
$rc = & curl.exe -s -o NUL -w "%{http_code}" --max-time 15 $raw
if ($rc -ne "200") { Write-Host "AVISO: host.txt nao abre publico (HTTP $rc) - repo privado quebra a descoberta" -ForegroundColor Red }
else { Write-Host "descoberta ok: host.txt publico" -ForegroundColor Green }

$py = (Get-Command python -ErrorAction SilentlyContinue)
if (-not $py) { $py = (Get-Command py -ErrorAction SilentlyContinue) }
if (-not $py) { Write-Host "python fora do PATH" -ForegroundColor Red; exit 1 }

Start-Process -FilePath $py.Source -ArgumentList "server.py" -WorkingDirectory $repo -WindowStyle Hidden
$ok = $false
for ($i = 0; $i -lt 24; $i++) {
    Start-Sleep -Milliseconds 500
    try { if ((Invoke-WebRequest ("http://127.0.0.1:8080/health?t=" + $env:AVAL_TOKEN) -TimeoutSec 3 -UseBasicParsing).StatusCode -eq 200) { $ok = $true; break } } catch {}
}
if (-not $ok) { Write-Host "servidor nao subiu" -ForegroundColor Red; exit 1 }
Write-Host "servidor ok, token do APK aceito" -ForegroundColor Green

$marca = 0
if (Test-Path (Join-Path $repo "painel-url.txt")) { $marca = (Get-Item (Join-Path $repo "painel-url.txt")).LastWriteTime.Ticks }
Start-Process -FilePath "powershell" -ArgumentList "-NoExit","-ExecutionPolicy","Bypass","-File",(Join-Path $repo "tunel.ps1") -WorkingDirectory $repo

for ($i = 0; $i -lt 120; $i++) {
    Start-Sleep -Seconds 1
    $pf = Join-Path $repo "painel-url.txt"
    if (Test-Path $pf) {
        if ((Get-Item $pf).LastWriteTime.Ticks -ne $marca) {
            $l = (Get-Content $pf -Raw).Trim()
            if ($l.Length -gt 20) {
                Write-Host ""
                Write-Host "PAINEL: $l" -ForegroundColor Cyan
                Write-Host ("APK:    " + ($l -replace "/\?t=.*", ("/i?t=" + $env:AVAL_TOKEN))) -ForegroundColor Cyan
                break
            }
        }
    }
}