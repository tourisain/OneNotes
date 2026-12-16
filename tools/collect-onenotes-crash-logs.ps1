param(
    [string]$PackageName = "com.tourisain.onenotes",
    [string]$AdbPath = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path -LiteralPath $AdbPath)) {
    throw "adb was not found at $AdbPath"
}

$deviceLines = & $AdbPath devices -l | Where-Object { $_ -match "\sdevice\s" }
if (-not $deviceLines) {
    throw "No Android device is connected. Connect the phone with USB debugging enabled, then run this script again."
}

$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$outDir = Join-Path $PSScriptRoot "crash-logs\$stamp"
New-Item -ItemType Directory -Path $outDir -Force | Out-Null

& $AdbPath logcat -d -t 4000 > (Join-Path $outDir "logcat-last-4000.txt")
& $AdbPath logcat -d AndroidRuntime:E OneNotesCrash:E OneNotes:D '*:S' > (Join-Path $outDir "logcat-onenotes.txt")

$remoteDir = "/sdcard/Android/data/$PackageName/files/OneNotesLog"
$remoteList = & $AdbPath shell "ls '$remoteDir' 2>/dev/null"
if ($remoteList) {
    & $AdbPath pull $remoteDir $outDir | Out-Null
}

$summary = @(
    "OneNotes crash log capture",
    "Time: $(Get-Date -Format o)",
    "Package: $PackageName",
    "Output: $outDir",
    "",
    "Files:",
    (Get-ChildItem -Path $outDir -Recurse -File | ForEach-Object { $_.FullName })
)
$summary -join [Environment]::NewLine | Set-Content -Path (Join-Path $outDir "summary.txt") -Encoding UTF8

Write-Host "Crash logs saved to $outDir"
