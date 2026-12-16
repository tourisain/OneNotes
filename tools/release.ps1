<#
.SYNOPSIS
    OneNotes release build script.
.DESCRIPTION
    Builds release APK/AAB, verifies 16 KB page-size alignment, copies artifacts
    to tools/ with the required naming convention and prints SHA-256 checksums.
    The script treats Gradle exit code 1 as a warning when the actual build
    artifacts are present, because the TRAE sandbox sometimes kills the Kotlin
    daemon after successful compilation.
#>

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$null = & chcp 65001
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$repoRoot = Split-Path -Parent $PSScriptRoot
$appDir = Join-Path $repoRoot "app"
$toolsDir = $PSScriptRoot
$buildApk = Join-Path $appDir "build\outputs\apk\release\app-release.apk"
$buildAab = Join-Path $appDir "build\outputs\bundle\release\app-release.aab"

# ---------------------------------------------------------------------------
# Discover Android SDK / NDK / build-tools
# ---------------------------------------------------------------------------
$sdkRoot = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "C:\Users\$env:USERNAME\AppData\Local\Android\Sdk" }
if (-not (Test-Path $sdkRoot)) {
    throw "Android SDK not found at $sdkRoot. Set ANDROID_SDK_ROOT or ANDROID_HOME."
}

$ndkDirs = Get-ChildItem -Path (Join-Path $sdkRoot "ndk") -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending
$ndkPath = if ($ndkDirs) { $ndkDirs[0].FullName } else { $null }
$buildToolsDirs = Get-ChildItem -Path (Join-Path $sdkRoot "build-tools") -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending
$buildToolsPath = if ($buildToolsDirs) { $buildToolsDirs[0].FullName } else { $null }

$zipalign = if ($buildToolsPath) { Join-Path $buildToolsPath "zipalign.exe" } else { $null }
$bundletoolJar = Get-ChildItem -Path (Join-Path $sdkRoot "cmdline-tools") -Recurse -Filter "bundletool.jar" -ErrorAction SilentlyContinue | Select-Object -First 1

