<#
.SYNOPSIS
    Sync the newest section of tools/CHANGELOG.md into the in-app update history.

.DESCRIPTION
    The app shows a "What is new" dialog built from
    app/src/main/java/com/tourisain/onenotes/ui/changelog/UpdateHistory.kt,
    while the release notes live in tools/CHANGELOG.md. Those two used to be
    edited by hand, so the in-app dialog silently fell behind (it stopped at
    1.0.352 while four newer versions had shipped).

    This script rewrites the FIRST UpdateEntry of UpdateHistory.kt from the
    newest CHANGELOG section, so the two can never drift again. It is called
    by tools/release.ps1 before the build.

    The script is deliberately ASCII-only: Windows PowerShell 5.1 reads
    BOM-less .ps1 files as ANSI (GBK on this machine), and any non-ASCII
    character in a comment would corrupt the script.

.PARAMETER Changelog
    Path to the release notes. Defaults to tools/CHANGELOG.md.

.PARAMETER Target
    Path to UpdateHistory.kt.
#>
param(
    [string]$Changelog = (Join-Path $PSScriptRoot 'CHANGELOG.md'),
    [string]$Target = 'C:\Users\35962\Documents\one\app\src\main\java\com\tourisain\onenotes\ui\changelog\UpdateHistory.kt'
)

$ErrorActionPreference = 'Stop'

function Escape-Kotlin([string]$v) {
    return $v.Replace('\', '\\').Replace('"', '\"').Replace('$', '\$')
}

# ---------- read the newest changelog section ----------
$lines = [System.IO.File]::ReadAllLines($Changelog, [System.Text.Encoding]::UTF8)

$headerIndex = -1
for ($i = 0; $i -lt $lines.Count; $i++) {
    if ($lines[$i] -match '^## v(\d+\.\d+\.\d+) \(code (\d+), (\d{4}-\d{2}-\d{2})\)') {
        $headerIndex = $i
        $versionName = $Matches[1]
        $versionCode = $Matches[2]
        $date = $Matches[3]
        break
    }
}
if ($headerIndex -lt 0) { throw "No version header found in $Changelog" }

# section end = next "## v" header
$sectionEnd = $lines.Count
for ($i = $headerIndex + 1; $i -lt $lines.Count; $i++) {
    if ($lines[$i] -match '^## v\d+\.\d+\.\d+ ') { $sectionEnd = $i; break }
}
$section = $lines[($headerIndex + 1)..($sectionEnd - 1)]

function Read-Block([string[]]$rows, [int]$index) {
    # Blocks are taken by position: first is Chinese, second is English. No
    # language headings are spelled out here - this script must stay pure ASCII
    # (Windows PowerShell 5.1 reads BOM-less .ps1 files as ANSI).
    $starts = @()
    for ($i = 0; $i -lt $rows.Count; $i++) {
        if ($rows[$i] -match '^### ') { $starts += $i }
    }
    if ($starts.Count -le $index) { return $null }
    $start = $starts[$index]
    $end = if ($starts.Count -gt $index + 1) { $starts[$index + 1] } else { $rows.Count }
    $title = ''
    $items = New-Object System.Collections.Generic.List[string]
    for ($i = $start + 1; $i -lt $end; $i++) {
        $line = $rows[$i]
        if ($title -eq '' -and $line -match '^\*\*(.+)\*\*$') { $title = $Matches[1]; continue }
        if ($line -match '^-\s+(.+)$') { $items.Add($Matches[1]) }
    }
    if ($title -eq '') { return $null }
    return @{ Title = $title; Items = $items }
}

$zh = Read-Block $section 0
$en = Read-Block $section 1
if ($null -eq $zh -or $null -eq $en) { throw "Could not read both language blocks from $Changelog" }

# ---------- build the kotlin entry ----------
$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine('        UpdateEntry(')
[void]$sb.AppendLine("            versionName = `"$versionName`",")
[void]$sb.AppendLine("            versionCode = $versionCode,")
[void]$sb.AppendLine("            date = `"$date`",")
[void]$sb.AppendLine("            zhTitle = `"$(Escape-Kotlin $zh.Title)`",")
[void]$sb.AppendLine("            enTitle = `"$(Escape-Kotlin $en.Title)`",")
[void]$sb.AppendLine('            zhItems = listOf(')
foreach ($item in $zh.Items) { [void]$sb.AppendLine("                `"$(Escape-Kotlin $item)`",") }
[void]$sb.AppendLine('            ),')
[void]$sb.AppendLine('            enItems = listOf(')
foreach ($item in $en.Items) { [void]$sb.AppendLine("                `"$(Escape-Kotlin $item)`",") }
[void]$sb.AppendLine('            ),')
[void]$sb.AppendLine('        ),')
$entry = $sb.ToString().TrimEnd("`r", "`n")

# ---------- replace the first UpdateEntry in the target ----------
$text = [System.IO.File]::ReadAllText($Target, [System.Text.Encoding]::UTF8)
$marker = '    val entries: List<UpdateEntry> = listOf('
$markerIndex = $text.IndexOf($marker)
if ($markerIndex -lt 0) { throw "entries list not found in $Target" }
$entryStart = $text.IndexOf('        UpdateEntry(', $markerIndex)
if ($entryStart -lt 0) { throw "first UpdateEntry not found in $Target" }
$entryEndMarker = "`n        ),"
$entryEnd = $text.IndexOf($entryEndMarker, $entryStart)
if ($entryEnd -lt 0) { throw "end of first UpdateEntry not found in $Target" }
$entryEnd = $entryEnd + $entryEndMarker.Length

$newText = $text.Substring(0, $entryStart) + $entry + $text.Substring($entryEnd)
[System.IO.File]::WriteAllText($Target, $newText, (New-Object System.Text.UTF8Encoding($false)))

Write-Host "Synced in-app update history with $versionName ($versionCode): $($zh.Title)"
