<#
.SYNOPSIS
    OneNotes Room migration verification helper.
.DESCRIPTION
    Performs static validation of the Room migration code and schema files,
    then prints a manual verification checklist for device/emulator testing.
#>

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$null = & chcp 65001

$repoRoot = Split-Path -Parent $PSScriptRoot
$appDir = Join-Path $repoRoot "app"
$dbFile = Join-Path $appDir "src\main\java\com\tourisain\onenotes\data\local\NotesDatabase.kt"
$schemaDir = Join-Path $appDir "schemas\com.tourisain.onenotes.data.local.NotesDatabase"

Write-Host "============================================" -ForegroundColor Cyan
Write-Host "Room Migration Verification" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan

# ---------------------------------------------------------------------------
# 1. Static checks on migration code
# ---------------------------------------------------------------------------
Write-Host "`n[1/4] Checking migration code in NotesDatabase.kt..." -ForegroundColor Yellow
$dbContent = Get-Content -Raw -Path $dbFile

$dbVersionMatch = [regex]::Match($dbContent, 'version\s*=\s*(\d+)')
$currentDbVersion = if ($dbVersionMatch.Success) { $dbVersionMatch.Groups[1].Value } else { "UNKNOWN" }
Write-Host "  Database version declared: $currentDbVersion" -ForegroundColor Gray

