$ErrorActionPreference = "Stop"
Set-Location C:\rat
$utf8 = New-Object System.Text.UTF8Encoding($false)
$Simular = $args -contains "Simular"
$SemPush = $args -contains "SemPush"

$gr       = "C:\rat\app\build.gradle"
$apkBuild = "C:\rat\app\build\outputs\apk\release\app-release.apk"
$apkFinal = "C:\rat\aval.apk"
$gradle   = "C:\rat\.gtools\gradle-8.9\bin\gradle.bat"
$backupGr = $null

function Morre($m) {
    Write-Host ""
    Write-Host "FALHA: $m" -ForegroundColor Red
    if ($backupGr -and (Test-Path $backupGr)) {
        Copy-Item $backupGr $gr -Force
        Write-Host "build.gradle restaurado (versao nao avancou)" -ForegroundColor Yellow
    }
    exit 1
}

Write-Host "=== PUBLICAR ===" -ForegroundColor Cyan
if (-not (Test-Path $gr))     { Morre "app\build.gradle ausente" }
if (-not (Test-Path $gradle)) { Morre "gradle ausente: $gradle" }

$t = [IO.File]::ReadAllText($gr)
$mc = [regex]::Matches($t, '(?m)^\s*versionCode\s+(\d+)[ \t]*$')
$mn = [regex]::Matches($t, "versionName\s+'([0-9]+\.[0-9]+\.[0-9]+)'")
if ($mc.Count -ne 1) { Morre "esperava 1 versionCode, achei $($mc.Count)" }
if ($mn.Count -ne 1) { Morre "esperava 1 versionName x.y.z, achei $($mn.Count)" }

$code = [int]$mc[0].Groups[1].Value
$nome = $mn[0].Groups[1].Value
$p = $nome.Split('.')
$p[-1] = ([int]$p[-1] + 1)
$novoNome = $p -join '.'
$novoCode = $code + 1
Write-Host "  $nome ($code) -> $novoNome ($novoCode)" -ForegroundColor Yellow

$t2 = $t.Replace("versionCode $code", "versionCode $novoCode").Replace("versionName '$nome'", "versionName '$novoNome'")

if ($Simular) {
    $l1 = $t -split "`n"; $l2 = $t2 -split "`n"
    for ($i = 0; $i -lt $l1.Count; $i++) { if ($l1[$i] -ne $l2[$i]) { Write-Host ("  - " + $l1[$i].Trim()) -ForegroundColor Red; Write-Host ("  + " + $l2[$i].Trim()) -ForegroundColor Green } }
    Write-Host "SIMULACAO: nada gravado, nada buildado" -ForegroundColor Yellow
    return
}

$backupGr = "C:\rat\_bak\build.gradle.pre-$novoNome.bak"
Copy-Item $gr $backupGr -Force
[IO.File]::WriteAllText($gr, $t2, $utf8)
$t3 = [IO.File]::ReadAllText($gr)
if ($t3 -notmatch "versionCode $novoCode") { Morre "versionCode nao aplicado" }
if ($t3 -notmatch "versionName '$novoNome'") { Morre "versionName nao aplicado" }
Write-Host "  build.gradle atualizado" -ForegroundColor Green

$st = git status --porcelain
if ($st -match 'ks\.jks')   { Write-Host "  ATENCAO: ks.jks modificado" -ForegroundColor Red }
if ($st -match 'Cfg\.java') { Write-Host "  ATENCAO: Cfg.java modificado" -ForegroundColor Red }

Write-Host ""
Write-Host "=== BUILD ===" -ForegroundColor Cyan
& $gradle assembleRelease --no-daemon
if ($LASTEXITCODE -ne 0) { Morre "build falhou (codigo $LASTEXITCODE)" }
if (-not (Test-Path $apkBuild)) { Morre "APK nao gerado" }

