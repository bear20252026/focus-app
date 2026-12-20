plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    // KSP 版本与 AGP 9.5.3 内置 Kotlin 2.2.10 对齐（Maven Central 已校验存在）。
    id("com.google.devtools.ksp") version "2.2.10-2.0.2" apply false
}
