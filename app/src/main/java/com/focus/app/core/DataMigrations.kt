package com.focus.app.core

/**
 * 持久化 schema 版本与旧格式兼容口径（与 [DataModels.kt] 同包）。
 *
 * v3 = JSON 数组对象；读到旧 v1/v2 `|` 文本按字段数校验迁移，不丢数据。
 * v1 记录兼容构造见 [Record] 次构造函数（Kotlin 类不能跨文件拆分，故随模型声明留在 DataModels.kt）。
 */
internal const val DATA_SCHEMA_VERSION: String = "3"
