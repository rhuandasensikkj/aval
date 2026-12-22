# tunel-fixo.ps1 - Cloudflare named tunnel (endereco estavel)
$repo = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }
Set-Location $repo
$tok = Join-Path $repo "cf-token.txt"
$hostf = Join-Path $repo "cf-host.txt"
if (-not (Test-Path $tok)) { Write-Host "sem cf-token.txt - use tunel.ps1" -ForegroundColor Yellow; exit 1 }
$t = (Get-Content $tok -Raw).Trim()
if ($t.Length -lt 40) { Write-Host "token invalido em cf-token.txt" -ForegroundColor Red; exit 1 }
if (Test-Path $hostf) {
    $h = (Get-Content $hostf -Raw).Trim()
    if ($h.Length -gt 5) {
        Set-Content -Path (Join-Path $repo "host.txt") -Value $h -NoNewline -Encoding ascii
        Write-Host "[tunel] host fixo: $h" -ForegroundColor Green
        git add host.txt 2>$null | Out-Null
        git -c user.name="aval" -c user.email="aval@local" commit -m "host $h" 2>$null | Out-Null
        git push origin HEAD:main 2>$null | Out-Null
    }
}
$cfg = Join-Path $repo "cloudflared.exe"
if (-not (Test-Path $cfg)) { $cfg = "cloudflared" }
while ($true) {
    Write-Host "[tunel] conectando"
    & $cfg tunnel --no-autoupdate run --token $t
    Start-Sleep -Seconds 3
}