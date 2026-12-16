<#
.SYNOPSIS
    Guards the launcher icon resources against the bug shipped in 1.0.370.
.DESCRIPTION
    An <adaptive-icon> XML stored under res/drawable*/ shadows the same-named
    plain <vector> on API 26+, because "anydpi" outranks the default density
    bucket. Compose's painterResource() accepts only VectorDrawable or raster
    assets, so the splash screen threw
    "Only VectorDrawables and rasterized asset types are supported" and the app
    died on launch.

    Rules enforced:
      1. No <adaptive-icon> may live under res/drawable*/ - adaptive icons
         belong under res/mipmap*/ and are referenced from the manifest.
      2. The manifest launcher icon must reference a @mipmap/ resource.
      3. Every drawable loaded through painterResource() must resolve to a
         plain <vector> in every configuration that ships it.
#>
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$resRoot = Join-Path $RepoRoot "app\src\main\res"
$srcRoot = Join-Path $RepoRoot "app\src\main\java"
$manifestPath = Join-Path $RepoRoot "app\src\main\AndroidManifest.xml"
$problems = New-Object System.Collections.ArrayList

function Test-AdaptiveIcon([string]$path) {
    $head = (Get-Content -LiteralPath $path -TotalCount 4) -join " "
    return ($head -match "<adaptive-icon")
}

# Rule 1: adaptive icons must not live under res/drawable*/
if (Test-Path $resRoot) {
    Get-ChildItem -Path $resRoot -Recurse -Filter "*.xml" -ErrorAction SilentlyContinue |
        Where-Object { $_.Directory.Name -like "drawable*" } |
        ForEach-Object {
            if (Test-AdaptiveIcon $_.FullName) {
                $null = $problems.Add("adaptive-icon found in $($_.Directory.Name) - move it to res/mipmap*: $($_.Name)")
            }
        }
}

# Rule 2: manifest launcher icon must point at a mipmap resource
if (Test-Path $manifestPath) {
    $manifest = Get-Content -Raw -LiteralPath $manifestPath
    foreach ($m in [regex]::Matches($manifest, 'android:(?:roundIcon|icon)\s*=\s*"@([a-zA-Z0-9_]+)/([a-zA-Z0-9_]+)"')) {
        if ($m.Groups[1].Value -ne "mipmap") {
            $null = $problems.Add("manifest android:$($m.Value.Trim()) must reference a mipmap resource, not $($m.Groups[1].Value)")
        }
    }
}

# Rule 3: painterResource() targets must stay plain vectors in every configuration
$targets = New-Object System.Collections.ArrayList
if (Test-Path $srcRoot) {
    Get-ChildItem -Path $srcRoot -Recurse -Filter "*.kt" -ErrorAction SilentlyContinue | ForEach-Object {
        $text = Get-Content -Raw -LiteralPath $_.FullName
        foreach ($m in [regex]::Matches($text, 'painterResource\(\s*R\.drawable\.([A-Za-z0-9_]+)')) {
            $null = $targets.Add($m.Groups[1].Value)
        }
    }
}
foreach ($name in ($targets | Sort-Object -Unique)) {
    $base = Join-Path $resRoot "drawable\$name.xml"
    if (-not (Test-Path $base)) {
        $null = $problems.Add("painterResource target drawable/$name has no res/drawable/$name.xml")
        continue
    }
    $head = (Get-Content -LiteralPath $base -TotalCount 4) -join " "
    if ($head -notmatch "<vector") {
        $null = $problems.Add("painterResource target drawable/$name is not a <vector> - Compose cannot load it")
    }
    Get-ChildItem -Path $resRoot -Recurse -Filter "$name.xml" -ErrorAction SilentlyContinue |
        Where-Object { $_.Directory.Name -like "drawable-*" } |
        ForEach-Object {
            if (((Get-Content -LiteralPath $_.FullName -TotalCount 4) -join " ") -notmatch "<vector") {
                $null = $problems.Add("drawable/$name is shadowed by $($_.Directory.Name) - painterResource would resolve to that instead")
            }
        }
}

Write-Host "=== Launcher icon resource check ==="
if ($problems.Count -gt 0) {
    foreach ($p in $problems) { Write-Host "  - $p" }
    Write-Host "Launcher icon resource check: FAILED"
    exit 1
}
Write-Host "Launcher icon resource check: OK"
exit 0
