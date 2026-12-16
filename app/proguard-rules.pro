# === R8 Aggressive Optimization Rules ===

# Keep only essential attributes for crash reporting via Play Console
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The localized string container has a very large static initializer. R8 can
# generate verifier-invalid bytecode for it on some ART versions, so keep this
# tiny i18n surface unoptimized while the rest of release remains minified.
-keep class com.tourisain.onenotes.ui.i18n.Strings { *; }
-keep class com.tourisain.onenotes.ui.i18n.StringsKt { *; }

# PDFBox（PDF 文字层提取）：内部靠反射加载字体与内置资源，
# 本项目 release 会把类重打包到根包，所以整包保持原样。
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
# pdfbox-android 的传递依赖 BouncyCastle：它引用了 Android 上没有的部分 JDK 类，
# 缺类只是警告，别让 R8 因此中断构建。
-dontwarn org.bouncycastle.**

# Repackage all remaining classes into a flat package to reduce DEX string table.
-repackageclasses ''
-allowaccessmodification

# More optimization passes for deeper inlining and dead code elimination
-optimizationpasses 5

# Strip不必要的服务和类型信息
-keep,allowoptimization,allowobfuscation class * extends android.app.Service
-keep,allowoptimization,allowobfuscation class * extends android.content.BroadcastReceiver

# 移除日志调用以减小体积并提升性能
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# 移除 Kotlin 相关开销
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNull(...);
    public static void checkNotNullParameter(...);
    public static void checkExpressionValueIsNotNull(...);
    public static void checkNotNullExpressionValue(...);
    public static void checkReturnedValueIsNotNull(...);
    public static void checkFieldIsNotNull(...);
}

# Suppress notes about unresolved references in common libraries
-dontnote kotlin.internal.**
-dontnote kotlin.jvm.internal.**
-dontnote javax.annotation.**
-dontnote com.google.errorprone.annotations.**
-dontnote com.google.j2objc.annotations.**
-dontnote java.lang.invoke.**
-dontnote org.conscrypt.**
-dontnote org.openjsse.**
-dontnote sun.misc.**
-dontnote sun.security.**
-dontnote com.android.org.conscrypt.**
-dontnote org.apache.harmony.xnet.provider.jsse.**
-dontnote android.net.http.**
-dontnote dalvik.system.**
-dontnote libcore.io.**
-dontnote org.apache.http.**
