plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    // KSP 版本与 AGP 9.5.3 内置 Kotlin 2.2.10 对齐（Maven Central 已校验存在）。
    id("com.google.devtools.ksp") version "2.2.10-2.0.2" apply false
    // kotlinx-serialization 编译器插件：与 Kotlin 2.5.0 对齐，生成 @Serializable 路由序列化器。
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
}
