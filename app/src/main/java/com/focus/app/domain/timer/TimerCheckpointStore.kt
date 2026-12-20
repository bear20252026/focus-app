package com.focus.app.domain.timer

/**
 * 计时检查点持久化契约（#13 §4.3）。
 *
 * 纯 Kotlin 领域接口：不引用 Android 框架 / Compose 状态类型。生产实现由
 * DataStore 后端（[com.focus.app.data.local.SettingsDataStore]）提供；纯 JVM 测试
 * 注入内存实现。检查点内容为协调器自管的紧凑文本，读写均在后台线程完成，
 * 冷启动构造期不触发主线程同步磁盘 IO。
 */
interface TimerCheckpointStore {

    /** 读取最近一次检查点文本；无检查点返回 null。 */
    suspend fun loadCheckpoint(): String?

    /** 写入检查点文本；传 null 清除检查点。 */
    suspend fun saveCheckpoint(raw: String?)
}
