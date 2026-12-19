package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * R31 #6：[FileStore.flushAsync] 异步排空回归。
 * 不阻塞调用线程；待写值经单线程 IO 队列最终落盘。
 */
class R31StoreFlushTest {

    private fun tempDir(): File = Files.createTempDirectory("r31-flush").toFile()

    @Test
    fun flushAsync_drainsQueuedWriteToDisk() {
        val dir = tempDir()
        val store = FileStore(dir, MemoryStore(), asyncWrites = true)
        store.putString("k", "async-value")

        // 投递异步排空，调用方不等待。
        FileStore.flushAsync()

        val target = File(dir, "k")
        var onDisk = ""
        var settled = false
        repeat(40) {
            if (target.exists()) {
                onDisk = target.readText()
                if (onDisk == "async-value") { settled = true; return@repeat }
            }
            Thread.sleep(50)
        }
        assertTrue("异步排空后磁盘未落盘最新值", settled)
        assertEquals("async-value", onDisk)
    }

    @Test
    fun flushAsync_pendingLatestValueWinsOverQueuedOlder() {
        val dir = tempDir()
        val store = FileStore(dir, MemoryStore(), asyncWrites = true)
        store.putString("k", "older")
        store.putString("k", "newest")
        FileStore.flushAsync()

        val target = File(dir, "k")
        var settled = false
        repeat(40) {
            if (target.exists() && target.readText() == "newest") { settled = true; return@repeat }
            Thread.sleep(50)
        }
        assertTrue(settled)
        assertEquals("newest", target.readText())
    }
}
