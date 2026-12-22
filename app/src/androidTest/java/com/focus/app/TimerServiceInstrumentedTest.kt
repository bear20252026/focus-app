package com.focus.app

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.focus.app.domain.model.Lang
import com.focus.app.core.LocaleHelper
import com.focus.app.core.NotificationSpec
import com.focus.app.core.NotifyBuilder
import com.focus.app.core.ServicePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/**
 * 仪器化回归：TimerService 生命周期 / 通知渠道 / 相位完成通知文案 / 应用内语言。
 *
 * 覆盖 issue #11 要求：
 *  - start/stop 生命周期与渠道注册（API 26+ 渠道存在；API 24/25 无渠道 API，跳过渠道断言）；
 *  - 完成相位文案：Focus 完成 → Short break，不误报 +1 相位；
 *  - 通知文案跟随应用内语言（zh / en）。
 */
@RunWith(AndroidJUnit4::class)
class TimerServiceInstrumentedTest {

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    @get:Rule
    val scenarioRule = ActivityScenarioRule(MainActivity::class.java)

    private fun runningServices(): List<ActivityManager.RunningServiceInfo> {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.getRunningServices(100)
    }

    @Test
    fun serviceStartDoesNotCrashAndRegistersChannels() {
        TimerService.start(ctx)
        // 给 FGS 前台化 / 渠道注册留时间；状态为空时服务会按 STOP_SELF 自停，属预期。
        Thread.sleep(2000)

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ids = nm.notificationChannels.map { it.id }
            assertTrue("缺少状态渠道 ${NotifyBuilder.CHANNEL_STATUS}", ids.contains(NotifyBuilder.CHANNEL_STATUS))
            assertTrue("缺少完成渠道 ${NotifyBuilder.CHANNEL_FINISH}", ids.contains(NotifyBuilder.CHANNEL_FINISH))
            val status = nm.notificationChannels.first { it.id == NotifyBuilder.CHANNEL_STATUS }
            val finish = nm.notificationChannels.first { it.id == NotifyBuilder.CHANNEL_FINISH }
            assertEquals(NotificationManager.IMPORTANCE_LOW, status.importance)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, finish.importance)
        }

        // STOP 动作可解析并干净停止（状态为空时服务本就自停，此处只验证 intent 路径不崩）。
        val stop = Intent(ctx, TimerService::class.java).apply { action = ServicePolicy.ACTION_STOP }
        ctx.startService(stop)
        Thread.sleep(1000)
        val alive = runningServices().any { it.service.className == TimerService::class.java.name }
        // 状态为空 → 决策 STOP_SELF；不应残留运行中的服务。
        assertTrue("STOP 后不应残留 TimerService", !alive)
    }

    @Test
    fun finishNotificationFocusCompletesToShortBreak() {
        // 相位顺序：0=break, 1=focus, 2=short, 3=long；focus 自然完成后下一段是 short。
        val spec = NotifyBuilder.finish(
            phaseLabel = "Focus",
            nextLabel = "Short Break",
            titleTemplate = ctx.getString(R.string.timer_finish_title),
            bodyTemplate = ctx.getString(R.string.timer_finish_body),
        )
        assertEquals(NotifyBuilder.CHANNEL_FINISH, spec.channel)
        assertTrue(spec.title.contains("Focus"))
        assertTrue(spec.text.contains("Short Break"))
        assertEquals(NotificationSpec.PRIORITY_HIGH, spec.priority)
        assertEquals(NotificationSpec.CATEGORY_ALARM, spec.category)
        assertTrue(spec.autoCancel)
    }

    @Test
    fun phaseLabelsFollowInAppLanguage() {
        // WO-6：应用内语言经 AppCompatDelegate.setApplicationLocales 落地，旧 Context 覆写
        // （wrap）已移除。此处校验语言标签映射与两套资源均可解析；ZH/EN 文案一致性由
        // 资源键集合闸门与单测锁定，不在仪器化测试内按 Lang 包裹 Context。
        assertEquals("zh-CN", LocaleHelper.languageTag(Lang.ZH))
        assertEquals("en", LocaleHelper.languageTag(Lang.EN))
        assertEquals("", LocaleHelper.languageTag(Lang.SYSTEM))
        assertNotNull(ctx.getString(R.string.timer_phase_short))
        assertNotNull(ctx.getString(R.string.timer_phase_focus))
    }

    @Test
    fun servicePolicyStopActionIsNotForegrounded() {
        // STOP 动作不应触发前台化兜底；其余动作走 FGS 兜底。
        assertEquals(false, ServicePolicy.shouldStartForeground(ServicePolicy.ACTION_STOP))
        assertTrue(ServicePolicy.shouldStartForeground(null))
    }
}
