# Builds the Windows installer ON a Windows PC, by the same steps as tools/installer/build-windows.sh
# does on the Mac: the same Gradle tasks, the same Corretto release, the same module list, the same
# brand_exe.py, the same Noteelus.cfg, the same noteelus.nsi. Written by the Windows agent on
# 12 November as a stopgap while the Mac's installer had not reached the PC. It is NOT the Mac's
# build: the file it makes has its own name and its own hash.
#
#   powershell -ExecutionPolicy Bypass -File tools\installer\build-on-windows.ps1 -Python <python.exe> [-Out <installer.exe>] [-SkipGradle]
#
# It needs, in tools\installer\cache (git-ignored):
#   jdk21.0.6_7\          Amazon Corretto 21.0.6.7.1 for Windows x64, unzipped
#                         (SHA-256 of the zip: d67abba221a54dbc29df3c0383bfaf0b8fc7128bf4f0e9898d42fc79610a098d)
#   nsis\nsis-3.13\       NSIS 3.13, the portable zip, unzipped
# and a Python 3 (brand_exe.py only uses the standard library).
#
# No Android .apk is built here: its debug key would not be the Mac's, which is the one Google and
# the owner's phone know. The app then carries no .apk and its guide says so.
param(
    [string]$Out,
    [string]$Python = "python",
    [switch]$SkipGradle
)
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..\..')
$root = (Get-Location).Path

function Check-Exit([string]$what) {
    if ($LASTEXITCODE -ne 0) { throw "$what failed with exit code $LASTEXITCODE" }
}

$version = [regex]::Match((Get-Content composeApp\build.gradle.kts -Raw), 'packageVersion = "(.*?)"').Groups[1].Value
if (-not $version) { throw "No packageVersion found in composeApp\build.gradle.kts" }
if (-not $Out) { $Out = "dist\Noteelus-$version-windows-built-on-windows.exe" }

$cache = Join-Path $root 'tools\installer\cache'
$jdk = Join-Path $cache 'jdk21.0.6_7'
$makensis = Join-Path $cache 'nsis\nsis-3.13\makensis.exe'
$image = Join-Path $root 'composeApp\build\windows\Noteelus'

if (-not (Select-String -Path (Join-Path $jdk 'release') -Pattern 'Corretto-21.0.6.7.1' -Quiet)) {
    throw "Corretto 21.0.6.7.1 for Windows is needed in $jdk"
}
if (-not (Test-Path $makensis)) { throw "NSIS is needed: $makensis" }

if (-not $SkipGradle) {
    $env:JAVA_HOME = $jdk
    & .\gradlew.bat :composeApp:windowsAppJars :composeApp:windowsSkikoNatives --console=plain
    Check-Exit 'Gradle'
}

# Only whether the Google client secret is there is said, never the secret
$secretSource = 'composeApp\build\generated\driveSecret\kotlin\com\melanoxy\noteelus\data\drive\DriveBuildSecret.kt'
if (-not (Test-Path $secretSource)) { throw "The build wrote no $secretSource : whether Drive is set up cannot be told" }
if (Select-String -Path $secretSource -SimpleMatch 'GOOGLE_DESKTOP_CLIENT_SECRET = ""' -Quiet) {
    Write-Output 'Building without Drive: no Google client secret reached this build'
} else {
    Write-Output 'Drive: the client secret is in this build'
}

if (Test-Path $image) { Remove-Item -Recurse -Force $image }
New-Item -ItemType Directory -Force (Join-Path $image 'app\resources') | Out-Null
Copy-Item composeApp\build\windows\jars\*.jar (Join-Path $image 'app')
# The drawing library sits next to the jars, as in Compose's own packaging on Windows
Copy-Item composeApp\build\windows\natives\* (Join-Path $image 'app')
$apk = 'androidApp\build\outputs\apk\release\androidApp-release.apk'
if (Test-Path $apk) {
    New-Item -ItemType Directory -Force (Join-Path $image 'app\resources\install') | Out-Null
    Copy-Item $apk (Join-Path $image 'app\resources\install\Noteelus.apk.bin')
}

# The native libraries of other systems are taken out of the jars that carry one for each
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
function Remove-JarEntries([string]$jar, [string]$pattern) {
    $zip = [System.IO.Compression.ZipFile]::Open($jar, [System.IO.Compression.ZipArchiveMode]::Update)
    try {
        $gone = @($zip.Entries | Where-Object { $_.FullName -match $pattern })
        foreach ($entry in $gone) { $entry.Delete() }
        Write-Output ("{0}: {1} entries of other systems removed" -f (Split-Path $jar -Leaf), $gone.Count)
    } finally { $zip.Dispose() }
}
Get-ChildItem (Join-Path $image 'app') -Filter 'jna-5*.jar' | ForEach-Object {
    Remove-JarEntries $_.FullName '^com/sun/jna/(aix-|darwin-|linux-|sunos-|.*bsd-|win32-x86/|win32-aarch64/)'
}
Get-ChildItem (Join-Path $image 'app') -Filter 'sqlite-bundled-jvm-*.jar' | ForEach-Object {
    Remove-JarEntries $_.FullName '^natives/(linux_|osx_)'
}
Get-ChildItem (Join-Path $image 'app') -Filter 'zstd-jni-*.jar' | ForEach-Object {
    Remove-JarEntries $_.FullName '^(aix/|darwin/|freebsd/|linux/|win/x86/|win/aarch64/)'
}

