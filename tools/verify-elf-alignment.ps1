<#
.SYNOPSIS
    Verify 16 KB ELF alignment of arm64-v8a .so files inside an APK.
#>
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$apk = if ($args[0]) { $args[0] } else { "app\build\outputs\apk\release\app-release.apk" }
$apk = Resolve-Path $apk
$sdkRoot = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "C:\Users\$env:USERNAME\AppData\Local\Android\Sdk" }
$ndkPath = Join-Path $sdkRoot "ndk\29.0.14206865"
$llvmObjdump = Join-Path $ndkPath "toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-objdump.exe"

if (-not (Test-Path $llvmObjdump)) {
    throw "llvm-objdump not found at $llvmObjdump"
}

$scratchRoot = if (Test-Path "D:\") { "D:\tmp-onenotes-elf-check" } else { $env:TEMP }
$extractDir = Join-Path $scratchRoot ("onenotes_elf_check_" + (Get-Random))
New-Item -ItemType Directory -Path $extractDir -Force | Out-Null

try {
    $zipStream = [System.IO.File]::OpenRead($apk)
    $zipArchive = [System.IO.Compression.ZipArchive]::new($zipStream, [System.IO.Compression.ZipArchiveMode]::Read)
    try {
        # Only the arm64-v8a .so files are inspected, so only those are unpacked.
        # The whole APK is ~15 MB of dex/resources; extracting it all was pure waste.
        foreach ($entry in $zipArchive.Entries) {
            if (-not $entry.FullName.EndsWith(".so")) { continue }
            if ($entry.FullName -notlike "*arm64-v8a*") { continue }
            $destPath = Join-Path $extractDir $entry.FullName
            $destDir = Split-Path -Parent $destPath
            if (-not (Test-Path $destDir)) {
                New-Item -ItemType Directory -Path $destDir -Force | Out-Null
            }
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

    $soFiles = Get-ChildItem -Path $extractDir -Recurse -Filter "*.so" | Where-Object { $_.FullName -like "*arm64-v8a*" }
    if (-not $soFiles) {
        Write-Host "No arm64-v8a .so files found." -ForegroundColor Green
        exit 0
    }

    $allAligned = $true
    foreach ($so in $soFiles) {
        $loadLines = & $llvmObjdump -p $so.FullName 2>&1 | Select-String -Pattern "LOAD"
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
