import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { stream -> load(stream) }
    }
}

android {
    namespace = "com.tourisain.onenotes"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tourisain.onenotes"
        minSdk = 26
        targetSdk = 36
        versionCode = 403
        versionName = "1.0.403"
        resourceConfigurations += listOf("en", "zh", "fr", "de", "es", "hi", "ar", "pt", "ja")
        ndk {
            // 只留 arm64-v8a：16KB 页面的设备本来就都是 64 位，
            // 带上 32 位只会让包体白白多一份。
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file(checkNotNull(localProperties.getProperty("onenotes.release.storeFile")) {
                "Missing onenotes.release.storeFile in local.properties"
            })
            storePassword = checkNotNull(localProperties.getProperty("onenotes.release.storePassword")) {
                "Missing onenotes.release.storePassword in local.properties"
            }
            keyAlias = checkNotNull(localProperties.getProperty("onenotes.release.keyAlias")) {
                "Missing onenotes.release.keyAlias in local.properties"
            }
            keyPassword = checkNotNull(localProperties.getProperty("onenotes.release.keyPassword")) {
                "Missing onenotes.release.keyPassword in local.properties"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isCrunchPngs = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "META-INF/INDEX.LIST",
                "META-INF/maven/**",
                "META-INF/proguard/**",
                "META-INF/versions/**",
                "okhttp3/internal/publicsuffix/**",
            )
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            // 单测里 android.graphics 是 stub：让它返回默认值而不是抛异常，
            // 这样才能用假的 Canvas 断言导出走的是矢量绘制
            // 注意这是模块级全局开关（AGP 不支持按测试类限定）：误调 Android API 的用例
            // 会从「响亮失败」变成「静默返回默认值」，断言 0 / null / 空集合时尤其危险。
            // 新测试确实需要 Android 行为时，请在用例里写明理由；能用纯 Kotlin 判定层就优先用。
            isReturnDefaultValues = true
        }
    }

}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.google.play.app.update)
    implementation(libs.google.play.app.update.ktx)
    // 文字识别相关的依赖（ML Kit 与 ONNX Runtime）**已摘掉**：
    // 导入路线从第 29 期起就不做 OCR，而 OCR 那套 Java 代码因为没有调用方早被 R8 裁干净了 ——
    // ONNX Runtime 的 .so 留在包里就是 18 MB 死重量（占 APK 的三分之二）。
    implementation(libs.hilt.android)
    // PDFBox（Apache-2.0，纯 Java 无原生库）：PDF 文字层提取。
    // BouncyCastle 只有在解「加密 PDF」时才用得上 —— 我们本来就把加密 PDF 当失败处理
    // （提取不到文字就返回空列表），所以直接摘掉，省 6 MB 包体。
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") {
        exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
        exclude(group = "org.bouncycastle", module = "bcpkix-jdk15to18")
        exclude(group = "org.bouncycastle", module = "bcutil-jdk15to18")
    }
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    ksp(libs.androidx.room.compiler)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