$gradleContent = Get-Content -Raw -Path (Join-Path $appDir "build.gradle.kts")
$appVersionName = [regex]::Match($gradleContent, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$appVersionCode = [regex]::Match($gradleContent, 'versionCode\s*=\s*(\d+)').Groups[1].Value

$migrationPattern = 'MIGRATION_(\d+)_(\d+)\s*=\s*object\s*:\s*Migration\((\d+),\s*(\d+)\)'
$migrations = [regex]::Matches($dbContent, $migrationPattern)
Write-Host "  Migrations found: $($migrations.Count)" -ForegroundColor Gray
foreach ($m in $migrations) {
    $from = $m.Groups[3].Value
    $to = $m.Groups[4].Value
    Write-Host "    - $from -> $to" -ForegroundColor Gray
}

# Check MIGRATION_14_15 exists and drops audio columns
$has14to15 = $dbContent -match 'MIGRATION_14_15'
$dropsAudioPath = $dbContent -match 'ALTER TABLE notes DROP COLUMN audioPath'
$dropsAudioStartUptime = $dbContent -match 'ALTER TABLE notes DROP COLUMN audioStartUptime'
Write-Host "  MIGRATION_14_15 defined: $([bool]$has14to15)" -ForegroundColor $(if ($has14to15) { "Green" } else { "Red" })
Write-Host "  Drops audioPath: $([bool]$dropsAudioPath)" -ForegroundColor $(if ($dropsAudioPath) { "Green" } else { "Red" })
Write-Host "  Drops audioStartUptime: $([bool]$dropsAudioStartUptime)" -ForegroundColor $(if ($dropsAudioStartUptime) { "Green" } else { "Red" })

if (-not $has14to15 -or -not $dropsAudioPath -or -not $dropsAudioStartUptime) {
    throw "Migration 14 -> 15 does not properly drop audio columns."
}

# ---------------------------------------------------------------------------
# 2. Schema file presence checks
# ---------------------------------------------------------------------------
Write-Host "`n[2/4] Checking exported schema files..." -ForegroundColor Yellow
if (-not (Test-Path $schemaDir)) {
    throw "Schema directory not found: $schemaDir"
}
$schemaFiles = Get-ChildItem -Path $schemaDir -Filter "*.json" | Sort-Object Name
Write-Host "  Schema files: $($schemaFiles.Count)" -ForegroundColor Gray
$expectedVersions = 2..$currentDbVersion
foreach ($v in $expectedVersions) {
    $schemaPath = Join-Path $schemaDir "$v.json"
    $exists = Test-Path $schemaPath
    Write-Host "    - $v.json: $([bool]$exists)" -ForegroundColor $(if ($exists) { "Green" } else { "Red" })
}

# ---------------------------------------------------------------------------
# 3. Compare latest schema against entity CREATE TABLE
# ---------------------------------------------------------------------------
Write-Host "`n[3/4] Comparing latest schema to entity definition..." -ForegroundColor Yellow
$latestSchemaFile = Join-Path $schemaDir "$currentDbVersion.json"
$latestSchema = Get-Content -Raw -Path $latestSchemaFile | ConvertFrom-Json
$schemaColumns = $latestSchema.database.entities[0].fields | ForEach-Object { $_.columnName } | Sort-Object

# Extract ensureNotesColumns block and pull column names via regex
$createTableMatch = [regex]::Match($dbContent, 'CREATE TABLE IF NOT EXISTS notes \((.*?)\)', [System.Text.RegularExpressions.RegexOptions]::Singleline)
$codeColumns = if ($createTableMatch.Success) {
    [regex]::Matches($createTableMatch.Groups[1].Value, '^\s*(\w+)\s', [System.Text.RegularExpressions.RegexOptions]::Multiline) |
        ForEach-Object { $_.Groups[1].Value } |
        Where-Object { $_ -notin @('PRIMARY', 'KEY', 'NOT', 'NULL', 'DEFAULT', 'UNIQUE', 'FOREIGN', 'REFERENCES', 'CHECK', 'CONSTRAINT') } |
        Sort-Object -Unique
} else { @() }

# Also include ALTER TABLE ADD COLUMN names
$alterColumns = [regex]::Matches($dbContent, 'ADD COLUMN (\w+)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
$codeColumns = ($codeColumns + $alterColumns) | Sort-Object -Unique

Write-Host "  Schema columns ($($schemaColumns.Count)): $($schemaColumns -join ', ')" -ForegroundColor Gray
Write-Host "  Code columns ($($codeColumns.Count)): $($codeColumns -join ', ')" -ForegroundColor Gray

$onlyInSchema = $schemaColumns | Where-Object { $_ -notin $codeColumns }
$onlyInCode = $codeColumns | Where-Object { $_ -notin $schemaColumns }
if ($onlyInSchema) {
    Write-Warning "Columns in schema but missing from code: $($onlyInSchema -join ', ')"
}
if ($onlyInCode) {
    Write-Warning "Columns in code but missing from schema: $($onlyInCode -join ', ')"
}
if (-not $onlyInSchema -and -not $onlyInCode) {
    Write-Host "  Schema and code columns match." -ForegroundColor Green
}

# ---------------------------------------------------------------------------
# 4. Print manual verification checklist
# ---------------------------------------------------------------------------
Write-Host "`n[4/4] Manual device/emulator verification checklist" -ForegroundColor Yellow
$checklist = @"

请在真机或模拟器上完成以下步骤，确认 Room 迁移无数据丢失：

1. 安装旧版本 APK（建议 v1.0.293 或更早，即 audio 字段仍存在时）：
   adb install -r tools\OneNotes-1.0.293-294-release.apk

2. 打开应用，创建 1~2 条笔记（最好包含手写内容和音频，如果旧版支持）。

3. 记录笔记标题，确认能正常打开和编辑。

4. 不卸载，直接覆盖安装最新版本 APK：
   adb install -r tools\OneNotes-${appVersionName}-${appVersionCode}-release.apk

5. 打开应用，检查：
   - 应用不崩溃
   - 旧笔记列表完整
   - 旧笔记内容可正常打开、编辑、保存
   - 新建笔记正常
   - 日志中无 "Room cannot verify the data integrity" 错误

6. 如需抓日志：
   adb logcat -d | findstr /i "onenotes Room sqlite migration"

7. 如验证通过，在发布说明中标注：
   "已验证从 v14 数据库到 v$currentDbVersion 的升级不丢失数据。"
"@
Write-Host $checklist -ForegroundColor White

Write-Host "`n============================================" -ForegroundColor Cyan
Write-Host "Static checks passed." -ForegroundColor Green
Write-Host "Please run the manual checklist above." -ForegroundColor Yellow
Write-Host "============================================" -ForegroundColor Cyan
