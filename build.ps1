param(
    [string]$Jdk = (Get-ChildItem "$PSScriptRoot/.local/jdk-*" -Directory | Select-Object -First 1 -ExpandProperty FullName),
    [string]$Platform = "$PSScriptRoot/.local/android-35",
    [string]$BuildTools = "$PSScriptRoot/.local/android-15",
    [string]$Ndk = "$PSScriptRoot/.local/android-ndk-r27c",
    [string]$Core = "$PSScriptRoot/.local/scummvm-room-android.so",
    [string]$LibretroHeader = "$PSScriptRoot/.local/libretro.h"
)
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = $Jdk
$env:Path = "$Jdk\bin;$env:Path"
function Run([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program failed ($LASTEXITCODE)" }
}
Push-Location $PSScriptRoot
try {
    New-Item -Force -ItemType Directory out/classes,out/lib/arm64-v8a | Out-Null
    Copy-Item -LiteralPath $LibretroHeader -Destination out/libretro.h
    Copy-Item -LiteralPath $Core -Destination out/lib/arm64-v8a/libscummvm.so
    $android = Join-Path $Platform android.jar
    $clang = Join-Path $Ndk toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android26-clang.cmd
    Run $clang @('-O2', '-Wall', '-shared', '-Iout', 'src/main/cpp/frontend.c', '-ldl', '-llog', '-o', 'out/lib/arm64-v8a/liborganizer.so')
    $sources = @(Get-ChildItem src/main/java -Recurse -Filter '*.java' | ForEach-Object FullName)
    Run "$Jdk/bin/javac.exe" (@('--release','17','-encoding','UTF-8','-classpath',$android,'-d','out/classes') + $sources)
    Run "$Jdk/bin/jar.exe" @('cf', 'out/classes.jar', '-C', 'out/classes', '.')
    Run "$BuildTools/d8.bat" @('--min-api','26','--lib',$android,'--output','out','out/classes.jar')
    $link = @('link','-I',$android,'--manifest','src/main/AndroidManifest.xml','--debug-mode','-o','out/unsigned.apk')
    if (Test-Path src/main/assets) {
        $gameData = Get-ChildItem -LiteralPath src/main/assets -Recurse -File |
            Where-Object { $_.Name -match '^RESOURCE\.(MAP|\d{3})$' -or $_.Name -eq 'Larry.scummvm' }
        if ($gameData) { throw 'Respect the original game files. Keep them outside the APK assets.' }
        $link += @('-A','src/main/assets')
    }
    Run "$BuildTools/aapt2.exe" @('compile','--dir','src/main/res','-o','out/resources.zip')
    $link += @('-R','out/resources.zip')
    Run "$BuildTools/aapt2.exe" $link
    Run "$Jdk/bin/jar.exe" @('uf','out/unsigned.apk','-C','out','classes.dex','-C','out','lib')
    Run "$BuildTools/zipalign.exe" @('-f','-P','16','4','out/unsigned.apk','out/aligned.apk')
    if (!(Test-Path .local/debug.keystore)) {
        Run "$Jdk/bin/keytool.exe" @('-genkeypair','-keystore','.local/debug.keystore','-storepass','android',
           '-alias','androiddebugkey','-keypass','android','-dname','CN=Android Debug','-keyalg','RSA','-keysize','2048','-validity','10000')
    }
    Run "$BuildTools/apksigner.bat" @('sign','--ks','.local/debug.keystore','--ks-pass','pass:android',
        '--out','out/Leisure suit Larry 2 Duo beta 0.1.0.apk','out/aligned.apk')
    Run "$BuildTools/apksigner.bat" @('verify','out/Leisure suit Larry 2 Duo beta 0.1.0.apk')
} finally { Pop-Location }
