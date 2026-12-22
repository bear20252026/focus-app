package com.focus.app.core

import com.focus.app.domain.timer.TimerCheckpointStore

/** 纯 JVM / 测试用内存检查点存储：每实例持有，不触达磁盘。 */
internal class InMemoryCheckpointStore : TimerCheckpointStore {
    private var raw: String? = null
    override suspend fun loadCheckpoint(): String? = raw
    override suspend fun saveCheckpoint(checkpoint: String?) { raw = checkpoint }
}
