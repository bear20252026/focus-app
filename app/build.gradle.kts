import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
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
        versionCode = 12
        versionName = "3.0"
        // androidTest 仪器化测试入口（CI emulator 上跑 connectedDebugAndroidTest）。
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // 固定 debug 签名：本地与 CI 产出的 debug APK 同签名，覆盖安装无需卸载。
        // 该 keystore 仅供 debug 构建使用，release 构建绝不引用它。
        val debugConfig = findByName("debug") ?: create("debug")
        debugConfig.apply {
            storeFile = rootProject.file("keystore/focus-debug.jks")
            storePassword = "focusdebug2026"
            keyAlias = "focus-debug"
            keyPassword = "focusdebug2026"
        }

        // Release 签名：仅当四个环境变量/CI Secrets 齐全时才创建 release signingConfig。
        // 任一缺失则不挂签名配置（release 产出未签名包），且绝不回退到 focus-debug.jks，
        // 也不影响 debug 构建与单测。release 私钥/keystore 只经 CI Secrets 注入临时文件，不入库。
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
            // R8 代码混淆 + 资源裁剪同时开启；keep 规则见 proguard-rules.pro。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 仅在 release 签名材料齐全时挂 release 配置；缺失则产出未签名 release 包。
            // 显式不引用 debug signingConfig，杜绝 release 误用 focus-debug.jks。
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
    // Room：任务 / 回收站 / 活动记录的 SQLite 持久化（WO-3 §1.5 单一持久化源）。
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    // DataStore Preferences：设置 / 布局 / 引导态 / 计时检查点的异步原子持久化。
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    // WO-6：Navigation Compose 类型安全路由 + 原生 Predictive Back。
    implementation("androidx.navigation:navigation-compose:2.10.2")
    // WO-6：kotlinx-serialization-json（@Serializable 路由序列化器由编译器插件生成）。
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    // WO-6：AppCompatDelegate.setApplicationLocales 按应用内语言切换 ZH/EN/SYSTEM。
    implementation("androidx.appcompat:appcompat:1.8.0")
    // WO-5：特性 ViewModel + SavedStateHandle 草稿存活（配置变更 / 进程死亡）。
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4")
    // 与 AGP 9.5.3 / Gradle 9.9.3 / compileSdk 37.2 适配的脱糖库（2.1.x 线最新），
    // 为 API 24/25 提供 Instant / LocalDate / ZoneId / ZonedDateTime 等 java.time 实现。
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    testImplementation("junit:junit:4.13.2")
    // 确定性 StateFlow / 仓库 / 协调器单测：协程测试夹具 + Turbine 流断言。
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("app.cash.turbine:turbine:1.2.0")
    // ---- androidTest 仪器化测试（TimerService / 分享导出 / 基础无障碍） ----
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
    // Compose UI 自动化：引导页 10000 次颜色切换 / 随机图标切换压力回归。
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
