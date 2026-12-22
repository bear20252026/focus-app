package com.focus.app.domain.timer

/**
 * 纯 JVM 测试用内存检查点存储：与生产 [TimerCheckpointStore] 契约一致，读写不触达磁盘。
 * 跨协调器实例共享同一实例即可模拟「进程死亡后冷启动恢复 checkpoint」路径。
 */
class TestCheckpointStore : TimerCheckpointStore {

    var raw: String? = null

    override suspend fun loadCheckpoint(): String? = raw

    override suspend fun saveCheckpoint(checkpoint: String?) {
        raw = checkpoint
    }
}
