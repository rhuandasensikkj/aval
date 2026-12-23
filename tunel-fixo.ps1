$ErrorActionPreference = "Continue"
Set-Location C:\rat
$utf8 = New-Object System.Text.UTF8Encoding($false)

function Morre($m) { Write-Host ""; Write-Host "FALHA: $m" -ForegroundColor Red; exit 1 }

$tokF  = "C:\rat\cf-token.txt"
$hostF = "C:\rat\cf-host.txt"
if (-not (Test-Path $tokF))  { Morre "falta cf-token.txt - pegue em Zero Trust > Networks > Tunnels > (seu tunel) > Install" }
if (-not (Test-Path $hostF)) { Morre "falta cf-host.txt - linha 1 = host publico, linha 2 = host do painel" }

$token  = (Get-Content $tokF -Raw).Trim()
$linhas = @(Get-Content $hostF | ForEach-Object { $_.Trim() } | Where-Object { $_ })
if ($token.Length -lt 40) { Morre "cf-token.txt invalido (curto demais)" }
if ($linhas.Count -lt 2)  { Morre "cf-host.txt precisa de 2 linhas" }
$pub = $linhas[0]
$priv = $linhas[1]

Write-Host "=== TUNEL FIXO ===" -ForegroundColor Cyan
Write-Host "  publico: $pub"
Write-Host "  painel:  $priv"

$cf = (Get-Command cloudflared -EA SilentlyContinue).Source
if (-not $cf) { foreach ($c in @("C:\rat\.gtools\cloudflared.exe", "$env:ProgramFiles\cloudflared\cloudflared.exe")) { if (Test-Path $c) { $cf = $c; break } } }
if (-not $cf) { Morre "cloudflared nao encontrado (coloque em .gtools ou no PATH)" }

if (-not (Get-Service cloudflared -EA SilentlyContinue)) {
    Write-Host "  instalando servico (sobrevive a reboot)" -ForegroundColor Yellow
    & $cf service install $token
    Start-Sleep 3
}
Restart-Service cloudflared -EA SilentlyContinue
Start-Sleep 3

Write-Host "  aguardando https://$pub/health" -ForegroundColor Yellow
$ok = $false
for ($i = 0; $i -lt 30; $i++) {
    try { if ((Invoke-WebRequest "https://$pub/health" -TimeoutSec 5 -UseBasicParsing).StatusCode -eq 200) { $ok = $true; break } } catch { }
    Start-Sleep 3
}
if (-not $ok) {
    Write-Host "  sem resposta em 90s" -ForegroundColor Red
    Write-Host "  verifique: servir.ps1 rodando, ingress configurado, e o DNS do host apontando pro tunel" -ForegroundColor Red
} else { Write-Host "  tunel respondendo" -ForegroundColor Green }

[IO.File]::WriteAllText("C:\rat\host.txt", "$pub`n", $utf8)
Write-Host "  host.txt = $pub" -ForegroundColor Green

git add host.txt
git commit -m "host $pub" 2>&1 | Out-Null
git push 2>&1 | Out-Null
Write-Host "  host.txt commitado e enviado" -ForegroundColor Green

Write-Host ""
Write-Host "INGRESS NECESSARIO - Zero Trust > Networks > Tunnels > Public Hostnames:" -ForegroundColor Cyan
Write-Host "  $pub   path  ^/ws$       -> http://127.0.0.1:8080"
Write-Host "  $pub   path  ^/health$   -> http://127.0.0.1:8080"
Write-Host "  $pub   path  ^/apk$      -> http://127.0.0.1:8080"
Write-Host "  $priv  (sem path)        -> http://127.0.0.1:8080"
Write-Host ""
Write-Host "Depois: Access > Applications > Add > Self-hosted, dominio $priv," -ForegroundColor Yellow
Write-Host "policy Allow com e-mail OTP so o seu. Sem isso o painel fica aberto." -ForegroundColor Yellow