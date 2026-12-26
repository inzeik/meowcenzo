# Builds the signed release APKs and prepares them for GitHub.
# Usage (from the project root):  .\release.ps1 -Version 2.0.1
param([Parameter(Mandatory = $true)][string]$Version)
$ErrorActionPreference = "Stop"

.\gradlew.bat assembleRelease

$src = "app\build\outputs\apk\release"
$out = "release\$Version"
New-Item -ItemType Directory -Force $out | Out-Null

$names = @{
    "app-arm64-v8a-release.apk" = "arm64-v8a"
    "app-x86_64-release.apk"    = "x86_64"
    "app-universal-release.apk" = "universal"
}
foreach ($file in $names.Keys) {
    $path = Join-Path $src $file
    if (-not (Test-Path $path)) {
        throw "Missing $path. Check keystore.properties: unsigned builds have '-unsigned' in the name."
    }
    Copy-Item $path "$out\meowcenzo-$Version-$($names[$file]).apk" -Force
}

Get-ChildItem "$out\*.apk" | ForEach-Object {
    "$((Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower())  $($_.Name)"
} | Set-Content "$out\SHA256SUMS.txt"

Write-Host "Done. Files are in $out"
