import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.focus.app"
    compileSdk = 37
    compileSdkMinor = 2
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.focus.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 10
        versionName = "1.9"
        // androidTest 仪器化测试入口（CI emulator 上跑 connectedDebugAndroidTest）。
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // 固定 debug 签名：本地与 CI 产出的 debug APK 同签名，覆盖安装无需卸载。
        val debugConfig = findByName("debug") ?: create("debug")
        debugConfig.apply {
            storeFile = rootProject.file("keystore/focus-debug.jks")
            storePassword = "focusdebug2026"
            keyAlias = "focus-debug"
            keyPassword = "focusdebug2026"
        }

        // Release 签名：仅当四个环境变量/CI Secrets 齐全时才创建 release signingConfig。
        // 任一缺失则不挂签名配置（release 产出未签名包），且绝不影响 debug 构建与单测。
        // release 私钥/keystore 只经 CI Secrets 注入临时文件，不写入本仓库。
        val releaseKeystoreFile = System.getenv("RELEASE_KEYSTORE_FILE")
        val releaseStorePassword = System.getenv("RELEASE_STORE_PASSWORD")
        val releaseKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
        val releaseKeyPassword = System.getenv("RELEASE_KEY_PASSWORD")
        val releaseSecretsPresent = listOf(
            releaseKeystoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword,
        ).all { !it.isNullOrBlank() }
        if (releaseSecretsPresent) {
            create("release").apply {
                storeFile = file(releaseKeystoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // 开启代码混淆/R8。资源裁剪（shrinkResources）本轮先关闭：需在 release 包
            // CI 跑通并复核图标、activity-alias、字体等资源未被裁剪后再评估开启。
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // minSdk 24/25 无系统 java.time 实现；开启核心库脱糖，把 java.time 编译进 D8 兼容层。
        isCoreLibraryDesugaringEnabled = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("io.github.kyant0:backdrop:2.0.2")
    // 与 AGP 9.5.3 / Gradle 9.9.3 / compileSdk 37.2 适配的脱糖库（2.1.x 线最新），
    // 为 API 24/25 提供 Instant / LocalDate / ZoneId / ZonedDateTime 等 java.time 实现。
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    testImplementation("junit:junit:4.13.2")
    // R31 #5：OrgJsonCodec 走 Android 内置 org.json；纯 JVM 单测 classpath 无该实现，
    // 引入同名 Maven 实现使 org.json 路径可在 :app:testDebugUnitTest 真跑（含边界 / 非法 JSON / roundtrip）。
    testImplementation("org.json:json:20240303")
    // ---- androidTest 仪器化测试（TimerService / 分享导出 / 基础无障碍） ----
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
}
