$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$jdk = Get-ChildItem (Join-Path $PSScriptRoot '.jdk') -Directory | Select-Object -First 1
if (-not $jdk) { Write-Host "sem JDK em .jdk" -ForegroundColor Red; exit 1 }
$env:JAVA_HOME = $jdk.FullName
$env:Path = "$($jdk.FullName)\bin;$env:Path"
& (Join-Path $PSScriptRoot '.gtools\gradle-8.9\bin\gradle.bat') assembleRelease --no-daemon
if ($LASTEXITCODE -ne 0) { Write-Host "BUILD FALHOU" -ForegroundColor Red; exit $LASTEXITCODE }
$apk = Get-ChildItem (Join-Path $PSScriptRoot 'app\build\outputs\apk\release') -Filter *.apk | Select-Object -First 1
Copy-Item $apk.FullName (Join-Path $PSScriptRoot 'aval.apk') -Force
Write-Host ("APK OK: " + $apk.Length + " bytes") -ForegroundColor Green
