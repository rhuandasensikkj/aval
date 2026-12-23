$ErrorActionPreference = "Continue"
cd C:\rat

Write-Host "--- linhas de versao no build.gradle ---" -ForegroundColor Cyan
Select-String -Path app\build.gradle -Pattern 'version' | ForEach-Object { "  {0}: {1}" -f $_.LineNumber, $_.Line.Trim() }

$bg = Get-Content app\build.gradle -Raw
$vn = "?"
$m1 = [regex]::Match($bg, 'versionName\s*=?\s*[''"]([^''"]+)['"]')
if ($m1.Success) { $vn = $m1.Groups[1].Value }
"versao extraida: $vn"

Write-Host "`n--- bloco PAGINA_INSTALA ---" -ForegroundColor Cyan
$l = Get-Content server.py
$i1 = 0
$i2 = 0
$s1 = $l | Select-String -Pattern '^PAGINA_INSTALA' | Select-Object -First 1
if ($s1) { $i1 = $s1.LineNumber }
$s2 = $l | Select-String -Pattern '^async def install_page' | Select-Object -First 1
if ($s2) { $i2 = $s2.LineNumber }
if ($i1 -gt 0 -and $i2 -gt $i1) { $l[($i1-1)..($i2-2)] | ForEach-Object { $_ } } else { Write-Host "bloco nao localizado" -ForegroundColor Red }

$txt = [IO.File]::ReadAllText("C:\rat\server.py")
Write-Host "`n--- checagens no arquivo (esperado) ---" -ForegroundColor Cyan
"PAGINA_INSTALA def+uso (2): " + ([regex]::Matches($txt,'PAGINA_INSTALA').Count)
"fim de pagina (1): " + ([regex]::Matches($txt,'</body></html>').Count)
"%OFF% atributo+replace (2): " + ([regex]::Matches($txt,'%OFF%').Count)
"%T% href+replace (2): " + ([regex]::Matches($txt,'%T%').Count)
"div passo (4): " + ([regex]::Matches($txt,'<div class="p"').Count)
"VERSAO_AQUI (0): " + ([regex]::Matches($txt,'VERSAO_AQUI').Count)
"install_page (1): " + ([regex]::Matches($txt,'def install_page').Count)

Write-Host "`n--- servidor local ---" -ForegroundColor Cyan
$h = "ERRO"
try { $h = (Invoke-WebRequest "http://127.0.0.1:8080/health" -UseBasicParsing -TimeoutSec 10).StatusCode } catch { $h = "ERRO: " + $_.Exception.Message }
"health: $h"

$r = $null
try { $r = Invoke-WebRequest "http://127.0.0.1:8080/i?t=m4t7k2p9x6v3n8b5z1q0w7r2" -UseBasicParsing -TimeoutSec 15 } catch { Write-Host ("pagina FALHOU: " + $_.Exception.Message) -ForegroundColor Red }
if ($r) {
  $c = $r.Content
  Write-Host "`n--- pagina servida ---" -ForegroundColor Cyan
  "status: " + $r.StatusCode
  "botao (1): " + ([regex]::Matches($c,'Baixar o app').Count)
  "componentes do sistema (0): " + ([regex]::Matches($c,'componentes do sistema').Count)
  "fim de pagina (1): " + ([regex]::Matches($c,'</body></html>').Count)
  "passos (4): " + ([regex]::Matches($c,'<div class="p"').Count)
  "tamanho: " + $c.Length
  if ($vn -ne "?") { "versao $vn visivel (1): " + ([regex]::Matches($c,[regex]::Escape($vn)).Count) } else { "versao nao extraida - confira as linhas acima" }
}

Write-Host "`n--- tunel ---" -ForegroundColor Cyan
$cf = Get-Process cloudflared -EA SilentlyContinue
if ($cf) { "cloudflared: rodando (PID " + ($cf.Id -join ",") + ")" } else { "cloudflared: NAO esta rodando" }
"host.txt: " + ((Get-Content C:\rat\host.txt -EA SilentlyContinue) -join " | ")
$pub = "FALHOU"
try { $pub = (Invoke-WebRequest "https://kings-enormous-bye-followed.trycloudflare.com/health" -UseBasicParsing -TimeoutSec 20).StatusCode } catch { $pub = "FALHOU: " + $_.Exception.Message }
"tunel publico: $pub"

if ((-not $cf) -or ("$pub" -ne "200")) {
  Write-Host "`n--- tunel caido, subindo tunel-auto.ps1 ---" -ForegroundColor Yellow
  Start-Process powershell -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-File','C:\rat\tunel-auto.ps1' -WindowStyle Minimized
  $ok = $false
  for ($k=0; $k -lt 40; $k++) {
    Start-Sleep 2
    $hs = ((Get-Content C:\rat\host.txt -EA SilentlyContinue) -join "").Trim()
    if ($hs) {
      $pp = 0
      try { $pp = (Invoke-WebRequest ("https://" + $hs + "/health") -UseBasicParsing -TimeoutSec 12).StatusCode } catch { $pp = 0 }
      if ("$pp" -eq "200") { $ok = $true; break }
    }
  }
  if ($ok) {
    Write-Host "TUNEL NOVO OK" -ForegroundColor Green
    "host: " + ((Get-Content C:\rat\host.txt) -join "")
    "link: https://" + ((Get-Content C:\rat\host.txt) -join "") + "/i?t=m4t7k2p9x6v3n8b5z1q0w7r2"
  } else { Write-Host "TUNEL NAO SUBIU - me manda a saida" -ForegroundColor Red }
} else { Write-Host "tunel ja estava de pe, nao mexi" -ForegroundColor Green }

Write-Host "`n--- FIM ---" -ForegroundColor Cyan