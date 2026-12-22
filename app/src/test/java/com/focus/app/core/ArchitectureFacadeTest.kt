package com.focus.app.core
import com.focus.app.domain.model.TaskKind
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.ActSheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import java.time.ZoneId
import org.junit.Test

/**
 * R29-E 架构拆分后的核心行为回归（纯 JVM，MemoryStore + FixedClock）。
 *
 * 覆盖：
 * - A-03：未注册外壳桥接时走内部兜底桥，活动弹层态自洽、不崩；注册后委托到外壳桥；
 * - 导航域 facade：push / pop / backStack / 路由委托语义；
 * - 会话 UI 态：排序默认值、引导步序、业务提示；
 * - B-13：`isoDate(ms, zone)` 按显式时区折算，跨时区日期可不同。
 */
class ArchitectureFacadeTest {

    private fun state(): SessionHarness {
        return SessionHarness(FixedClock(epoch("2026-12-13T10:00:00")), onboarded = true)
    }

    /** A-03：未注册桥接时，兜底桥承载活动弹层态；打开 / 关闭 / 可返回判定自洽，不被空指针打断。 */
    @Test
    fun fallbackBridge_actSheetOpenClose_persistsLocally() {
        val st = state()
        assertNull(st.overlayBridge)
        assertFalse(st.canGoBack())

        st.openActSheet(ActSheet.ADD)
        assertEquals(ActSheet.ADD, st.actSheet)
        assertTrue(st.canGoBack())

        st.closeActSheet()
        assertEquals(ActSheet.NONE, st.actSheet)
        assertFalse(st.canGoBack())
    }

    /** 注册外壳桥后，活动弹层读写委托到外壳桥，不再落到内部兜底桥。 */
    @Test
    fun registeredBridge_delegatesActSheetAndOverlay() {
        val st = state()
        val fake = FakeBridge()
        st.overlayBridge = fake
        assertSame(fake, st.overlayBridge)

        st.openActSheet(ActSheet.SHARE)
        assertEquals(ActSheet.SHARE, fake.actSheet())
        assertTrue(fake.hasOverlay())

        st.closeActSheet()
        assertEquals(ActSheet.NONE, fake.actSheet())
        assertFalse(fake.hasOverlay())
    }

    /** 导航域 facade：栈与路由委托；setTab 清栈。 */
    @Test
    fun navigator_delegatesStackAndRoute() {
        val st = state()
        st.setTab(FocusRoute.Tasks)
        st.push(FocusRoute.TaskList(TaskKind.TODAY))
        assertEquals(FocusRoute.TaskList(TaskKind.TODAY), st.route)
        assertEquals(1, st.backStackList.size)

        st.pop()
        assertEquals(FocusRoute.Tasks, st.route)
        assertTrue(st.backStackList.isEmpty())
        assertFalse(st.canGoBack())
    }

    /** 会话 UI 态：排序默认值、引导步序、提示写入 / 清空。 */
    @Test
    fun sessionUiState_sortOnboardHint() {
        val st = state()
        assertEquals(SortMode.MANUAL, st.sortFor(TaskKind.ALL))
        assertEquals(SortMode.EARLIEST, st.sortFor(TaskKind.TODAY))

        st.setSort(TaskKind.ALL, SortMode.EARLIEST)
        assertEquals(SortMode.EARLIEST, st.sortFor(TaskKind.ALL))

        st.setOnboardStep(2)
        assertEquals(2, st.onboardStep)

        assertNull(st.hint)
        st.showHint("focus")
        assertEquals("focus", st.hint)
        st.clearHint()
        assertNull(st.hint)
    }

    /** B-13：同一时刻按时区折算，跨时区落在不同日期。 */
    @Test
    fun isoDate_respectsProvidedZone() {
        val ms = epoch("2026-12-13T01:00:00")
        assertEquals("2026-12-13", LocaleHelper.isoDate(ms, ZoneId.of("Asia/Shanghai")))
        assertEquals("2026-12-12", LocaleHelper.isoDate(ms, ZoneId.of("America/Los_Angeles")))
    }

    /** 测试用外壳桥替身：内部只记活动弹层态。 */
    private class FakeBridge : OverlayBridge {
        private var sheet = ActSheet.NONE

        override fun hasOverlay(): Boolean = sheet != ActSheet.NONE

        override fun dismissTopmost(): Boolean {
            if (sheet == ActSheet.NONE) return false
            sheet = ActSheet.NONE
            return true
        }

        override fun actSheet(): ActSheet = sheet

        override fun openActSheet(sheet: ActSheet) { this.sheet = sheet }

        override fun closeActSheet() { sheet = ActSheet.NONE }
    }
}
