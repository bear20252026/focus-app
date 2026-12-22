package com.focus.app.ui.navigation

import com.focus.app.core.LocaleHelper
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.TaskKind
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 类型安全路由契约（WO-6）：tab 归属、栈空兜底、序列化往返与语言标签映射。
 * 纯 JVM，不依赖 Compose / Android 回退栈。
 */
class FocusRouteTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `root tabs are tab routes and map to NavTab`() {
        assertTrue(FocusRoute.Dashboard.isTab())
        assertTrue(FocusRoute.Tasks.isTab())
        assertTrue(FocusRoute.Activity.isTab())

        assertEquals(NavTab.DASHBOARD, FocusRoute.Dashboard.tab())
        assertEquals(NavTab.TASKS, FocusRoute.Tasks.tab())
        assertEquals(NavTab.ACTIVITY, FocusRoute.Activity.tab())
    }

    @Test
    fun `detail and sheet routes are not tab routes`() {
        assertFalse(FocusRoute.Settings.isTab())
        assertFalse(FocusRoute.Search.isTab())
        assertFalse(FocusRoute.Appearance.isTab())
        assertFalse(FocusRoute.Accent.isTab())
        assertFalse(FocusRoute.YearOverview.isTab())
        assertFalse(FocusRoute.ActivityAdd.isTab())
        assertFalse(FocusRoute.ActivityShare.isTab())
        assertFalse(FocusRoute.Onboarding.isTab())
        assertFalse(FocusRoute.TaskList(TaskKind.TODAY).isTab())
        assertFalse(FocusRoute.TaskDetail("t1").isTab())
    }

    @Test
    fun `task list belongs to tasks tab but is not itself a root tab`() {
        assertEquals(NavTab.TASKS, FocusRoute.TaskList(TaskKind.DUE).tab())
        assertNull(FocusRoute.Settings.tab())
        assertNull(FocusRoute.Search.tab())
    }

    @Test
    fun `fallback collapses task list to tasks root and leaves others null`() {
        assertEquals(FocusRoute.Tasks, fallbackRoute(FocusRoute.TaskList(TaskKind.DELETED)))
        assertNull(fallbackRoute(FocusRoute.Dashboard))
        assertNull(fallbackRoute(FocusRoute.Settings))
        assertNull(fallbackRoute(FocusRoute.TaskDetail("x")))
    }

    @Test
    fun `task list route serializes and decodes round trip`() {
        val route: FocusRoute = FocusRoute.TaskList(TaskKind.DONE)
        val encoded = json.encodeToString(FocusRoute.serializer(), route)
        val decoded = json.decodeFromString(FocusRoute.serializer(), encoded)
        assertEquals(route, decoded)
    }

    @Test
    fun `task detail route with null drafts serializes and decodes round trip`() {
        val route: FocusRoute = FocusRoute.TaskDetail(taskId = null, isNew = true, dueSeed = "2026-12-22")
        val encoded = json.encodeToString(FocusRoute.serializer(), route)
        val decoded = json.decodeFromString(FocusRoute.serializer(), encoded)
        assertEquals(route, decoded)
    }

    @Test
    fun `task detail route with existing id round trips`() {
        val route: FocusRoute = FocusRoute.TaskDetail(taskId = "42", isNew = false)
        val encoded = json.encodeToString(FocusRoute.serializer(), route)
        val decoded = json.decodeFromString(FocusRoute.serializer(), encoded)
        assertEquals(route, decoded)
    }

    @Test
    fun `language tag maps zh en and blank for system`() {
        assertEquals("zh-CN", LocaleHelper.languageTag(Lang.ZH))
        assertEquals("en", LocaleHelper.languageTag(Lang.EN))
        assertEquals("", LocaleHelper.languageTag(Lang.SYSTEM))
    }

    @Test
    fun `nav tab and act sheet enums carry expected entries`() {
        assertEquals(3, NavTab.entries.size)
        assertEquals(listOf(ActSheet.NONE, ActSheet.ADD, ActSheet.SHARE), ActSheet.entries)
    }
}
