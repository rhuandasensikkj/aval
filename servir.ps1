$repo = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }
Set-Location $repo
Get-Process python,cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Seconds 2
$py = Get-Command python -ErrorAction SilentlyContinue
if (-not $py) { $py = Get-Command py -ErrorAction SilentlyContinue }
if (-not $py) { Write-Host "python nao encontrado" -ForegroundColor Red; exit 1 }
Start-Process -FilePath $py.Source -ArgumentList "server.py" -WorkingDirectory $repo
$ok = $false
for ($i = 0; $i -lt 20; $i++) {
    Start-Sleep -Milliseconds 500
    try { if ((Invoke-WebRequest "http://127.0.0.1:8080/health?t=m4t7k2p9x6v3n8b5z1q0w7r2" -TimeoutSec 3 -UseBasicParsing).StatusCode -eq 200) { $ok = $true; break } } catch {}
}
if (-not $ok) { Write-Host "servidor nao respondeu" -ForegroundColor Red; exit 1 }
Write-Host "servidor ok" -ForegroundColor Green

$tok = "m4t7k2p9x6v3n8b5z1q0w7r2"
if (Test-Path (Join-Path $repo "cf-token.txt")) {
    Start-Process -FilePath "powershell" -ArgumentList "-NoExit","-ExecutionPolicy","Bypass","-File","$repo\tunel-fixo.ps1" -WorkingDirectory $repo
    Start-Sleep -Seconds 6
    $h = if (Test-Path (Join-Path $repo "cf-host.txt")) { (Get-Content (Join-Path $repo "cf-host.txt") -Raw).Trim() } else { "" }
    if ($h.Length -gt 5) {
        Write-Host "https://$h/?t=$tok" -ForegroundColor Green
        Write-Host "painel antigo: https://$h/v1?t=$tok" -ForegroundColor DarkGray
        Write-Host "instalacao: https://$h/i?t=$tok" -ForegroundColor Green
        exit 0
    }
    Write-Host "tunel fixo nao subiu, caindo para tunel rapido" -ForegroundColor Yellow
}
Remove-Item (Join-Path $repo "painel-url.txt") -ErrorAction SilentlyContinue
Start-Process -FilePath "powershell" -ArgumentList "-NoExit","-ExecutionPolicy","Bypass","-File","$repo\tunel.ps1" -WorkingDirectory $repo
for ($i = 0; $i -lt 70; $i++) {
    Start-Sleep -Seconds 1
    if (Test-Path (Join-Path $repo "painel-url.txt")) {
        $l = (Get-Content (Join-Path $repo "painel-url.txt") -Raw)
        if ($l -and $l.Trim().Length -gt 20) { Write-Host $l.Trim() -ForegroundColor Green; break }
    }
}