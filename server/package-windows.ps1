$ErrorActionPreference = "Stop"
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    & .\gradlew.bat :desktop:stagePortable :server:test
    if ($LASTEXITCODE) { throw "Gradle failed" }
    $temp = Join-Path $env:TEMP ("tsumugi-" + [guid]::NewGuid())
    New-Item -ItemType Directory -Path $temp | Out-Null
    $launcher = Join-Path $temp "server.properties"
    @'
main-jar=server.jar
main-class=com.tsumugi.server.MainKt
win-console=true
java-options=-Djava.awt.headless=true
'@ | Set-Content $launcher -Encoding ascii
    jlink --add-modules java.se,jdk.crypto.ec,jdk.unsupported,jdk.charsets,jdk.zipfs,jdk.localedata,jdk.security.auth --strip-debug --no-man-pages --no-header-files --compress=2 --output "$temp/runtime"
    if ($LASTEXITCODE) { throw "jlink failed" }
    jpackage --type app-image --name Tsumugi --dest "$temp/dist" --input desktop/build/portable --main-jar desktop.jar --main-class com.tsumugi.desktop.MainKt --runtime-image "$temp/runtime" --add-launcher "TsumugiServer=$launcher"
    if ($LASTEXITCODE) { throw "jpackage failed" }
    Copy-Item LICENSE,NOTICE.md,DISCLAIMER.md,server/README.md -Destination "$temp/dist/Tsumugi"
    $folder = [IO.Directory]::CreateDirectory("$PWD/build/distributions")
    $zip = Join-Path $folder.FullName ("Tsumugi-Windows-" + (Get-Date -Format yyyyMMdd-HHmmss) + ".zip")
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [IO.Compression.ZipFile]::CreateFromDirectory("$temp/dist/Tsumugi",$zip)
    Write-Output $zip
} finally { Pop-Location }
