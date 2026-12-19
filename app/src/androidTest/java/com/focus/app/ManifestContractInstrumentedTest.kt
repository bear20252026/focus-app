package com.focus.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 仪器化回归：Manifest 组件契约（issue #11 测试层补口）。
 *
 * 守护容易在重构 / 合并中被改坏的声明：
 *  - 分享降级 FileProvider 必须以 `<package>.fileprovider` 为 authority、非导出、授予 URI 权限，
 *    否则 persistShareImageToCache 产出的 content:// URI 在真机上无法被接收方读取；
 *  - TimerService 必须注册且非导出，前台服务类型为 specialUse（pomodoro-timer）。
 *
 * 只读 PackageManager 已合并的 Manifest 元数据，不启动服务、不落库。
 */
@RunWith(AndroidJUnit4::class)
class ManifestContractInstrumentedTest {

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun fileProviderRegisteredWithExpectedAuthorityAndIsNotExported() {
        val pm = ctx.packageManager
        val authority = "${ctx.packageName}.fileprovider"
        val info = pm.resolveContentProvider(authority, PackageManager.GET_META_DATA)
        assertNotNull("未注册 FileProvider authority=$authority", info)
        assertEquals(authority, info!!.authority)
        assertFalse("FileProvider 不得导出", info.exported)
        assertTrue("FileProvider 必须授予 URI 权限", info.grantUriPermissions)
    }

    @Test
    fun timerServiceRegisteredAndNotExported() {
        val pm = ctx.packageManager
        val cn = ComponentName(ctx, TimerService::class.java)
        val info = try {
            pm.getServiceInfo(cn, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            throw AssertionError("TimerService 未在 Manifest 注册: ${cn.toShortString()}", e)
        }
        assertFalse("TimerService 不得导出", info.exported)
        // foregroundServiceType = specialUse（ContextInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE = 1<<30 = 1073741824）。
        val specialUse = 1 shl 30
        assertEquals("TimerService 前台类型应为 specialUse", specialUse, info.foregroundServiceType)
    }
}
