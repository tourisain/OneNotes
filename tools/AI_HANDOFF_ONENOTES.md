# OneNotes AI Handoff Document

This document is for any future AI coding tool taking over the OneNotes project.

> **Rewrite date: 2026-11-03.** The previous version of this file was stale (it described version
> 1.0.265/258, referenced a release build that no longer exists, and assumed a Git workflow).
> Everything below reflects the current state of the code.

## Project Snapshot

- Project path: `C:\Users\35962\Documents\one`
- App name: OneNotes
- Android package: `com.tourisain.onenotes`
- Stack: Android, Kotlin, Jetpack Compose, Hilt, Room + DataStore, OkHttp, WorkManager, ML Kit digital-ink
- Current version: `versionName = "1.0.324"`, `versionCode = 324`
- SDK: minSdk 26 / targetSdk 36 / compileSdk 36, JDK 17
- Android SDK lives at `D:\Android\Sdk` (`local.properties` points there; `ANDROID_HOME` is also set)
- **The app is free forever.** There is no purchase gate, no membership state, no activation code,
  and no Play Billing dependency. Do not reintroduce them.
- **The project is not under version control.** There is no `.git` directory and none is expected.

## Non-Negotiable Rules

1. Do not disable release minification or resource shrinking.
   - `app\build.gradle.kts` must keep `isMinifyEnabled = true` and `isShrinkResources = true`.
2. Do not use destructive git commands. There is no repository — do not run `git init`, and do not
   assume any history exists. Make a backup copy of files before large rewrites.
3. Never write signing passwords, keystore passwords, or activation secrets into source or docs.
   - Release signing reads `local.properties` (keystore path, store password, key alias, key password).
4. Every release build must:
   - Increment `versionCode` and `versionName` in `app\build.gradle.kts`.
   - Add a top entry to `app\src\main\java\com\tourisain\onenotes\ui\changelog\UpdateHistory.kt`.
   - Add a matching entry to `tools\CHANGELOG.md`.
   - Build both APK and AAB, then copy them to `tools\OneNotes-{versionName}-{versionCode}-release.apk/.aab`.
5. Keep UTF-8 encoding on every text file. `tools\CHANGELOG.md` is UTF-8 **with BOM** and CRLF;
   `ui\i18n\Strings.kt` is UTF-8 **with BOM** and CRLF. Other Kotlin files are UTF-8 without BOM.
   Do not let a tool re-encode them.
6. Do not use `apply_patch`/`rg` blindly: search with ripgrep or the search tool, and edit with the
   file-edit tool so encoding and line endings are preserved.

## Build And Verification Commands

```powershell
# Kotlin release compile
.\gradlew.bat :app:compileReleaseKotlin --no-daemon --console=plain

# Unit tests
.\gradlew.bat :app:testDebugUnitTest --no-daemon --console=plain

# Full release build
.\gradlew.bat :app:assembleRelease :app:bundleRelease --no-daemon --console=plain

# Copy release outputs
$versionName = "1.0.324"
$versionCode = "324"
Copy-Item -LiteralPath 'app\build\outputs\apk\release\app-release.apk' -Destination "tools\OneNotes-$versionName-$versionCode-release.apk" -Force
Copy-Item -LiteralPath 'app\build\outputs\bundle\release\app-release.aab' -Destination "tools\OneNotes-$versionName-$versionCode-release.aab" -Force
```