Copy-Item $apkBuild $apkFinal -Force
$h1 = (Get-FileHash $apkBuild -Algorithm SHA256).Hash
$h2 = (Get-FileHash $apkFinal -Algorithm SHA256).Hash
if ($h1 -ne $h2) { Morre "aval.apk difere do APK construido" }
Write-Host "  aval.apk = build atual  sha256 $h1" -ForegroundColor Green

$aapt2 = $null
foreach ($r in @("$env:LOCALAPPDATA\Android\Sdk\build-tools", "$env:ANDROID_HOME\build-tools", "$env:ANDROID_SDK_ROOT\build-tools", "C:\Android\Sdk\build-tools")) {
    if ($r -and (Test-Path $r)) {
        $c = Get-ChildItem $r -Directory -EA SilentlyContinue | Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName "aapt2.exe" } | Where-Object { Test-Path $_ } | Select-Object -First 1
        if ($c) { $aapt2 = $c; break }
    }
}

if ($aapt2) {
    $bad = & $aapt2 dump badging $apkFinal 2>&1
    $vn = ($bad | Select-String "versionName='([^']+)'").Matches.Groups[1].Value
    $vc = ($bad | Select-String "versionCode='(\d+)'").Matches.Groups[1].Value
    if ($vn -ne $novoNome)  { Morre "APK tem versionName '$vn', esperado '$novoNome'" }
    if ("$vc" -ne "$novoCode") { Morre "APK tem versionCode '$vc', esperado '$novoCode'" }
    Write-Host "  badging confere: $vn / $vc" -ForegroundColor Green
} else {
    Write-Host "  aapt2 ausente, validando por zip" -ForegroundColor Yellow
    $py = @"
import sys, zipfile
p, nome = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(p); n = z.namelist()
if "AndroidManifest.xml" not in n: print("SEM_MANIFESTO"); sys.exit(2)
b = z.read("AndroidManifest.xml")
if nome.encode() not in b and nome.encode("utf-16-le") not in b: print("SEM_VERSAO"); sys.exit(3)
a = [x for x in n if x.startswith("META-INF/") and x.upper().endswith((".RSA",".EC",".DSA"))]
if not a: print("SEM_ASSINATURA"); sys.exit(4)
print("OK " + a[0])
"@
    $rv = python -c $py $apkFinal $novoNome 2>&1
    if ($LASTEXITCODE -ne 0) { Morre "validacao do APK: $rv" }
    Write-Host "  $rv" -ForegroundColor Green
}

Write-Host ""
Write-Host "=== GIT ===" -ForegroundColor Cyan
$eap = $ErrorActionPreference
$ErrorActionPreference = "Continue"
git add -A
if ((git diff --cached -- app/build.gradle) | Select-String '^[+-].*applicationId') { Write-Host "  applicationId mudou!" -ForegroundColor Red }
if ((git diff --cached -- app/src/main/java/com/eloeeducacao/Cfg.java) | Select-String 'TOKEN') { Write-Host "  Cfg.TOKEN mudou! aparelhos instalados param" -ForegroundColor Red }

git commit -m "v$novoNome ($novoCode)" 2>&1 | Out-Null
if ($LASTEXITCODE -eq 0) { Write-Host "  commit feito" -ForegroundColor Green } else { Write-Host "  commit vazio/falhou" -ForegroundColor Yellow }
git tag "v$novoNome-$novoCode" 2>$null

if (-not $SemPush) {
    git push 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { Write-Host "  PUSH FALHOU - rode git push manualmente" -ForegroundColor Red }
    else { git push --tags 2>&1 | Out-Null; Write-Host "  push OK" -ForegroundColor Green }
}
$ErrorActionPreference = $eap

Write-Host ""
Write-Host "PUBLICADO v$novoNome ($novoCode)" -ForegroundColor Green
Write-Host "  sha256 aval.apk: $h1"
Write-Host "  reinicie o servidor (servir.ps1) para o VER novo valer" -ForegroundColor Yellow