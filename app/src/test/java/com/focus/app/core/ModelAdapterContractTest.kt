package com.focus.app.core

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.DeletedTask as DomainDeletedTask
import com.focus.app.domain.model.Lang as DomainLang
import com.focus.app.domain.model.Task as DomainTask
import com.focus.app.domain.model.ThemeMode as DomainThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * core 内存模型 ↔ 领域模型适配器双向搬运契约（纯 JVM）。
 *
 * 锁定字段不丢、空值保留、枚举名称对齐；适配器只做类型搬运，不夹带持久化 / 编解码。
 */
class ModelAdapterContractTest {

    @Test
    fun taskRoundtrip_preservesAllFields() {
        val core = Task(
            id = "t1", title = "写报告", note = "周报", due = "2026-12-20",
            slot = "morning", segments = 3, minutes = 25, plannedMinutes = 50,
            done = false, deleted = false, color = "#7E17ED",
        )
        val back = core.toDomain().toCore()

        assertEquals(core.id, back.id)
        assertEquals(core.title, back.title)
        assertEquals(core.note, back.note)
        assertEquals(core.due, back.due)
        assertEquals(core.slot, back.slot)
        assertEquals(core.segments, back.segments)
        assertEquals(core.minutes, back.minutes)
        assertEquals(core.plannedMinutes, back.plannedMinutes)
        assertEquals(core.done, back.done)
        assertEquals(core.deleted, back.deleted)
        assertEquals(core.color, back.color)
    }

    @Test
    fun taskRoundtrip_preservesNulls() {
        val core = Task(id = "t2", title = "A")
        val back = core.toDomain().toCore()

        assertEquals("", back.note)
        assertNull(back.due)
        assertNull(back.slot)
        assertNull(back.color)
        assertEquals(0, back.segments)
        assertEquals(0, back.plannedMinutes)
    }

    @Test
    fun taskRoundtrip_doneAndDeletedFlagsRoundTrip() {
        val core = Task(id = "t3", title = "B", done = true, deleted = true)
        val back = core.toDomain().toCore()

        assertEquals(true, back.done)
        assertEquals(true, back.deleted)
    }

    @Test
    fun deletedTaskRoundtrip_preservesSnapshot() {
        val snapshot = Task(id = "t4", title = "旧任务", segments = 1, minutes = 20)
        val core = DeletedTask(id = "t4", title = "旧任务", whenLabel = "2026-12-01", snapshot = snapshot)

        val back = core.toDomain().toCore()
        assertEquals("t4", back.id)
        assertEquals("旧任务", back.title)
        assertEquals("2026-12-01", back.whenLabel)
        assertEquals(snapshot.id, back.snapshot?.id)
        assertEquals(snapshot.minutes, back.snapshot?.minutes)
    }

    @Test
    fun deletedTask_nullSnapshot_preserved() {
        val core = DeletedTask(id = "t5", title = "无快照", whenLabel = "2026-12-02", snapshot = null)
        val back = core.toDomain().toCore()
        assertNull(back.snapshot)
    }

    @Test
    fun recordRoundtrip_preservesAllFields() {
        val core = Record(
            id = "r1", kind = Record.KIND_FOCUS, label = null, taskId = "t1",
            startMs = 1_765_600_000_000L, endMs = 1_765_601_500_000L, sec = 1500, detail = "复核数据",
        )
        val back = core.toDomain().toCore()

        assertEquals(core.id, back.id)
        assertEquals(core.kind, back.kind)
        assertEquals(core.label, back.label)
        assertEquals(core.taskId, back.taskId)
        assertEquals(core.startMs, back.startMs)
        assertEquals(core.endMs, back.endMs)
        assertEquals(core.sec, back.sec)
        assertEquals(core.detail, back.detail)
    }

    @Test
    fun recordRoundtrip_nullDetailAndLabelPreserved() {
        val core = Record(
            id = "r2", kind = Record.KIND_READING, label = "读书", taskId = null,
            startMs = 1_000L, endMs = 61_000L, sec = 60,
        )
        val back = core.toDomain().toCore()

        assertNull(back.taskId)
        assertEquals("读书", back.label)
        assertNull(back.detail)
    }

    @Test
    fun langRoundtrip_eachKnownValue() {
        assertEquals(Lang.ZH, DomainLang.ZH.toCore())
        assertEquals(Lang.EN, DomainLang.EN.toCore())
        assertEquals(Lang.SYSTEM, DomainLang.SYSTEM.toCore())

        assertEquals(DomainLang.ZH, Lang.ZH.toDomain())
        assertEquals(DomainLang.EN, Lang.EN.toDomain())
        assertEquals(DomainLang.SYSTEM, Lang.SYSTEM.toDomain())
    }

    @Test
    fun themeModeRoundtrip_eachKnownValue() {
        assertEquals(ThemeMode.DARK, DomainThemeMode.DARK.toCore())
        assertEquals(ThemeMode.AUTO, DomainThemeMode.AUTO.toCore())
        assertEquals(ThemeMode.LIGHT, DomainThemeMode.LIGHT.toCore())

        assertEquals(DomainThemeMode.DARK, ThemeMode.DARK.toDomain())
        assertEquals(DomainThemeMode.AUTO, ThemeMode.AUTO.toDomain())
        assertEquals(DomainThemeMode.LIGHT, ThemeMode.LIGHT.toDomain())
    }

    @Test
    fun domainTask_toCore_isIndependentCopy() {
        val domain = DomainTask(id = "t6", title = "C", minutes = 30)
        val core = domain.toCore()
        // 搬运结果与领域实例字段一致；后续 core 副本改动不回写领域实例。
        assertEquals(domain.id, core.id)
        assertEquals(domain.minutes, core.minutes)
        val mutated = core.copy(minutes = 99)
        assertEquals(30, domain.minutes)
        assertEquals(99, mutated.minutes)
    }

    @Test
    fun domainRecord_toCore_isIndependentCopy() {
        val domain = ActivityRecord(
            id = "r3", kind = ActivityRecord.KIND_FOCUS, startMs = 1L, endMs = 61_000L, sec = 60,
        )
        val core = domain.toCore()
        assertEquals(domain.id, core.id)
        assertEquals(domain.sec, core.sec)
    }
}