Helper scripts live in `tools\`:

| Script | Purpose |
|---|---|
| `release.ps1` | clean → build → 16 KB alignment check → copy artifacts → SHA-256 |
| `verify-elf-alignment.ps1` | checks 16 KB ELF alignment of arm64 `.so` files inside an APK |
| `verify-room-migration.ps1` | static validation of Room migrations + schema files, plus a manual checklist |
| `collect-onenotes-crash-logs.ps1` | pulls on-device crash logs via adb |
| `get_signature.bat` | prints the release signing certificate fingerprints |

## Main Code Areas

- `app\src\main\java\com\tourisain\onenotes\MainActivity.kt` — root Compose app, nav host, splash /
  legal / onboarding flow, update dialogs, floating ink overlay, security environment scan loop.
- `ui\home` — home page, note list, folders/tags, sorting, quick drafts, batch export PDF/ZIP.
- `ui\editor` — editor screen, canvas, brushes, lasso, stickers, sharing, password/project menus.
  The most sensitive area; test carefully.
- `ui\editor\brush` — brush abstraction (`BrushEngine` = builder + renderer + settings).
  Builders are currently only exercised by tests; real stroke creation is inlined in
  `EditorViewModel`. Renderers are live.
- `data\repository\OfflineNoteRepository.kt` — encrypted local notes, backup/restore, integrity.
- `data\security` — `ContentCrypto` (AES-GCM, AndroidKeyStore), `BackupCrypto`, biometric unlock.
- `data\settings` — DataStore preferences, encrypted account/WebDAV fields.
- `data\sync` — WebDAV sync over OkHttp (HTTPS only, 30-minute WorkManager cycle).
- `ui\i18n\Strings.kt` — **all in-app text**. English base plus 8 language override blocks
  (`stringsOf(englishStrings) { … }`); a missing key silently falls back to English.
  Adding a visible string means adding it to **all 9 blocks**.
- `ui\changelog\UpdateHistory.kt` — in-app release history (235+ entries, hardcoded).
- `ui\widget` — home-screen widgets (4 note sizes + quick draft).
- `data\logging\AppCrashLogger.kt` — crash/diagnostic logging, exportable from Settings.

## Product Direction

OneNotes is a focused handwriting-notes app. Keep it that way.

- **The app is free forever and must stay free.** Do not add subscriptions, in-app purchases,
  activation codes, membership tiers, or paywall prompts. There is no revenue path by design.
- Priorities, in order: writing feel and stability → data safety → performance → convenience.
- Do not add many visible buttons. The editor is already feature-rich; the best improvements now
  are making writing feel calm, fast and reliable.

## Current Known Risks

- **Stroke ids come from the first point's `eventTimeMs`.** Two strokes started in the same
  millisecond share an id, which can confuse lasso/delete matching. `EraserPolicy` now allocates
  ids above every input id, but the root cause in the stroke builders is untouched.
- **No `androidTest` directory, no Robolectric, no Compose UI tests.** Everything is a plain JVM
  unit test. UI, Room migrations and FileProvider paths have no automated coverage.
- **`ui\i18n\Strings.kt` is ~6400 lines** and the in-app changelog ~4600 lines. Adding keys or
  entries by hand is error-prone; use a script and verify the counts per language.
- **Encrypted content that fails to decrypt must never look like an empty note.** Verify the
  `ContentCrypto` failure path before touching `OfflineNoteRepository`.
- The editor's `EditorViewModel.kt` (~3000 lines) and `EditorScreen.kt` (~2400 lines) are large;
  small changes have wide UI impact.

## Verification Checklist For Any Change

1. Read the relevant files first.
2. Make the smallest focused change.
3. Add or update strings for **all 9 languages** when adding visible UI.
4. Bump version + add changelog entries when the change is user-visible and shipped.
5. Run `:app:compileReleaseKotlin`.
6. Run `:app:testDebugUnitTest`.
7. Run `:app:assembleRelease :app:bundleRelease` when release output is needed.
8. State exactly what changed and what was verified.
---

## 2026-11-04 更新：OneNotes v2 界面与信息架构重做（版本 1.0.326）

这一轮把应用从「生产力套件」重定位为「一本纸笔笔记本」（对标 GoodNotes / Notability）。

### 现在的结构

- **书架 Shelf**（ui/home/ShelfScreen.kt + ShelfComponents.kt）取代旧 HomeScreen.kt
  卡片主视觉是真实笔迹缩略图；手机单栏 / 平板左书架右网格（840dp 断点）；
  长按进多选，动作条在顶栏；排序在网格顶部的下拉；标签并入搜索；软删有撤销 SnackBar。
- **纸面 Paper**（ui/editor/PaperEditorScreen.kt + PaperTopBar.kt + ToolCapsule.kt + EditorSheets.kt）
  取代旧 EditorScreen.kt / EditorTopBar.kt / DrawingToolbar.kt / EditorDialogs.kt。
  画布占满整屏，落笔时 chrome 自动隐去，抬手 1.2 秒后淡入（AutoHideChromePolicy）。
  低频工具收进统一抽屉（EditorSheetsPolicy 定义 5 组 17 项）。
- **应用级抽屉**（ui/shell/AppDrawer.kt）：搜索 / 笔记本 / 归档 / 回收站 / 收藏 / 设置 / 更新日志 / 检查更新 / 关于 / 反馈。
- **MainActivity.kt 从 2575 行拆到 198 行**：OnboardingFlow / SecurityGuardHost / FeedbackFlow / AppNavigation / QuickEntry 各归各位。

### 路由

Routes 只剩 6 条：shelf、paper/{noteId}、search、settings、updateHistory。
旧常量 home / editor/{noteId} 已删除。

### 给下一个接手的人

1. **没有 Git**（用户决策删除）。SDD 的 diff 用「目录快照 + git diff --no-index」生成：
   docs\superpowers\sdd\2026-11-04-onenotes-v2-ui-redesign\snapshot.ps1 -Label <名字>。
2. **禁止并行跑 Gradle** —— 会争抢 pp/build/generated/ksp，已导致多次构建失败。
3. **改 ui/i18n/Strings.kt 必须用脚本**：它是 UTF-8 **with BOM** + CRLF。
   - 加 key：docs\superpowers\sdd\2026-11-04-onenotes-v2-ui-redesign\add-strings-keys.ps1 -DataFile <文件>
     （数据文件格式 key|en|zh|fr|de|es|hi|ar|pt|ja，脚本幂等）
   - 删孤儿 key：docs\superpowers\sdd\2026-11-04-onenotes-v2-ui-redesign\remove-orphan-strings.ps1
     （对每个孤儿同时删 val 声明与 9 条 put，脚本会断言 9 块 key 集合一致）
   - ⚠️ 脚本必须是**纯 ASCII** —— PowerShell 5.1 按 ANSI 读 .ps1，中文注释会把脚本解析搞坏。
4. **进程里不要留临时文件到 C 盘 %TEMP%** —— 曾有工具往那里写了 93 GB 把磁盘撑爆。
5. 完整的设计文档、实施计划、12 份任务简报与报告、最终评审报告都在 docs\superpowers\ 下。