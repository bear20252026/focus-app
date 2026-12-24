package com.focus.app.ui.feature.onboarding

import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.SettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * OnboardingSession Finish 契约回归（R35）：
 *  - Finish 进行中到达的预览事件绝不能让 DataStore appIcon 与切到的桌面 alias 不一致；
 *  - 并发 / 连点 Finish 只执行一次切 alias；
 *  - 预览尚未落盘就重建会话（SavedStateHandle 恢复 latestIcon）仍按用户最后所选图标完成；
 *  - 切 alias 之前必须先完成 appIcon 与 onboarded=true 持久化（切 alias 杀 Activity 后冷启直达 Dashboard）。
 */
class OnboardingSessionFinishTest {

    private class HookRepo(
        private val inner: FakeSettingsRepository = FakeSettingsRepository(),
        private val events: MutableList<String> = mutableListOf(),
    ) : SettingsRepository by inner {
        override val settings: StateFlow<FocusSettings> get() = inner.settings

        override suspend fun updateAppIcon(index: Int) {
            inner.updateAppIcon(index)
            events.add("icon:$index")
        }

        override suspend fun markOnboarded() {
            inner.markOnboarded()
            events.add("onboarded")
        }
    }

    @Test
    fun previewDuringFinish_cannotDesyncPersistedIconFromAppliedAlias() = runTest {
        val repo = HookRepo()
        val aliasGate = CompletableDeferred<Unit>()
        val applied = mutableListOf<Int>()
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        val session = OnboardingSession(
            settingsRepo = repo,
            scope = scope,
            applyAlias = { icon ->
                applied.add(icon)
                aliasGate.await()
                true
            },
        )

        session.previewIcon(2)
        runCurrent()
        val finishJob = async { session.finish(fallbackIcon = 0) }
        runCurrent()

        // Finish 已写入目标图标并挂起在切 alias 阶段时，又到达一个预览点击事件。
        session.previewIcon(1)
        advanceUntilIdle()
        aliasGate.complete(Unit)
        assertTrue(finishJob.await().executed)
        advanceUntilIdle()

        assertEquals(listOf(2), applied)
        assertEquals(2, repo.settings.value.appIcon)
        assertTrue(repo.settings.value.onboarded)
        scope.cancel()
    }

    @Test
    fun concurrentFinish_invokesAliasSwitchOnlyOnce() = runTest {
        val repo = HookRepo()
        val applied = mutableListOf<Int>()
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        val session = OnboardingSession(
            settingsRepo = repo,
            scope = scope,
            applyAlias = { icon -> applied.add(icon); true },
        )
        session.previewIcon(1)
        runCurrent()

        val results = listOf(
            async { session.finish(fallbackIcon = 0) },
            async { session.finish(fallbackIcon = 0) },
        ).awaitAll()
        advanceUntilIdle()

        assertEquals(1, results.count { it.executed })
        assertEquals(listOf(1), applied)
        scope.cancel()
    }

    @Test
    fun restoredLatestIcon_survivesRecreationBeforePreviewWriteLanded() = runTest {
        val repo = HookRepo()
        val firstScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        var savedIcon: Int? = null
        val first = OnboardingSession(
            settingsRepo = repo,
            scope = firstScope,
            applyAlias = { true },
            onLatestIconSaved = { savedIcon = it },
        )
        first.previewIcon(2)
        // 预览协程尚未被调度（StandardTestDispatcher 未放行），2 还在通道里未落盘，旧 VM 销毁。
        assertEquals(0, repo.settings.value.appIcon)
        assertEquals(2, savedIcon)
        firstScope.cancel()

        val applied = mutableListOf<Int>()
        val secondScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        val restored = OnboardingSession(
            settingsRepo = repo,
            scope = secondScope,
            applyAlias = { icon -> applied.add(icon); true },
            initialLatestIcon = savedIcon,
        )
        val job = async { restored.finish(fallbackIcon = repo.settings.value.appIcon) }
        advanceUntilIdle()

        assertTrue(job.await().executed)
        assertEquals(2, repo.settings.value.appIcon)
        assertEquals(listOf(2), applied)
        secondScope.cancel()
    }

    @Test
    fun finish_persistsIconAndOnboardedBeforeApplyingAlias() = runTest {
        val events = mutableListOf<String>()
        val repo = HookRepo(events = events)
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        val session = OnboardingSession(
            settingsRepo = repo,
            scope = scope,
            applyAlias = { icon ->
                assertTrue("切 alias 前 appIcon 必须已落盘", repo.settings.value.appIcon == icon)
                assertTrue("切 alias 前 onboarded 必须已落盘", repo.settings.value.onboarded)
                events.add("alias:$icon")
                true
            },
        )
        session.previewIcon(2)
        runCurrent()
        events.clear()

        val job = async { session.finish(fallbackIcon = 0) }
        advanceUntilIdle()

        assertTrue(job.await().executed)
        assertEquals(listOf("icon:2", "onboarded", "alias:2"), events)
        scope.cancel()
    }
}
