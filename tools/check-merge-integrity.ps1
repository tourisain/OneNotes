<#
.SYNOPSIS
    Check that a merge did not silently drop files from the previous phase.

.DESCRIPTION
    The v2.1 review found a Critical regression that no test caught: the stage 2
    fix round (F-1..F-5) was branched off, the next stage was cut from the
    PRE-FIX branch, and the fix round's files (ExportCoordinateSelfCheckTest,
    the 11 paper-template geometry checks, the PNG/SVG export wiring) were never
    merged back. The published 1.0.328 had them; 1.0.330 did not.

    This script is the mechanical gate that would have caught it: every file that
    existed in the baseline snapshot must still exist in the current source.
    A missing file is a silent drop unless it was deleted on purpose and
    recorded in the allow-list file.

.PARAMETER BaselineDir
    A snapshot directory produced by the SDD snapshot.ps1 (contains a 'src' folder).

.PARAMETER CurrentSrc
    The current app\src directory to compare against.

.PARAMETER Label
    Text shown in the output, e.g. the phase name.

.PARAMETER AllowMissingFile
    Optional file listing the files that were deleted ON PURPOSE, one relative
    path per line. Those files are reported separately and do NOT fail the gate.
    Keep this list in the SDD ledger so the next phase knows they are intentional.

.EXAMPLE
    .\check-merge-integrity.ps1 -BaselineDir '..\2026-11-05-onenotes-v2-1-stage4a-text-and-layout\stage4a-before' -Label stage4b
#>
param(
    [Parameter(Mandatory = $true)][string]$BaselineDir,
    [string]$CurrentSrc = "app\src",
    [string]$Label = "merge",
    [string]$AllowMissingFile = ""
)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# 全部用普通数组：这里判定的是发版闸门，必须一眼可读，且不受管道/集合方法的语义影响。
$allowed = @()
if ($AllowMissingFile -and (Test-Path $AllowMissingFile)) {
    $allowed = @(
        [System.IO.File]::ReadAllLines($AllowMissingFile) |
            ForEach-Object { $_.Trim() } |
            Where-Object { $_ -ne '' -and -not $_.StartsWith('#') }
    )
}

$baselineSrc = Join-Path $BaselineDir "src"
if (-not (Test-Path $baselineSrc)) {
    throw "Baseline snapshot not found: $baselineSrc"
}
if (-not (Test-Path $CurrentSrc)) {
    throw "Current source not found: $CurrentSrc"
}

$baselineRoot = (Resolve-Path $baselineSrc).Path
$currentRoot = (Resolve-Path $CurrentSrc).Path

$baselineFiles = @(Get-ChildItem -Path $baselineRoot -Recurse -File | ForEach-Object {
    $_.FullName.Substring($baselineRoot.Length + 1)
})

$missing = @()
foreach ($relative in $baselineFiles) {
    $current = Join-Path $currentRoot $relative
    if (-not (Test-Path -LiteralPath $current)) {
        $missing += $relative
    }
}

# 有意删除的文件单独列出，不算丢失（但必须登记在案）。
$unexpected = @()
$intentional = @()
foreach ($file in $missing) {
    if ($allowed -contains $file) {
        $intentional += $file
    } else {
        $unexpected += $file
    }
}

Write-Host "=== Merge integrity check: $Label ===" -ForegroundColor Cyan
Write-Host "Baseline files : $($baselineFiles.Count)"
Write-Host "Current root   : $currentRoot"

if ($intentional.Count -gt 0) {
    Write-Host ""
    Write-Host "INTENTIONALLY DELETED ($($intentional.Count)) - recorded as intentional:" -ForegroundColor Yellow
    foreach ($file in $intentional) {
        Write-Host "  - $file" -ForegroundColor Yellow
    }
}

if ($unexpected.Count -eq 0) {
    Write-Host ""
    Write-Host "No baseline file was dropped." -ForegroundColor Green
    exit 0
}

Write-Host ""
Write-Host "MISSING FILES ($($unexpected.Count)) - these existed in the baseline but are gone:" -ForegroundColor Red
foreach ($file in $unexpected) {
    Write-Host "  - $file" -ForegroundColor Red
}
Write-Host ""
Write-Host "A missing file is almost always a lost merge, not an intentional deletion." -ForegroundColor Yellow
Write-Host "Restore it from the baseline snapshot, or record it in the allow-list file." -ForegroundColor Yellow
exit 1