# The runtime: the modules of runtime-modules.txt, and jdk.crypto.mscapi, which only exists on Windows
$modules = (@(Get-Content tools\installer\runtime-modules.txt | Where-Object { $_ -and -not $_.StartsWith('#') }) + 'jdk.crypto.mscapi') -join ','
& (Join-Path $jdk 'bin\jlink.exe') --module-path (Join-Path $jdk 'jmods') --add-modules $modules `
    --strip-debug --no-man-pages --no-header-files --output (Join-Path $image 'runtime')
Check-Exit 'jlink'

# The launcher jpackage itself uses, given the app's icon and name by the Mac's own script
$jpackage = Join-Path $cache 'jpackage'
if (Test-Path $jpackage) { Remove-Item -Recurse -Force $jpackage }
& (Join-Path $jdk 'bin\jmod.exe') extract --dir $jpackage (Join-Path $jdk 'jmods\jdk.jpackage.jmod')
Check-Exit 'jmod extract'
& $Python -I tools\installer\brand_exe.py `
    (Join-Path $jpackage 'classes\jdk\jpackage\internal\resources\jpackageapplauncherw.exe') `
    composeApp\icons\noteelus.ico (Join-Path $image 'Noteelus.exe') Noteelus $version
Check-Exit 'brand_exe.py'
Copy-Item composeApp\icons\noteelus.ico (Join-Path $image 'Noteelus.ico')

# app\Noteelus.cfg, line for line as build-windows.sh writes it (CRLF, no byte order mark)
$jars = @(Get-ChildItem (Join-Path $image 'app') -Filter '*.jar' | ForEach-Object { $_.Name })
[Array]::Sort($jars, [StringComparer]::Ordinal)
$mainJar = @($jars | Where-Object { $_ -like 'composeApp-desktop*.jar' })[0]
if (-not $mainJar) { throw 'No composeApp-desktop*.jar among the jars' }
$cfg = @('[Application]', ('app.classpath=$APPDIR\' + $mainJar))
foreach ($jar in $jars) { if ($jar -ne $mainJar) { $cfg += ('app.classpath=$APPDIR\' + $jar) } }
$cfg += 'app.mainclass=com.melanoxy.noteelus.MainKt'
$cfg += ''
$cfg += '[JavaOptions]'
$cfg += "java-options=-Djpackage.app-version=$version"
$cfg += 'java-options=-Dcompose.application.resources.dir=$APPDIR\resources'
$cfg += 'java-options=-Dcompose.application.configure.swing.globals=true'
$cfg += 'java-options=-Dskiko.library.path=$APPDIR'
# Keep AWT/Swing off legacy Direct3D 9 so it does not contend with Skiko on Windows GPUs
$cfg += 'java-options=-Dsun.java2d.d3d=false'
# Larger Skia Ganesh GPU cache for HiDPI (4K/5K/6K) displays
$cfg += 'java-options=-Dskiko.gpu.resourceCacheLimit=256m'
# As the Mac's (composeApp/build.gradle.kts): Skiko's System.gc() every 30 s, concurrent
$cfg += 'java-options=-XX:+ExplicitGCInvokesConcurrent'
[System.IO.File]::WriteAllText((Join-Path $image 'app\Noteelus.cfg'), (($cfg -join "`r`n") + "`r`n"), (New-Object System.Text.UTF8Encoding($false)))

$outAbs = [System.IO.Path]::GetFullPath((Join-Path $root $Out))
New-Item -ItemType Directory -Force (Split-Path $outAbs) | Out-Null
# On Windows makensis reads a script without a byte order mark in the system's code page:
# noteelus.nsi is UTF-8, and its French texts need /INPUTCHARSET UTF8
& $makensis /V2 /INPUTCHARSET UTF8 "/DAPPDIR=$image" "/DVERSION=$version" "/DOUTFILE=$outAbs" tools\installer\noteelus.nsi
Check-Exit 'makensis'

$file = Get-Item $outAbs
Write-Output ("{0}  {1} bytes  SHA-256 {2}" -f $file.FullName, $file.Length, (Get-FileHash $outAbs -Algorithm SHA256).Hash.ToLower())
