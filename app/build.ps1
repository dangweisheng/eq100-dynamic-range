<#
.SYNOPSIS
Build YunduoOverlay.apk from this folder.

.DESCRIPTION
Portable Windows PowerShell build script. Requires:
  - JDK 17+ (javac/keytool)
  - Android SDK build-tools (aapt2, d8, zipalign, apksigner)
  - An Android platform android.jar (the project targets API 28; the car classes
    are accessed through reflection, so no android.car stubs are needed at build time)
  - Python 3 only for the tiny "append classes.dex" zip step

Pass paths explicitly, or set JAVA_HOME / ANDROID_HOME / PYTHON.
The script generates a local keystore (dev-release.jks) if -Keystore does not exist;
that keystore and the default password are for local builds only and MUST NOT be
committed to a public repository.
#>
param(
    [string]$Jdk = $env:JAVA_HOME,
    [string]$BuildTools = $env:ANDROID_BUILD_TOOLS,
    [string]$AndroidJar = $env:ANDROID_JAR,
    [string]$Python = $(if ($env:PYTHON) { $env:PYTHON } else { "python" }),
    [string]$Keystore = $(Join-Path $PSScriptRoot "dev-release.jks"),
    [string]$KeyAlias = "yunduo",
    [string]$KeyPass = $(if ($env:YUNDUO_KS_PASS) { $env:YUNDUO_KS_PASS } else { "yunduo-local-dev" }),
    [string]$OutApk = $(Join-Path $PSScriptRoot "YunduoOverlay.apk")
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot

if (-not $Jdk -and $env:JAVA_HOME) { $Jdk = $env:JAVA_HOME }
if (-not $BuildTools -and $env:ANDROID_HOME) {
    $cand = Get-ChildItem (Join-Path $env:ANDROID_HOME "build-tools") -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($cand) { $BuildTools = $cand.FullName }
}
if (-not $AndroidJar -and $env:ANDROID_HOME) {
    $cand = Get-ChildItem (Join-Path $env:ANDROID_HOME "platforms") -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($cand) {
        $jar = Join-Path $cand.FullName "android.jar"
        if (Test-Path $jar) { $AndroidJar = $jar }
    }
}

if (-not $Jdk -or -not (Test-Path (Join-Path $Jdk "bin\javac.exe"))) {
    throw "JDK not found. Pass -Jdk <path> or set JAVA_HOME (needs javac/keytool)."
}
if (-not $BuildTools -or -not (Test-Path (Join-Path $BuildTools "aapt2.exe"))) {
    throw "Android build-tools not found. Pass -BuildTools <path> or set ANDROID_HOME."
}
if (-not $AndroidJar -or -not (Test-Path $AndroidJar)) {
    throw "android.jar not found. Pass -AndroidJar <path>."
}
if (-not (Get-Command $Python -ErrorAction SilentlyContinue)) {
    throw "Python not found. Pass -Python <path> or set PYTHON."
}

$build = Join-Path $root "build"
$gen = Join-Path $build "gen"
$classes = Join-Path $build "classes"
$dexDir = Join-Path $build "dex"
$sdk = Join-Path (Split-Path -Parent (Split-Path -Parent $BuildTools)) "platforms"
if (Test-Path $build) { Remove-Item $build -Recurse -Force }
New-Item -ItemType Directory -Force -Path $build, $gen, $classes, $dexDir | Out-Null

$env:JAVA_HOME = $Jdk
$env:Path = "$Jdk\bin;$BuildTools;" + $env:Path

Write-Output "[1/6] aapt2 link"
& "$BuildTools\aapt2.exe" link -o "$build\base.apk" -I $AndroidJar `
    --manifest "$root\AndroidManifest.xml" `
    -A "$root\assets" `
    --min-sdk-version 28 --target-sdk-version 28 `
    --java $gen
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Output "[2/6] javac"
$files = Get-ChildItem (Join-Path $root "src"), $gen -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$listFile = Join-Path $build "sources.txt"
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllLines($listFile, $files, $utf8NoBom)
& "$Jdk\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -Xlint:-options `
    -bootclasspath $AndroidJar -classpath $AndroidJar -d $classes "@$listFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Output "[3/6] d8"
$classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& "$BuildTools\d8.bat" --min-api 28 --lib $AndroidJar --output $dexDir $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Output "[4/6] add classes.dex"
$addDex = @'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
'@
$addDexFile = Join-Path $build "add_dex.py"
[System.IO.File]::WriteAllText($addDexFile, $addDex, $utf8NoBom)
& $Python $addDexFile "$build\base.apk" "$dexDir\classes.dex"
if ($LASTEXITCODE -ne 0) { throw "add dex failed" }

Write-Output "[5/6] zipalign"
& "$BuildTools\zipalign.exe" -f -p 4 "$build\base.apk" "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

if (-not (Test-Path $Keystore)) {
    Write-Output "[6/6] generating local keystore: $Keystore"
    & "$Jdk\bin\keytool.exe" -genkeypair -keystore $Keystore -alias $KeyAlias -keyalg RSA -keysize 2048 `
        -validity 10000 -storepass $KeyPass -keypass $KeyPass `
        -dname "CN=Yunduo Overlay Local Build, OU=DIY, O=Local, C=CN"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

Write-Output "[6/6] apksigner"
& "$BuildTools\apksigner.bat" sign --ks $Keystore --ks-key-alias $KeyAlias `
    --ks-pass "pass:$KeyPass" --key-pass "pass:$KeyPass" `
    --out $OutApk "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

& "$BuildTools\apksigner.bat" verify --verbose $OutApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }
Write-Output "BUILT: $OutApk"
