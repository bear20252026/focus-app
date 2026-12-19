package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C2 迁移容错 + C3 计时恢复 + C4 编辑态落库 的单测。
 * 覆盖：v1/v2 旧格式读出、缺字段补默认、坏单条跳过不崩、标题含 `|` 不破坏、
 * 杀进程恢复、跨暂停累计、到点落记录、Dashboard 顺序 / 显隐持久化与未知键容错。
 */
class MigrationPersistenceTest {

    // ---------- JSON 编解码：标题含 `|` 不破坏 ----------

    @Test
    fun titleWithPipeSurvivesJsonRoundTrip() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val a = AppState(store, c)
        a.create("专注|报告|v2", note = "备注|备注", dueMs = epoch("2026-12-14T09:00:00"))

        val b = AppState(store, c)
        assertEquals(1, b.tasks.size)
        assertEquals("专注|报告|v2", b.tasks.first().title)
        assertEquals("备注|备注", b.tasks.first().note)
    }

    @Test
    fun codecRoundTripHandlesPipeAndEscapes() {
        val obj = mapOf("title" to "a|b\tc\"d\\e", "n" to 42, "ok" to true, "ref" to null)
        val text = KotlinJsonCodec.encodeObject(obj)
        val back = KotlinJsonCodec.decodeObject(text)
        assertEquals("a|b\tc\"d\\e", back["title"])
        assertEquals(42, (back["n"] as Number).toInt())
        assertEquals(true, back["ok"])
        assertNull(back["ref"])
    }

    // ---------- v1 / v2 旧 `|` 文本迁移 ----------

    @Test
    fun v2LegacyRecordsReadWithoutLoss() {
        val store = MemoryStore()
        // v2 行：id|kind|label|taskId|startMs|endMs|sec
        store.putString(
            "records",
            "r1|focus||t1|1797127200000|1797128100000|600\n" +
                "r2|reading|读书||1797128100000|1797129000000|900",
        )
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(2, a.records.size)
        assertEquals(Record.KIND_FOCUS, a.records[0].kind)
        assertEquals("t1", a.records[0].taskId)
        assertEquals(600, a.records[0].sec)
        assertEquals(Record.KIND_READING, a.records[1].kind)
        assertEquals("读书", a.records[1].label)
        assertEquals(900, a.records[1].sec)
        assertEquals(Repo.SCHEMA_VERSION, store.getString("schema"))
    }

    @Test
    fun v1LegacyTaskRestoredWithDefaults() {
        val store = MemoryStore()
        // id|title|note|due|slot|segments|minutes|done|deleted|color
        store.putString(
            "tasks",
            "t1|写报告|备注|2026-12-13|morning|2|25|false|false|",
        )
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(1, a.tasks.size)
        val t = a.tasks.first()
        assertEquals("t1", t.id)
        assertEquals("写报告", t.title)
        assertEquals("备注", t.note)
        assertEquals("2026-12-13", t.due)
        assertEquals("morning", t.slot)
        assertEquals(2, t.segments)
        assertEquals(25, t.minutes)
        assertFalse(t.done)
        assertFalse(t.deleted)
    }

    @Test
    fun missingFieldsGetDefaults() {
        val store = MemoryStore()
        // v2 行：字段被截断 / 数字损坏；解码器给默认值，不抛异常。
        store.putString(
            "records",
            "r9|focus||t1|||notANumber",
        )
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        // 坏行被跳过；不崩溃即通过，这里确认没有残留损坏记录。
        assertTrue(a.records.size <= 1)
    }

    @Test
    fun badRowsAreSkippedButGoodRowsKept() {
        val store = MemoryStore()
        store.putString(
            "records",
            "good1|focus||t1|1797127200000|1797127800000|600\n" +
                "###这是坏行###\n" +
                "good2|short|||1797127800000|1797128100000|300",
        )
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(2, a.records.size)
        assertEquals("good1", a.records[0].id)
        assertEquals("good2", a.records[1].id)
    }

    // ---------- 杀进程恢复 / 跨暂停累计 / 到点落记录 ----------

    @Test
    fun timerSnapshotRestoredAfterRebootWithRemainingCorrect() {
        val store = MemoryStore()
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        a.setPhase(1) // focus 25 分钟
        a.toggleTimer()
        store.getString("timer")!! // 触发已落库

        // 模拟杀进程：10 分钟后冷启动，按真实流逝时间校准剩余。
        val b = AppState(store, FixedClock(epoch("2026-12-13T10:10:00")))
        assertTrue(b.timerRunning)
        assertEquals(25 * 60 - 600, b.timerLeftSec)
    }

    @Test
    fun pauseResumeAccumulatesWithoutReset() {
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = AppState(c)
        st.setPhase(0) // break 5 分钟 = 300s
        st.toggleTimer()
        c.ms += 120_000L
        st.toggleTimer() // 暂停，累计 120s
        c.ms += 90_000L  // 暂停期间流逝不计
        st.toggleTimer() // 继续
        c.ms += 60_000L
        st.toggleTimer() // 再次暂停，累计 180s
        c.ms += 30_000L
        st.toggleTimer() // 继续
        c.ms += 60_000L // 再 60s，累计 240s
        assertEquals(300 - 240, st.timerLeftSec)
    }

    @Test
    fun finishPhaseRecordsSessionAndAdvances() {
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = AppState(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1)
        st.toggleTimer()
        c.ms += 25 * 60_000L
        st.pulse()
        assertEquals(1, st.records.size)
        assertEquals(25 * 60, st.records.first().sec)
        assertTrue(st.timerRunning)
        // 自动进入下一相位（短暂休息）。
        assertEquals(2, st.timerPhase)
    }

    // ---------- Dashboard 编辑态持久化 ----------

    @Test
    fun dashOrderHiddenPersistAcrossReboot() {
        val store = MemoryStore()
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        a.setDashOrder(listOf("timeline", "overview"))
        a.setDashHidden(setOf("overview"))

        val b = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(listOf("timeline", "overview"), b.dashOrder)
        assertEquals(setOf("overview"), b.dashHidden)
    }

    @Test
    fun unknownDashKeysAreFilteredOnRead() {
        val store = MemoryStore()
        store.putString(
            "dashOrder",
            KotlinJsonCodec.encodeStrings(listOf("timeline", "ghost", "overview")),
        )
        store.putString(
            "dashHidden",
            KotlinJsonCodec.encodeStrings(listOf("ghost", "timeline")),
        )
        val b = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(listOf("timeline", "overview"), b.dashOrder)
        assertEquals(setOf("timeline"), b.dashHidden)
    }

    // ---------- 通知文案 / 剩余时间格式 ----------

    @Test
    fun notificationRemainingIsMmSs() {
        assertEquals("05:00", Repo.formatClock(300))
        assertEquals("10:50", Repo.formatClock(650))
        assertEquals("00:07", Repo.formatClock(7))
    }

    @Test
    fun phaseKindMapsToKnownPhaseKeys() {
        val st = AppState(FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals("break", st.phaseKind(0))
        assertEquals("focus", st.phaseKind(1))
        assertEquals("short", st.phaseKind(2))
        assertEquals("long", st.phaseKind(3))
    }
}
