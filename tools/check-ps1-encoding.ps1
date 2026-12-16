<#
.SYNOPSIS
    Guard against PowerShell script files that PowerShell 5.1 will mis-decode.

.DESCRIPTION
    Windows PowerShell 5.1 reads a .ps1 file that has no UTF-8 BOM using the
    system ANSI code page. On a zh-CN machine that code page is GB2312 (cp936).

    A UTF-8 file containing CJK comments is then decoded as GB2312, and the
    GB2312 decoder can consume the trailing LF as the second byte of a
    double-byte character. The line break disappears, so the next line is
    swallowed by the preceding comment. This happened for real in this repo:

        tools/check-merge-integrity.ps1
        tools/verify-room-migration.ps1

    In check-merge-integrity.ps1 the lines "$allowed = @()" and
    "$unexpected = @()" were absorbed into a comment, so "$unexpected" stayed
    null and "$null += $file" became string concatenation. The gate reported
    "MISSING FILES (1)" with every path glued together instead of listing them
    one per line. Silent, and only visible when more than one file was missing.

    Rule enforced here: any .ps1 file containing non-ASCII bytes MUST carry a
    UTF-8 BOM. ASCII-only files are safe with or without a BOM.

    NOTE: keep this file itself ASCII-only, so it can always be read correctly.

.PARAMETER RepoRoot
    Repository root to scan. Defaults to the parent of this script's folder.

.EXAMPLE
    .\check-ps1-encoding.ps1
#>
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot)
)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$offenders = @()
$scanned = 0

$files = Get-ChildItem -Path $RepoRoot -Recurse -Include *.ps1 -File |
    Where-Object {
        $_.FullName -notlike '*\build\*' -and
        $_.FullName -notlike '*\.gradle\*' -and
        $_.FullName -notlike '*\node_modules\*'
    }

foreach ($file in $files) {
    $scanned++
    $bytes = [System.IO.File]::ReadAllBytes($file.FullName)
    if ($bytes.Length -eq 0) { continue }

    $hasBom = ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF)
    $nonAscii = 0
    foreach ($b in $bytes) { if ($b -gt 127) { $nonAscii++ } }

    if ($nonAscii -gt 0 -and -not $hasBom) {
        $offenders += $file.FullName.Substring($RepoRoot.Length + 1)
    }
}

Write-Host "=== PowerShell script encoding check ===" -ForegroundColor Cyan
Write-Host "Scanned .ps1 files: $scanned"

if ($offenders.Count -eq 0) {
    Write-Host "All .ps1 files with non-ASCII content carry a UTF-8 BOM. OK." -ForegroundColor Green
    exit 0
}

Write-Host ""
Write-Host ("MISSING UTF-8 BOM ({0}) - PowerShell 5.1 will read these as ANSI/GB2312 and may silently drop code:" -f $offenders.Count) -ForegroundColor Red
foreach ($offender in $offenders) {
    Write-Host "  - $offender" -ForegroundColor Red
}
Write-Host ""
Write-Host "Fix: rewrite the file as UTF-8 with BOM (keeps the content byte-identical)." -ForegroundColor Yellow
exit 1
