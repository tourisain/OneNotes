package com.tourisain.onenotes.data.logging

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

object AppCrashLogger {
    private const val TAG = "OneNotesCrash"
    private const val LOG_DIR = "OneNotesLog"
    private const val LAST_CRASH_FILE = "last_crash.txt"
    private const val LAST_CHECKPOINT_FILE = "last_checkpoint.txt"
    private const val RECENT_PATH_FILE = "recent_path.txt"
    private const val MAX_LOG_FILES = 30
    private const val MAX_LOG_SCAN_FILES = 200
    private const val MAX_EMPTY_LOG_DIR_SCAN_FILES = 80
    private const val MAX_LOG_TEXT_CHARS = 64_000
    private const val MAX_CALENDAR_TEXT_CHARS = 128_000
    private const val MAX_RECENT_PATH_CHARS = 32_000
    private const val MAX_DIAGNOSTIC_TEXT_CHARS = 256_000
    private const val MAX_DIAGNOSTIC_FILE_CHARS = 18_000
    private const val MAX_STACK_CHARS = 32_000
    private const val CHECKPOINT_MIN_INTERVAL_MS = 1_000L
    private const val MAX_BREADCRUMB_TEXT = 180
    private const val MAX_CRASH_EXCERPT_CHARS = 200
    private const val MAX_RECENT_ACTIONS = 5

    @Volatile
    private var installed = false

    @Volatile
    private var lastCheckpointAt: Long = 0L

    @Volatile
    private var lastCheckpointStage: String = ""

