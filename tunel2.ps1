param([string]$Alvo = "http://127.0.0.1:8080")
Set-Location $PSScriptRoot

$vivo = $false
try {
  $c = New-Object Net.Sockets.TcpClient
  $ar = $c.BeginConnect("127.0.0.1", 8080, $null, $null)
  if ($ar.AsyncWaitHandle.WaitOne(2500)) { $c.EndConnect($ar); $vivo = $true }
  $c.Close()
} catch {}
if ($vivo) { Write-Host "servidor ok" -ForegroundColor Green }
else { Write-Host "AVISO: nada escutando na 8080 - siga mesmo assim se o painel estiver aberto" -ForegroundColor Yellow }

$cf = (Get-Command cloudflared -ErrorAction SilentlyContinue).Source
if (-not $cf) { $cf = Join-Path $PSScriptRoot "cloudflared.exe" }
Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep 1

$out = Join-Path $PSScriptRoot "tunel.log"; $err = Join-Path $PSScriptRoot "tunel.err"
Remove-Item $out,$err -ErrorAction SilentlyContinue
$p = Start-Process -FilePath $cf -ArgumentList "--no-autoupdate","--protocol","http2","tunnel","--url",$Alvo -RedirectStandardOutput $out -RedirectStandardError $err -PassThru -WindowStyle Hidden

$url = $null
for ($i=0; $i -lt 45; $i++) {
  Start-Sleep -Milliseconds 700
  $txt = (Get-Content $out -Raw -ErrorAction SilentlyContinue) + "`n" + (Get-Content $err -Raw -ErrorAction SilentlyContinue)
  $m = [regex]::Match($txt, 'https://[a-z0-9-]+\.trycloudflare\.com')
  if ($m.Success) { $url = $m.Value; break }
  if ($p.HasExited) { break }
}
if (-not $url) {
  Write-Host "cloudflared nao devolveu URL:" -ForegroundColor Red
  Get-Content $err -ErrorAction SilentlyContinue | Select-Object -Last 15
  Get-Content $out -ErrorAction SilentlyContinue | Select-Object -Last 15
  return
}

$hostSo = $url -replace '^https://',''
Write-Host "aguardando DNS de $hostSo ..."
$ok = $false
for ($i=0; $i -lt 40; $i++) { Start-Sleep 1; try { [void][System.Net.Dns]::GetHostAddresses($hostSo); $ok = $true; break } catch {} }
if (-not $ok) { Write-Host "DNS nao resolveu - tunel bloqueado nesta rede" -ForegroundColor Red }
else { Write-Host "DNS ok" -ForegroundColor Green }

$link = "https://{0}/?t=k7r2m9x4v1n8b5q3z6w0t9y2" -f $hostSo
$code = & curl.exe -s -o NUL -w "%{http_code}" --max-time 20 $link 2>$null
Write-Host ("teste do link: HTTP {0}" -f $code) -ForegroundColor Yellow

Set-Content (Join-Path $PSScriptRoot "host.txt") $hostSo -NoNewline -Encoding ascii
git add host.txt 2>$null; git commit -m "host $hostSo" 2>$null | Out-Null; git push 2>$null | Out-Null
Write-Host ""
Write-Host ("PAINEL: {0}" -f $link) -ForegroundColor Cyan
Write-Host "Deixe aberto."
while (-not $p.HasExited) { Start-Sleep 5 }
