package com.focus.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.data.local.SettingsDataStore
import com.focus.app.domain.model.FocusSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** R34：损坏 DataStore / 非法字段 / 首次读盘失败必须回退默认值，绝不从后台流抛异常杀进程。 */
@RunWith(AndroidJUnit4::class)
class StartupResilienceInstrumentedTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun corruptDataStoreFile_replacedWithDefaults_noCrash() = runBlocking {
        val name = "r34_corrupt_${System.nanoTime()}"
        val dir = File(ctx.filesDir, "datastore").apply { mkdirs() }
        File(dir, "$name.preferences_pb").writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x7F, 0x42, 0x13, 0x37))
        val store = SettingsDataStore(ctx, name)
        val s = store.settings.first()
        assertEquals(FocusSettings.DEFAULT_ACCENT_HEX, s.accentHex)
        assertEquals(0, s.appIcon)
        assertEquals(false, s.onboarded)
        // 损坏文件被替换后仍可正常写入 / 读取。
        store.update { it.copy(accentHex = "#7E17ED", appIcon = 2) }
        val after = store.settings.first()
        assertEquals("#7E17ED", after.accentHex)
        assertEquals(2, after.appIcon)
    }

    @Test
    fun malformedAccentAndOutOfRangeFields_fallBackToSafeDefaults() = runBlocking {
        val store = SettingsDataStore(ctx, "r34_fields_${System.nanoTime()}")
        store.update {
            it.copy(accentHex = "garbage", appIcon = 99, onboardStep = 99, shortBreakMin = -5, dailyGoal = 0)
        }
        val s = store.settings.first()
        assertEquals(FocusSettings.DEFAULT_ACCENT_HEX, s.accentHex)
        assertEquals(2, s.appIcon)
        assertEquals(2, s.onboardStep)
        assertEquals(1, s.shortBreakMin)
        assertEquals(1, s.dailyGoal)
        assertTrue(Regex("#[0-9A-F]{6}").matches(s.accentHex))
    }
}
