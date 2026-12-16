package com.tourisain.onenotes.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

enum class SecurityEnvironmentReason {
    HookFramework,
}

enum class SecurityScanMode {
    Quick,
    Deep,
}

data class SecurityEnvironmentStatus(
    val reasons: List<SecurityEnvironmentReason> = emptyList(),
    val details: List<String> = emptyList(),
) {
    val blocked: Boolean get() = reasons.isNotEmpty()

    companion object {
        val Safe = SecurityEnvironmentStatus()
    }
}

object AppEnvironmentGuard {
    fun inspect(
        context: Context,
        mode: SecurityScanMode = SecurityScanMode.Deep,
    ): SecurityEnvironmentStatus {
        val reasons = mutableListOf<SecurityEnvironmentReason>()
        val details = mutableListOf<String>()
        // App is free and has no purchase gate, so packet-capture tools are no longer a block signal:
        // they are common on developer and enthusiast devices and blocking them locks out ordinary users.
        // Hook detection stays because it signals runtime tampering that can affect local data integrity.
        if (mode == SecurityScanMode.Deep) {
            val hookPackages = installedPackages(context, KNOWN_HOOK_PACKAGES)
            val hookSignals = hookSignals(context)
            if (hookPackages.isNotEmpty() || hookSignals.isConfidentHookSignal()) {
                reasons += SecurityEnvironmentReason.HookFramework
                details += hookPackages.map { "hook_pkg:$it" }
                details += hookSignals
            }
        }
        return if (reasons.isEmpty()) SecurityEnvironmentStatus.Safe else SecurityEnvironmentStatus(
            reasons = reasons.toList(),
            details = details.distinct().take(MAX_SECURITY_DETAILS),
        )
    }

    private fun installedPackages(context: Context, packageNames: Set<String>): List<String> =
        packageNames.filter { packageName -> isPackageInstalled(context, packageName) }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)

    private fun hookSignals(context: Context): List<String> =
        buildList {
            KNOWN_HOOK_CLASSES.firstOrNull { className -> classExists(context, className) }
                ?.let { add("hook_class:$it") }
            KNOWN_HOOK_FILES.firstOrNull { path -> File(path).exists() }
                ?.let { add("hook_file:$it") }
            val hookStackKeyword = KNOWN_HOOK_STACK_KEYWORDS.firstOrNull { keyword ->
                Throwable().stackTrace.any { trace ->
                    trace.className.contains(keyword, ignoreCase = true)
                }
            }
            if (hookStackKeyword != null) {
                add("hook_stack:$hookStackKeyword")
            }
            if (processMapsContainHook()) {
                add("hook_maps")
            }
        }

    private fun List<String>.isConfidentHookSignal(): Boolean {
        if (any { signal ->
                signal.startsWith("hook_class:") ||
                    signal.startsWith("hook_file:") ||
                    signal.startsWith("hook_stack:")
            }
        ) return true
        return count { it != "hook_maps" } >= 2
    }

    private fun classExists(context: Context, className: String): Boolean =
        runCatching {
            Class.forName(className, false, context.classLoader)
            true
        }.getOrDefault(false) || runCatching {
            Class.forName(className, false, ClassLoader.getSystemClassLoader())
            true
        }.getOrDefault(false)

    private fun processMapsContainHook(): Boolean =
        runCatching {
            File("/proc/self/maps").useLines { lines ->
                lines.any { line ->
                    HOOK_MAP_KEYWORDS.any { keyword -> line.contains(keyword, ignoreCase = true) }
                }
            }
        }.getOrDefault(false)

    private const val MAX_SECURITY_DETAILS = 8

    private val KNOWN_HOOK_PACKAGES = setOf(
        "de.robv.android.xposed.installer",
        "org.lsposed.manager",
        "io.github.lsposed.manager",
        "org.meowcat.edxposed.manager",
        "com.solohsu.android.edxp.manager",
        "me.weishu.exp",
        "com.saurik.substrate",
        "com.wind.xposed",
    )

    private val KNOWN_HOOK_CLASSES = setOf(
        "de.robv.android.xposed.XposedBridge",
        "de.robv.android.xposed.XC_MethodHook",
        "com.saurik.substrate.MS",
    )

    private val KNOWN_HOOK_FILES = setOf(
        "/system/framework/XposedBridge.jar",
        "/system/lib/libsubstrate.so",
        "/system/lib64/libsubstrate.so",
        "/data/local/tmp/frida-server",
        "/data/local/tmp/re.frida.server",
        "/data/adb/lspd",
        "/data/adb/modules/zygisk_lsposed",
        "/data/adb/modules/riru_lsposed",
        "/data/adb/modules/edxposed",
    )

    private val HOOK_MAP_KEYWORDS = setOf(
        "xposed",
        "lsposed",
        "edxposed",
        "substrate",
        "frida",
    )

    private val KNOWN_HOOK_STACK_KEYWORDS = setOf(
        "XposedBridge",
        "LSPosed",
        "EdXposed",
        "Substrate",
        "Frida",
    )
}
