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
        versionCode = 8
        versionName = "1.7"
    }

    signingConfigs {
        // 固定 debug 签名：本地与 CI 产出的 debug APK 同签名，覆盖安装无需卸载。
        // release 不在此配置，维持原状。
        val debugConfig = findByName("debug") ?: create("debug")
        debugConfig.apply {
            storeFile = rootProject.file("keystore/focus-debug.jks")
            storePassword = "focusdebug2026"
            keyAlias = "focus-debug"
            keyPassword = "focusdebug2026"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}
