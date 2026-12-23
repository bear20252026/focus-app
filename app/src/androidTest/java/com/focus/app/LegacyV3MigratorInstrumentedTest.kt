package com.focus.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.data.local.FocusDatabase
import com.focus.app.data.local.LegacyV3Migrator
import com.focus.app.data.local.SettingsDataStore
import com.focus.app.domain.model.FocusSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * WO-3 迁移器 instrumented 回归：旧 v3 任务 / 回收站 / 记录 / 设置 / 检查点
 * 无损导入 Room + DataStore；旧目录先备份；重复运行幂等不重复导入。
 */
@RunWith(AndroidJUnit4::class)
class LegacyV3MigratorInstrumentedTest {

    private lateinit var ctx: Context
    private lateinit var db: FocusDatabase
    private lateinit var settingsDataStore: SettingsDataStore

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("test_migrate.db")
        // 清空 DataStore 与旧遗留目录，保证每个用例独立。
        File(ctx.filesDir, "datastore").deleteRecursively()
        File(ctx.filesDir, "focus").deleteRecursively()
        File(ctx.filesDir, "focus_backup_v3").deleteRecursively()
        db = Room.databaseBuilder(ctx, FocusDatabase::class.java, "test_migrate.db")
            .allowMainThreadQueries()
            .build()
        // 唯一名避免进程内 DataStore 单例跨用例串扰。
        settingsDataStore = SettingsDataStore(ctx, "mig_test_${System.nanoTime()}")
    }

    @Test
    fun legacyV3Data_importsLosslesslyIntoRoomAndDataStore() = runBlocking {
        writeLegacyFiles()
        writeLegacyPrefs()

        val migrator = LegacyV3Migrator(ctx, db, settingsDataStore)
        migrator.migrate()
        org.junit.Assert.assertNull("migration must not throw: ${migrator.lastError}", migrator.lastError)

        val tasks = db.taskDao().getActive()
        assertEquals(1, tasks.size)
        val task = tasks.first()
        assertEquals("t1", task.id)
        assertEquals("写报告", task.title)
        assertEquals(25, task.minutes)
        assertEquals(3, task.segments)

        val deleted = db.taskDao().getDeletedAll()
        assertEquals(1, deleted.size)
        assertEquals("t2", deleted.first().id)

        val records = db.activityDao().getAll()
        assertEquals(1, records.size)
        assertEquals("focus", records.first().kind)

        val settings = settingsDataStore.settings.first()
        assertEquals("#7E17ED", settings.accentHex)
        assertEquals(4, settings.dailyGoal)
        assertEquals(1, settings.weekStart)
        assertTrue(settings.notifications)

        val checkpoint = settingsDataStore.checkpoint().first()
        assertTrue(checkpoint?.contains("phaseIndex") == true)

        // 旧目录备份存在且保留原始遗留数据。
        val backup = File(ctx.filesDir, "focus_backup_v3")
        assertTrue(backup.exists())
        val backupTasks = File(backup, "tasks")
        assertTrue(backupTasks.exists())
        assertTrue(backupTasks.readText().contains("写报告"))
    }

    @Test
    fun secondRun_isIdempotent_noDuplicates() = runBlocking {
        writeLegacyFiles()
        writeLegacyPrefs()

        val migrator = LegacyV3Migrator(ctx, db, settingsDataStore)
        migrator.migrate()
        migrator.migrate()
        org.junit.Assert.assertNull("migration must not throw: ${migrator.lastError}", migrator.lastError)

        assertEquals(1, db.taskDao().getActive().size)
        assertEquals(1, db.taskDao().getDeletedAll().size)
        assertEquals(1, db.activityDao().getAll().size)
    }

    @Test
    fun r31FileStoreSettings_andCorruptAccent_areMigratedSafely() = runBlocking {
        // R31 生产用 files/focus/<key>（FileStore），不是 SharedPreferences("focus")。
        val dir = File(ctx.filesDir, "focus").apply { mkdirs() }
        File(dir, "themeHex").writeText("GARBAGE-HEX")
        File(dir, "themeMode").writeText("DARK")
        File(dir, "appIcon").writeText("2")
        File(dir, "onboarded").writeText("true")
        File(dir, "onboardStep").writeText("2")
        File(dir, "goal").writeText("6")
        File(dir, "weekStart").writeText("2")
        File(dir, "notifications").writeText("false")
        File(dir, "lang").writeText("ZH")
        // 主文件缺失时回退 R31 的 .bak，且损坏 accent 必须回退默认蓝而非落入 DataStore。
        File(dir, "themeHex.bak").writeText("#7E17ED")
        File(dir, "appIcon.bak").writeText("2")

        val migrator = LegacyV3Migrator(ctx, db, settingsDataStore)
        migrator.migrate()
        org.junit.Assert.assertNull("migration must not throw: ${migrator.lastError}", migrator.lastError)

        val s = settingsDataStore.settings.first()
        assertEquals(FocusSettings.DEFAULT_ACCENT_HEX, s.accentHex)
        assertEquals(com.focus.app.domain.model.ThemeMode.DARK, s.themeMode)
        assertEquals(2, s.appIcon)
        assertTrue(s.onboarded)
        assertEquals(2, s.onboardStep)
        assertEquals(6, s.dailyGoal)
        assertEquals(2, s.weekStart)
        assertEquals(false, s.notifications)
        assertEquals(com.focus.app.domain.model.Lang.ZH, s.lang)
    }

    @Test
    fun r31FileStore_validAccentFromMainFile_winsOverBackup() = runBlocking {
        val dir = File(ctx.filesDir, "focus").apply { mkdirs() }
        File(dir, "themeHex").writeText("#E0406A")
        File(dir, "themeHex.bak").writeText("#7E17ED")
        File(dir, "appIcon").writeText("1")
        val migrator = LegacyV3Migrator(ctx, db, settingsDataStore)
        migrator.migrate()
        org.junit.Assert.assertNull(migrator.lastError)
        val s = settingsDataStore.settings.first()
        assertEquals("#E0406A", s.accentHex)
        assertEquals(1, s.appIcon)
    }

    private fun writeLegacyFiles() {
        val dir = File(ctx.filesDir, "focus")
        dir.mkdirs()
        File(dir, "tasks").writeText(
            """[{"id":"t1","title":"写报告","note":"周报","due":"2026-12-20","segments":3,"minutes":25,"plannedMinutes":50,"done":false}]""",
        )
        File(dir, "deleted").writeText(
            """[{"id":"t2","title":"旧任务","whenLabel":"2026-12-01","snapshot":{"id":"t2","title":"旧任务","segments":1,"minutes":20}}]""",
        )
        File(dir, "records").writeText(
            """[{"id":"r1","kind":"focus","taskId":"t1","startMs":1765600000000,"endMs":1765601500000,"sec":1500}]""",
        )
        File(dir, "timer").writeText("""{"phaseIndex":1,"totalSec":1500,"running":false,"taskId":"t1"}""")
    }

    private fun writeLegacyPrefs() {
        val prefs = ctx.getSharedPreferences("focus", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("themeHex", "#7E17ED")
            .putInt("goal", 4)
            .putInt("weekStart", 1)
            .putBoolean("notifications", true)
            .apply()
    }
}