# ---------------------------------------------------------------------------
# Read version from app/build.gradle.kts
# ---------------------------------------------------------------------------
$gradleContent = Get-Content -Raw -Path (Join-Path $appDir "build.gradle.kts")
$versionName = [regex]::Match($gradleContent, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$versionCode = [regex]::Match($gradleContent, 'versionCode\s*=\s*(\d+)').Groups[1].Value
if (-not $versionName -or -not $versionCode) {
    throw "Could not read versionName/versionCode from app/build.gradle.kts"
}

Write-Host "============================================" -ForegroundColor Cyan
Write-Host "OneNotes Release Build" -ForegroundColor Cyan
Write-Host "Version: $versionName ($versionCode)" -ForegroundColor Cyan
Write-Host "SDK:     $sdkRoot" -ForegroundColor Cyan
Write-Host "NDK:     $ndkPath" -ForegroundColor Cyan
Write-Host "Build-tools: $buildToolsPath" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan

# ---------------------------------------------------------------------------
# Pre-flight: PowerShell script encoding
# ---------------------------------------------------------------------------
# Windows PowerShell 5.1 reads BOM-less .ps1 files using the system ANSI code
# page (GB2312 on this machine). A UTF-8 script with CJK comments then loses
# line breaks and silently comments out code, which can corrupt build tooling
# without any error. Fail before building instead of shipping a bad artifact.
$encodingGuard = Join-Path $toolsDir "check-ps1-encoding.ps1"
if (Test-Path $encodingGuard) {
    Write-Host "`n[0/5] Checking PowerShell script encoding..." -ForegroundColor Yellow
    & $encodingGuard -RepoRoot $repoRoot
    if ($LASTEXITCODE -ne 0) {
        throw "PowerShell script encoding check failed. Fix the files listed above before releasing."
    }
}

# ---------------------------------------------------------------------------
# Pre-flight: launcher icon resources
# ---------------------------------------------------------------------------
# An <adaptive-icon> under res/drawable*/ shadows the same-named vector on
# API 26+ and made 1.0.370 crash on launch. Fail before building.
$iconGuard = Join-Path $toolsDir "check-launcher-icon.ps1"
if (Test-Path $iconGuard) {
    Write-Host "`n[0.25/5] Checking launcher icon resources..." -ForegroundColor Yellow
    & $iconGuard -RepoRoot $repoRoot
    if ($LASTEXITCODE -ne 0) {
        throw "Launcher icon resource check failed. Fix the files listed above before releasing."
    }
}

# ---------------------------------------------------------------------------
# Sync the in-app "What is new" dialog with the release notes
# ---------------------------------------------------------------------------
Write-Host "`n[0.5/5] Syncing in-app update history..." -ForegroundColor Yellow
$syncScript = Join-Path $toolsDir "sync-update-history.ps1"
if (Test-Path $syncScript) {
    & $syncScript
}
else {
    Write-Warning "sync-update-history.ps1 not found; in-app update history left as is."
}

# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------
Push-Location $repoRoot
try {
    Write-Host "`n[1/5] Cleaning previous build outputs..." -ForegroundColor Yellow
    # Windows PowerShell 5.1 turns native stderr into error records, and
    # $ErrorActionPreference = "Stop" makes the first one a terminating error.
    # Relax the preference around the Gradle calls and merge stderr into stdout.
    $ErrorActionPreference = "Continue"
    & .\gradlew :app:clean --no-daemon 2>&1 | ForEach-Object { Write-Host $_ }

    Write-Host "`n[2/5] Building release APK and AAB..." -ForegroundColor Yellow
    $gradleArgs = @(":app:assembleRelease", ":app:bundleRelease", "--no-daemon")
    & .\gradlew $gradleArgs 2>&1 | ForEach-Object { Write-Host $_ }
    $gradleExit = $LASTEXITCODE
    $ErrorActionPreference = "Stop"

    if ($gradleExit -ne 0 -and -not (Test-Path $buildApk) -and -not (Test-Path $buildAab)) {
        throw "Gradle build failed and no artifacts were produced (exit code $gradleExit)."
    }
    if ($gradleExit -ne 0) {
        Write-Warning "Gradle returned exit code $gradleExit, but artifacts exist. Continuing with verification (TRAE Kotlin daemon issue)."
    }
}
finally {
    Pop-Location
}

if (-not (Test-Path $buildApk) -or -not (Test-Path $buildAab)) {
    throw "Required artifacts missing after build."
}

# ---------------------------------------------------------------------------
# 16 KB APK alignment check (zipalign)
# ---------------------------------------------------------------------------
Write-Host "`n[3/5] Verifying 16 KB ZIP alignment for APK..." -ForegroundColor Yellow
if ($zipalign -and (Test-Path $zipalign)) {
    $zipalignOutput = & $zipalign -c -P 16 -v 4 $buildApk 2>&1
    $zipalignOk = $zipalignOutput -match "Verification successful|Verification succesful"
    if (-not $zipalignOk) {
        throw "APK 16 KB alignment verification failed.`n$($zipalignOutput -join "`n")"
    }
    Write-Host "APK 16 KB ZIP alignment: OK" -ForegroundColor Green
}
else {
    Write-Warning "zipalign not found; skipping APK 16 KB ZIP alignment check."
}

# ---------------------------------------------------------------------------
# 16 KB ELF alignment check (.so LOAD segments)
# ---------------------------------------------------------------------------
Write-Host "`n[4/5] Verifying 16 KB ELF alignment for native libraries..." -ForegroundColor Yellow
$llvmObjdump = if ($ndkPath) {
    Join-Path $ndkPath "toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-objdump.exe"
} else { $null }

if ($llvmObjdump -and (Test-Path $llvmObjdump)) {
    $extractDir = Join-Path $env:TEMP "onenotes_release_so_check_$(Get-Random)"
    New-Item -ItemType Directory -Path $extractDir -Force | Out-Null
    try {
        $zipCopy = Join-Path $env:TEMP "onenotes_release_apk_check_$(Get-Random).zip"
        Copy-Item -LiteralPath $buildApk -Destination $zipCopy -Force
        try {
            $zipStream = [System.IO.File]::OpenRead($zipCopy)
            $zipArchive = [System.IO.Compression.ZipArchive]::new($zipStream, [System.IO.Compression.ZipArchiveMode]::Read)
            try {
                foreach ($entry in $zipArchive.Entries) {
                    $destPath = Join-Path $extractDir $entry.FullName
                    $destDir = Split-Path -Parent $destPath
                    if (-not (Test-Path $destDir)) {
                        New-Item -ItemType Directory -Path $destDir -Force | Out-Null
                    }
                    if ($destPath.EndsWith('\') -or $destPath.EndsWith('/')) { continue }
                    try {
                        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destPath, $true)
                    }
                    catch {
                        Write-Warning "Failed to extract $($entry.FullName): $_"
                    }
                }
            }
            finally {
                $zipArchive.Dispose()
                $zipStream.Dispose()
            }
        }
        finally {
            Remove-Item -LiteralPath $zipCopy -Force -ErrorAction SilentlyContinue
        }
        $soFiles = Get-ChildItem -Path $extractDir -Recurse -Filter "*.so" | Where-Object { $_.FullName -like "*arm64-v8a*" }
        if (-not $soFiles) {
            Write-Host "No arm64-v8a .so files found (app may not contain native libraries)." -ForegroundColor Green
        }
        $allAligned = $true
        foreach ($so in $soFiles) {
            $loadLines = & $llvmObjdump -p $so.FullName 2>&1 | Select-String -Pattern "LOAD"
            $minAlign = 0x4000 # 16 KB
            $soAligned = $true
            foreach ($line in $loadLines) {
                if ($line -match "align\s+2\*\*(\d+)") {
                    $exp = [int]$matches[1]
                    if ($exp -lt 14) {
                        $soAligned = $false
                        break
                    }
                }
            }
            $status = if ($soAligned) { "OK" } else { "UNALIGNED" }
            Write-Output "  $($so.Name): $status"
            if (-not $soAligned) { $allAligned = $false }
        }
        if (-not $allAligned) {
            throw "Some native libraries are not 16 KB ELF aligned."
        }
        Write-Output "Native libraries 16 KB ELF alignment: OK"
    }
    finally {
        Remove-Item -Recurse -Force $extractDir -ErrorAction SilentlyContinue
    }
}
else {
    Write-Warning "llvm-objdump not found; skipping .so ELF alignment check."
}

# ---------------------------------------------------------------------------
# AAB bundle alignment check
# ---------------------------------------------------------------------------
if ($bundletoolJar -and (Test-Path $bundletoolJar.FullName)) {
    Write-Host "`n[4.5/5] Verifying AAB alignment configuration..." -ForegroundColor Yellow
    $bundleConfig = & java -jar $bundletoolJar.FullName dump config --bundle=$buildAab 2>&1
    $alignmentLine = $bundleConfig | Select-String -Pattern "alignment"
    Write-Host "  AAB config: $alignmentLine" -ForegroundColor Gray
}

# ---------------------------------------------------------------------------
# Copy artifacts with naming convention
# ---------------------------------------------------------------------------
Write-Host "`n[5/5] Copying release artifacts to tools/ ..." -ForegroundColor Yellow
$apkName = "OneNotes-${versionName}-${versionCode}-release.apk"
$aabName = "OneNotes-${versionName}-${versionCode}-release.aab"
$destApk = Join-Path $toolsDir $apkName
$destAab = Join-Path $toolsDir $aabName

Copy-Item -LiteralPath $buildApk -Destination $destApk -Force
Copy-Item -LiteralPath $buildAab -Destination $destAab -Force

# ---------------------------------------------------------------------------
# Checksums
# ---------------------------------------------------------------------------
$apkSha = (Get-FileHash -Algorithm SHA256 -Path $destApk).Hash
$aabSha = (Get-FileHash -Algorithm SHA256 -Path $destAab).Hash

# ---------------------------------------------------------------------------
# Summary
# ---------------------------------------------------------------------------
Write-Host "`n============================================" -ForegroundColor Cyan
Write-Host "Release artifacts ready" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host "APK: $apkName"
Write-Host "     Size: $([math]::Round((Get-Item $destApk).Length / 1MB, 2)) MB"
Write-Host "     SHA-256: $apkSha"
Write-Host "AAB: $aabName"
Write-Host "     Size: $([math]::Round((Get-Item $destAab).Length / 1MB, 2)) MB"
Write-Host "     SHA-256: $aabSha"
Write-Host "============================================" -ForegroundColor Cyan
