# ============================================================
# Focus App ProGuard / R8 规则（release minify + shrinkResources）
# 原则：保守 keep，按源码实际反射 / 持久化 / 序列化点配置；默认混淆，仅保留运行时必需项。
# ============================================================

# --- 通用：保留注解、泛型签名、内部类结构（排查反射与序列化问题所需） ---
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod
-keepattributes SourceFile,LineNumberTable

# --- 枚举：经 Enum.valueOf 按名称反序列化持久化值 ---
# 实际枚举位于 domain.model；core 内为 typealias。保留枚举常量名与 values()/valueOf()，
# 避免 R8 改名导致按名称查找失败。
-keepclassmembers enum com.focus.app.domain.model.Lang {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
-keepclassmembers enum com.focus.app.domain.model.ThemeMode {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
-keepclassmembers enum com.focus.app.domain.model.TaskKind {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# --- kotlinx-serialization：@Serializable 路由 / 模型的生成序列化器必须保留 ---
# Navigation Compose 类型安全路由经 kotlinx-serialization 序列化参数与回读；
# 混淆 / 裁剪不能删掉 `$$serializer` 与 Companion 上的 serializer() 入口。
-keepclassmembers class @kotlinx.serialization.Serializable class com.focus.app.** {
    *** Companion;
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.focus.app.**$$serializer { *; }
-keepclasseswithmembers class com.focus.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Navigation Compose：类型安全路由数据类 / 对象及其参数字段保留 ---
-keep class com.focus.app.ui.navigation.FocusRoute { *; }
-keep class com.focus.app.ui.navigation.FocusRoute$* { *; }
-keep class com.focus.app.ui.navigation.NavTab { *; }
-keep class com.focus.app.ui.navigation.ActSheet { *; }

# --- Room：实体 / DAO / 复杂类型适配器（Room 自带消费规则，此处显式兜底） ---
-keep class com.focus.app.data.local.** { *; }
-keep class com.focus.app.domain.model.** { *; }

# --- Kotlin 协程：编译器生成的状态机内部类，R8 保守保留其可见性与关键分发器 ---
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler

# --- 应用入口：Manifest 显式声明的 Activity / Service（AGP 自动保留，此处显式兜底） ---
-keep class com.focus.app.MainActivity { *; }
-keep class com.focus.app.TimerService { *; }

# --- 说明：无需 keep 的项 ---
# org.json（JSONObject / JSONArray）为 Android 系统内置类，不在 APK 内；
# 本应用 JSON 编解码为手写 Map/List 转换，无字段名反射，不使用 Gson / Moshi，
# 故不需要序列化库通用规则。
#
# 反射读系统属性（ui/common/GlassBackdrop.kt 的 Class.forName("android.os.SystemProperties")
# + getMethod("get", ...)）：目标为框架类，不在 APK 内；调用处已 runCatching 兜底，
# 读不到回退 JVM 属性 / 环境变量，无需 keep 应用类。
