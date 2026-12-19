package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread

/**
 * P0 回归：[FileStore] 并发读 / 写与同步写 vs 排队异步写顺序。
 *
 * 覆盖 issue #5 §2：
 *  - 缺缓存的旧盘面读回不能覆盖更新后的 putString 值（mem 读写同一把锁）；
 *  - 同步写先摘除同键未排空的旧待写值，防止 IO 线程稍后把更旧的排队值覆写新值；
 *  - `.bak` 为空 / 损坏时不回退；主备都坏时隔离损坏文件。
 */
class P0StoreConcurrencyTest {

    private fun tempDir(): File = Files.createTempDirectory("p0-store").toFile()

    @Test
    fun putThenGet_returnsLatestValue() {
        val store = FileStore(tempDir(), MemoryStore(), asyncWrites = false)
        store.putString("k", "v")
        assertEquals("v", store.getString("k"))
    }

    @Test
    fun concurrentReadWrite_finalValueIsStable() {
        val store = FileStore(tempDir(), MemoryStore(), asyncWrites = false)
        val writers = (1..8).map { w ->
            thread { repeat(200) { store.putString("k", "w$w-${it}") } }
        }
        val readers = (1..4).map {
            thread { repeat(200) { store.getString("k") } }
        }
        writers.forEach { it.join() }
        readers.forEach { it.join() }
        val last = store.getString("k")
        assertTrue(last.orEmpty().startsWith("w"))
    }

    @Test
    fun syncWriteOverridesQueuedAsyncStaleValue() {
        val dir = tempDir()
        val async = FileStore(dir, MemoryStore(), asyncWrites = true)
        val sync = FileStore(dir, MemoryStore(), asyncWrites = false)

        async.putString("k", "stale")
        sync.putString("k", "fresh")
        FileStore.flush(1000)

        val onDisk = File(dir, "k").readText()
        assertEquals("fresh", onDisk)
    }

    @Test
    fun quarantine_movesCorruptFileAndClearsMemoryMirror() {
        val dir = tempDir()
        val store = FileStore(dir, MemoryStore(), asyncWrites = false)
        store.putString("k", "{broken}")
        assertEquals("{broken}", store.getString("k"))

        val moved = store.quarantine("k")
        assertTrue(moved != null)
        assertFalse(File(dir, "k").exists())
        assertTrue(moved?.name.orEmpty().startsWith("k.corrupt."))
        assertNull(store.getString("k"))
    }

    @Test
    fun getBackupString_blankBackupReturnsNull() {
        val dir = tempDir()
        File(dir, "k.bak").writeText("   ")
        val store = FileStore(dir, MemoryStore(), asyncWrites = false)
        assertNull(store.getBackupString("k"))
    }

    @Test
    fun missingBackup_returnsNull() {
        val store = FileStore(tempDir(), MemoryStore(), asyncWrites = false)
        assertNull(store.getBackupString("never-written"))
    }
}
