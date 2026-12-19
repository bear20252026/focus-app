package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A3 主线闭环证据：六条主流程在状态层真改数据（不是只按压缩放），外加未接入入口的提示触发断言。
 * 纯 JVM：内存存储 + 固定时钟，不依赖 Android Context / 设备。
 */
class InteractionLoopTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun createTask_addsTaskToListAndPersists() {
        val store = MemoryStore()
        val st = AppState(store, clock())

        val t = st.create("写周报", "周五前交", estMin = 30)

        assertEquals(1, st.tasks.size)
        assertEquals(1, st.count(TaskKind.ALL))
        assertEquals("写周报", st.taskById(t.id)?.title)
        assertEquals(30, st.taskById(t.id)?.minutes)

        // 冷启动重建后仍在（真落库，不是内存临时态）。
        val restored = AppState(store, clock())
        assertEquals(1, restored.tasks.size)
    }

    @Test
    fun completeTask_flipsDoneAndMovesCount() {
        val st = AppState(clock())
        val t = st.create("读一章书")

        st.complete(t.id)
        assertTrue(checkNotNull(st.taskById(t.id)).done)
        assertEquals(1, st.count(TaskKind.DONE))
        assertEquals(0, st.count(TaskKind.TODAY))

        st.uncomplete(t.id)
        assertFalse(checkNotNull(st.taskById(t.id)).done)
    }

    @Test
    fun deleteTask_movesToRecycleBin() {
        val st = AppState(clock())
        val t = st.create("待删除")

        st.softDeleteTask(t.id)

        assertFalse(st.tasks.any { it.id == t.id })
        assertEquals(1, st.deleted.size)
        assertEquals(t.id, st.deleted.first().id)
    }

    @Test
    fun restoreTask_bringsBackFromBin() {
        val st = AppState(clock())
        val t = st.create("待恢复")
        st.softDeleteTask(t.id)

        st.restoreTask(t.id)

        assertTrue(st.tasks.any { it.id == t.id })
        assertEquals(0, st.deleted.size)
    }

    @Test
    fun purgeTask_removesFromBinPermanently() {
        val st = AppState(clock())
        val t = st.create("彻底删除")
        st.softDeleteTask(t.id)

        st.purgeTask(t.id)

        assertEquals(0, st.deleted.size)
        assertEquals(0, st.tasks.size)
    }

    @Test
    fun switchLanguage_persistsAcrossColdStart() {
        val store = MemoryStore()
        val a = AppState(store, clock())
        a.setLang(Lang.EN)
        assertEquals(Lang.EN, a.lang)

        val b = AppState(store, clock())
        assertEquals(Lang.EN, b.lang)
    }

    @Test
    fun switchTheme_persistsAcrossColdStart() {
        val store = MemoryStore()
        val a = AppState(store, clock())
        a.setTheme(3)
        assertEquals(3, a.themeIndex)

        val b = AppState(store, clock())
        assertEquals(3, b.themeIndex)
        assertEquals(AccentColors.ALL[3].palette.accent, b.palette.accent)
    }

    @Test
    fun hint_firesForNotWiredEntryAndClears() {
        val st = AppState(clock())
        assertNull(st.hint)

        st.showHint("subscription")
        assertEquals("subscription", st.hint)

        st.showHint("icloud")
        assertEquals("icloud", st.hint)

        st.clearHint()
        assertNull(st.hint)
    }
}
