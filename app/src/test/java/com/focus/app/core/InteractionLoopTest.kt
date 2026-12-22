package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import com.focus.app.domain.model.Lang
import com.focus.app.ui.theme.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A3 主线闭环证据：六条主流程在状态层真改数据（不是只按压缩放），外加未接入入口的提示触发断言。
 * 纯 JVM：内存状态 + 固定时钟，不依赖 Android Context / 设备；跨冷启动持久化由领域仓库承担。
 */
class InteractionLoopTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun createTask_addsTaskToList() {
        val st = SessionHarness(clock())

        val t = st.create("写周报", "周五前交", estMin = 30)

        assertEquals(1, st.tasks.size)
        assertEquals(1, st.count(TaskKind.ALL))
        assertEquals("写周报", st.taskById(t.id)?.title)
        assertEquals(30, st.taskById(t.id)?.minutes)
    }

    @Test
    fun completeTask_flipsDoneAndMovesCount() {
        val st = SessionHarness(clock())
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
        val st = SessionHarness(clock())
        val t = st.create("待删除")

        st.softDeleteTask(t.id)

        assertFalse(st.tasks.any { it.id == t.id })
        assertEquals(1, st.deleted.size)
        assertEquals(t.id, st.deleted.first().id)
    }

    @Test
    fun restoreTask_bringsBackFromBin() {
        val st = SessionHarness(clock())
        val t = st.create("待恢复")
        st.softDeleteTask(t.id)

        st.restoreTask(t.id)

        assertTrue(st.tasks.any { it.id == t.id })
        assertEquals(0, st.deleted.size)
    }

    @Test
    fun purgeTask_removesFromBinPermanently() {
        val st = SessionHarness(clock())
        val t = st.create("彻底删除")
        st.softDeleteTask(t.id)

        st.purgeTask(t.id)

        assertEquals(0, st.deleted.size)
        assertEquals(0, st.tasks.size)
    }

    @Test
    fun switchLanguage_reflectedInMemory() {
        val a = SessionHarness(clock())
        a.setLang(Lang.EN)
        assertEquals(Lang.EN, a.lang)
    }

    @Test
    fun switchTheme_reflectedInMemory() {
        val a = SessionHarness(clock())
        a.setTheme(3)
        assertEquals(3, a.themeIndex)
        assertEquals(AccentColors.ALL[3].accentColor, AccentColors.ALL[a.themeIndex].accentColor)
    }

    @Test
    fun hint_firesForNotWiredEntryAndClears() {
        val st = SessionHarness(clock())
        assertNull(st.hint)

        st.showHint("subscription")
        assertEquals("subscription", st.hint)

        st.showHint("icloud")
        assertEquals("icloud", st.hint)

        st.clearHint()
        assertNull(st.hint)
    }
}