    private val handlingFatal = AtomicBoolean(false)
    private val breadcrumbLock = Any()

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (handlingFatal.compareAndSet(false, true)) {
                recordFatal(appContext, thread.name, throwable)
            } else {
                Log.e(TAG, "Fatal crash captured while handler was already running", throwable)
            }
            previous?.uncaughtException(thread, throwable) ?: exitProcess(10)
        }
        recordCheckpoint(appContext, "Application handler installed")
    }

    fun recordCheckpoint(context: Context, stage: String) {
        val cleanedStage = stage.take(120)
        val now = System.currentTimeMillis()
        if (cleanedStage == lastCheckpointStage && now - lastCheckpointAt < CHECKPOINT_MIN_INTERVAL_MS) {
            return
        }
        lastCheckpointStage = cleanedStage
        lastCheckpointAt = now

        val text = buildString {
            appendLine("time=${timestamp()}")
            appendLine("stage=$cleanedStage")
            appendLine("thread=${Thread.currentThread().name}")
            appendLine("version=${BuildConfigHolder.versionName}(${BuildConfigHolder.versionCode})")
        }
        writeBestEffort(
            context = context,
            fileName = LAST_CHECKPOINT_FILE,
            text = text,
            mirrorToLastCrash = false,
        )
        appendBreadcrumb(context, "checkpoint", cleanedStage)
    }

    fun recordPage(context: Context, route: String) {
        appendBreadcrumb(context, "page", route)
    }

    fun recordAction(context: Context, action: String) {
        appendBreadcrumb(context, "action", action)
    }

    fun recordNonFatal(context: Context, stage: String, throwable: Throwable) {
        val now = Date()
        val text = buildCrashText(context, "non-fatal:$stage", Thread.currentThread().name, throwable, now)
        val fileName = "non_fatal_${timestampForFile(now)}.txt"
        Log.e(TAG, "Non-fatal at $stage", throwable)
        writeBestEffort(
            context = context,
            dateDirName = dateDirName(now),
            fileName = fileName,
            text = text,
            mirrorToLastCrash = false,
        )
        appendCalendarEntry(context, "non-fatal:$stage", fileName, throwable, now)
        writeAutomaticDiagnostic(context, now, "non-fatal:$stage")
        prune(context)
    }

    private fun recordFatal(context: Context, threadName: String, throwable: Throwable) {
        val now = Date()
        val text = buildCrashText(context, "fatal", threadName, throwable, now)
        val fileName = "crash_${timestampForFile(now)}.txt"
        Log.e(TAG, "Fatal crash captured", throwable)
        writeBestEffort(
            context = context,
            dateDirName = dateDirName(now),
            fileName = fileName,
            text = text,
            mirrorToLastCrash = true,
        )
        appendCalendarEntry(context, "fatal", fileName, throwable, now)
        writeAutomaticDiagnostic(context, now, "fatal")
        prune(context)
    }

    fun exportDiagnosticText(context: Context): String {
        val now = Date()
        val text = buildDiagnosticText(context, now, "OneNotes diagnostic log", trigger = "manual")
        writeBestEffort(
            context = context,
            dateDirName = dateDirName(now),
            fileName = "diagnostic_${timestampForFile(now)}.txt",
            text = text,
            mirrorToLastCrash = false,
        )
        prune(context)
        return text
    }

    /**
     * 读一份稳定性摘要给设置页显示。
     *
     * 口径：crashCount = 日志目录里还留着的崩溃 / 非致命异常文件数
     * （crash_*.txt 与 non_fatal_*.txt，不含 crash_calendar_*..txt）。
     * 日志只保留最近 30 个文件，所以这是「还留着的条数」，不是历史累计条数。
     */
    fun readDiagnosticSummary(context: Context): DiagnosticSummary {
        val root = File(context.filesDir, LOG_DIR)
        val crashCount = runCatching {
            root.walkTopDown()
                .filter { it.isFile && it.isCrashEventFile() }
                .count()
        }.getOrDefault(0)
        val crashText = readLogFile(context, LAST_CRASH_FILE)
        return DiagnosticSummary(
            crashCount = crashCount,
            lastCrashAt = parseCrashTimestamp(crashText),
            lastCrashExcerpt = crashExcerpt(crashText),
            recentActions = readRecentActions(context),
        )
    }

    private fun File.isCrashEventFile(): Boolean {
        if (!name.endsWith(".txt")) return false
        if (name.startsWith("non_fatal_")) return true
        return name.startsWith("crash_") && !name.startsWith("crash_calendar_")
    }

    private fun parseCrashTimestamp(text: String): Long {
        val line = text.lineSequence().firstOrNull { it.startsWith("time=") } ?: return 0L
        val value = line.removePrefix("time=").trim()
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).parse(value)?.time ?: 0L
        }.getOrDefault(0L)
    }

    private fun crashExcerpt(text: String): String {
        if (text.isBlank()) return ""
        val message = text.lineSequence().firstOrNull { it.startsWith("message=") }
            ?: text.lineSequence().firstOrNull { it.isNotBlank() }
            ?: ""
        return message.trim().take(MAX_CRASH_EXCERPT_CHARS)
    }

    private fun readRecentActions(context: Context): List<String> {
        val text = readLogFileTail(context, RECENT_PATH_FILE, MAX_RECENT_PATH_CHARS)
        if (text.isBlank()) return emptyList()
        return text.lineSequence()
            .filter { it.isNotBlank() }
            .toList()
            .takeLast(MAX_RECENT_ACTIONS)
            .map { line ->
                val parts = line.split("|").map { it.trim() }
                if (parts.size >= 3) "${parts[1]} | ${parts[2]}" else line.trim()
            }
    }

    private fun readLogFileTail(context: Context, fileName: String, maxChars: Int): String =
        listOfNotNull(
            File(context.filesDir, LOG_DIR),
            context.getExternalFilesDir(null)?.let { File(it, LOG_DIR) },
        )
            .map { root -> File(root, fileName) }
            .firstOrNull { it.isFile }
            ?.let { file -> runCatching { file.readText().takeLast(maxChars) }.getOrDefault("") }
            .orEmpty()

    private fun writeAutomaticDiagnostic(context: Context, date: Date, trigger: String) {
        val text = buildDiagnosticText(context, date, "OneNotes automatic diagnostic log", trigger)
        val fileName = "diagnostic_auto_${timestampForFile(date)}.txt"
        writeBestEffort(
            context = context,
            dateDirName = dateDirName(date),
            fileName = fileName,
            text = text,
            mirrorToLastCrash = false,
        )
    }

    private fun buildDiagnosticText(context: Context, date: Date, title: String, trigger: String): String =
        buildString {
            appendLine(title)
            appendLine("generated=${timestamp(date)}")
            appendLine("trigger=$trigger")
            appendLine(deviceInfo(context))
            appendLine()
            appendLine("[recent path]")
            appendLine(readRecentPath(context).ifBlank { "No recent path recorded." })
            appendLine()
            appendLine("[latest checkpoint]")
            appendLine(readLogFile(context, LAST_CHECKPOINT_FILE).ifBlank { "No checkpoint file." })
            appendLine()
            appendLine("[latest crash]")
            appendLine(readLogFile(context, LAST_CRASH_FILE).ifBlank { "No fatal crash file." })
            appendLine()
            appendLine("[log files]")
            appendLine(readLogFilesForDiagnostic(context))
        }.take(MAX_DIAGNOSTIC_TEXT_CHARS)

    private fun buildCrashText(context: Context, kind: String, threadName: String, throwable: Throwable, date: Date): String =
        buildString {
            appendLine("kind=$kind")
            appendLine("time=${timestamp(date)}")
            appendLine("thread=$threadName")
            appendLine(deviceInfo(context))
            appendLine("recentPath=")
            appendLine(readRecentPath(context).prependIndent("  "))
            appendLine("message=${throwable.javaClass.name}: ${throwable.message.orEmpty().take(500)}")
            appendLine("stack=")
            append(stackTrace(throwable))
        }

    private fun stackTrace(throwable: Throwable): String {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return writer.toString().take(MAX_STACK_CHARS)
    }

    private fun writeBestEffort(
        context: Context,
        dateDirName: String? = null,
        fileName: String,
        text: String,
        mirrorToLastCrash: Boolean,
    ) {
        runCatching {
            val root = File(context.filesDir, LOG_DIR)
            writeFile(root.childLogDir(dateDirName), fileName, text)
            if (mirrorToLastCrash) writeFile(root, LAST_CRASH_FILE, text)
        }
        runCatching {
            val externalRoot = context.getExternalFilesDir(null) ?: return@runCatching
            val root = File(externalRoot, LOG_DIR)
            writeFile(root.childLogDir(dateDirName), fileName, text)
            if (mirrorToLastCrash) writeFile(root, LAST_CRASH_FILE, text)
        }
    }

    private fun writeFile(dir: File, fileName: String, text: String) {
        if (!dir.exists()) dir.mkdirs()
        val safeText = text.take(MAX_LOG_TEXT_CHARS)
        val target = File(dir, fileName)
        val temp = File(dir, "$fileName.tmp.${Thread.currentThread().threadId()}")
        temp.writeText(safeText)
        if (!temp.renameTo(target)) {
            target.writeText(safeText)
            temp.delete()
        }
    }

    private fun appendCalendarEntry(
        context: Context,
        kind: String,
        fileName: String,
        throwable: Throwable,
        date: Date,
    ) {
        val day = dateDirName(date)
        val entry = buildString {
            append(timestamp(date))
            append(" | ")
            append(kind.take(80))
            append(" | ")
            append(day)
            append("/")
            append(fileName)
            append(" | ")
            append(throwable.javaClass.name)
            throwable.message?.takeIf { it.isNotBlank() }?.let { message ->
                append(": ")
                append(message.replace(Regex("\\s+"), " ").take(240))
            }
            appendLine()
        }
        listOfNotNull(
            File(context.filesDir, LOG_DIR),
            context.getExternalFilesDir(null)?.let { File(it, LOG_DIR) },
        ).forEach { root ->
            runCatching {
                if (!root.exists()) root.mkdirs()
                appendBoundedText(File(root, "crash_calendar_${monthDirName(date)}.txt"), entry)
            }
        }
    }

    private fun appendBreadcrumb(context: Context, type: String, detail: String) {
        val cleaned = detail
            .replace(Regex("\\s+"), " ")
            .take(MAX_BREADCRUMB_TEXT)
        val entry = "${timestamp()} | ${type.take(24)} | $cleaned | thread=${Thread.currentThread().name}\n"
        synchronized(breadcrumbLock) {
            listOfNotNull(
                File(context.filesDir, LOG_DIR),
                context.getExternalFilesDir(null)?.let { File(it, LOG_DIR) },
            ).forEach { root ->
                runCatching {
                    if (!root.exists()) root.mkdirs()
                    appendBoundedText(File(root, RECENT_PATH_FILE), entry, MAX_RECENT_PATH_CHARS)
                }
            }
        }
    }

    private fun deviceInfo(context: Context): String =
        buildString {
            appendLine("version=${BuildConfigHolder.versionName}(${BuildConfigHolder.versionCode})")
            appendLine("package=${context.packageName}")
            appendLine("sdk=${Build.VERSION.SDK_INT}")
            appendLine("release=${Build.VERSION.RELEASE}")
            appendLine("device=${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("brand=${Build.BRAND}")
            appendLine("hardware=${Build.HARDWARE}")
            appendLine("product=${Build.PRODUCT}")
            appendLine("abis=${Build.SUPPORTED_ABIS.joinToString(",")}")
            appendLine("locale=${Locale.getDefault()}")
            appendLine("screen=${context.resources.displayMetrics.widthPixels}x${context.resources.displayMetrics.heightPixels}@${context.resources.displayMetrics.density}")
            appendLine(memoryInfo(context))
            appendLine("internalLogDir=${File(context.filesDir, LOG_DIR).absolutePath}")
            appendLine("externalLogDir=${context.getExternalFilesDir(null)?.let { File(it, LOG_DIR).absolutePath }.orEmpty()}")
        }.trimEnd()

    private fun memoryInfo(context: Context): String {
        val runtime = Runtime.getRuntime()
        val runtimeText = "runtimeMemory=${runtime.freeMemory()}/${runtime.totalMemory()}/${runtime.maxMemory()}"
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return runtimeText
        val info = ActivityManager.MemoryInfo()
        return runCatching {
            manager.getMemoryInfo(info)
            "$runtimeText availableMemory=${info.availMem} totalMemory=${info.totalMem} lowMemory=${info.lowMemory} threshold=${info.threshold}"
        }.getOrDefault(runtimeText)
    }

    private fun readRecentPath(context: Context): String =
        readLogFile(context, RECENT_PATH_FILE).take(MAX_RECENT_PATH_CHARS)

    private fun readLogFile(context: Context, fileName: String): String =
        listOfNotNull(
            File(context.filesDir, LOG_DIR),
            context.getExternalFilesDir(null)?.let { File(it, LOG_DIR) },
        )
            .map { root -> File(root, fileName) }
            .firstOrNull { it.isFile }
            ?.let { file -> runCatching { file.readText().take(MAX_DIAGNOSTIC_FILE_CHARS) }.getOrDefault("") }
            .orEmpty()

    private fun readLogFilesForDiagnostic(context: Context): String =
        listOfNotNull(
            "internal" to File(context.filesDir, LOG_DIR),
            context.getExternalFilesDir(null)?.let { "external" to File(it, LOG_DIR) },
        ).joinToString(separator = "\n\n") { (label, root) ->
            if (!root.exists()) {
                "[$label] ${root.absolutePath}\nNo log directory."
            } else {
                val files = root.walkTopDown()
                    .filter { it.isFile }
                    .filterNot { it.name == RECENT_PATH_FILE || it.name == LAST_CHECKPOINT_FILE || it.name.endsWith(".tmp") }
                    .sortedByDescending { it.lastModified() }
                    .take(12)
                    .toList()
                buildString {
                    appendLine("[$label] ${root.absolutePath}")
                    if (files.isEmpty()) {
                        appendLine("No log files.")
                    }
                    files.forEach { file ->
                        appendLine("--- ${file.relativeTo(root).path} (${file.length()} bytes) ---")
                        appendLine(runCatching { file.readText().take(MAX_DIAGNOSTIC_FILE_CHARS) }.getOrDefault("Unable to read file."))
                    }
                }
            }
        }.take(MAX_DIAGNOSTIC_TEXT_CHARS)

    private fun appendBoundedText(file: File, entry: String, maxChars: Int = MAX_CALENDAR_TEXT_CHARS) {
        val existing = runCatching {
            if (file.exists()) file.readText() else ""
        }.getOrDefault("")
        file.writeText((existing + entry).takeLast(maxChars))
    }

    private fun prune(context: Context) {
        listOfNotNull(
            File(context.filesDir, LOG_DIR),
            context.getExternalFilesDir(null)?.let { File(it, LOG_DIR) },
        ).forEach { dir ->
            runCatching {
                dir.walkTopDown()
                    .filter { it.isFile && it.name != LAST_CRASH_FILE && it.name != LAST_CHECKPOINT_FILE }
                    .filter {
                        it.name.startsWith("crash_") ||
                            it.name.startsWith("non_fatal_") ||
                            it.name.startsWith("diagnostic_auto_")
                    }
                    .take(MAX_LOG_SCAN_FILES)
                    .sortedByDescending { runCatching { it.lastModified() }.getOrDefault(0L) }
                    .drop(MAX_LOG_FILES)
                    .forEach { file -> runCatching { file.delete() } }
                runCatching { dir.listFiles() }.getOrNull()
                    ?.asSequence()
                    ?.filter { file ->
                        runCatching { file.isDirectory && file.listFiles().isNullOrEmpty() }.getOrDefault(false)
                    }
                    ?.take(MAX_EMPTY_LOG_DIR_SCAN_FILES)
                    ?.forEach { file -> runCatching { file.delete() } }
            }
        }
    }

    private fun File.childLogDir(dateDirName: String?): File =
        if (dateDirName.isNullOrBlank()) this else File(this, dateDirName)

    private fun timestamp(date: Date = Date()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(date)

    private fun dateDirName(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

    private fun monthDirName(date: Date): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(date)

    private fun timestampForFile(date: Date): String =
        SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(date)
}

/**
 * 稳定性摘要：给设置页显示的崩溃次数、最近一次崩溃和最近操作面包屑。
 */
data class DiagnosticSummary(
    val crashCount: Int,
    val lastCrashAt: Long,
    val lastCrashExcerpt: String,
    val recentActions: List<String>,
)

private object BuildConfigHolder {
    val versionName: String get() = com.tourisain.onenotes.BuildConfig.VERSION_NAME
    val versionCode: Int get() = com.tourisain.onenotes.BuildConfig.VERSION_CODE
}
