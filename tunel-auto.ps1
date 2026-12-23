$exe = "C:\rat\cloudflared.exe"
if (-not (Test-Path $exe)) { $exe = "C:\Program Files (x86)\cloudflared\cloudflared.exe" }
$log = "C:\rat\cf-auto.log"
$tok = "m4t7k2p9x6v3n8b5z1q0w7r2"
function Testa($ho) {
  if (-not $ho) { return $false }
  try { $s = (Invoke-WebRequest ("https://" + $ho + "/health?t=" + $tok) -UseBasicParsing -TimeoutSec 12).StatusCode } catch { $s = 0 }
  return ($s -eq 200)
}
while ($true) {
  $loc = 0
  try { $loc = (Invoke-WebRequest ("http://127.0.0.1:8080/health?t=" + $tok) -UseBasicParsing -TimeoutSec 5).StatusCode } catch { $loc = 0 }
  if ($loc -ne 200) { Start-Sleep 10; continue }
  $ho = ((Get-Content C:\rat\host.txt -EA SilentlyContinue) -join "").Trim()
  $ok = Testa $ho
  $p = Get-Process cloudflared -EA SilentlyContinue
  if ($ok -and $p) { Start-Sleep 10; continue }
  if ($p) { $p | ForEach-Object { try { $_.Kill() } catch {} }; Start-Sleep 2 }
  Remove-Item $log -Force -EA SilentlyContinue
  Start-Process -FilePath $exe -ArgumentList 'tunnel','--url','http://127.0.0.1:8080','--logfile',$log,'--loglevel','info','--no-autoupdate' -WindowStyle Hidden
  $u = $null
  for ($i=0; $i -lt 60; $i++) {
    Start-Sleep 1
    $lg = Get-Content $log -Raw -EA SilentlyContinue
    if ($lg) { $m = [regex]::Match($lg, 'https://[a-z0-9-]+\.trycloudflare\.com'); if ($m.Success) { $u = $m.Value; break } }
  }
  if ($u) {
    $novo = $u -replace '^https://',''
    Set-Content C:\rat\host.txt $novo -Encoding ASCII
    try { Add-Content $log ("[" + (Get-Date -f 'HH:mm:ss') + "] host: " + $novo) } catch {}
    for ($i=0; $i -lt 40; $i++) { Start-Sleep 3; if (Testa $novo) { break } }
  }
  Start-Sleep 5
}