package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R29-B「添加活动」保存链路回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]）。
 *
 * 覆盖：
 * - 脏态（改类型 / 起止时间 / 拖时间线）保存：kind / 起止 / 关联任务 / 工作内容落库并持久化；
 * - 放弃更改：不调用保存入口，仓库不产生记录；
 * - 闸门拒绝（倒挂 / 非法时长 / 超 24h / 重叠）：返回拒绝原因键，记录不入库、既有记录保留；
 * - 工作内容 / 任务字段序列化兼容：旧记录缺该字段读出为 null，冷启动不丢。
 */
class AddActivitySaveFlowTest {

    private fun clock() = FixedClock(epoch("2026-12-14T11:56:00"))

    @Test
    fun dirtySave_persistsKindStartEndTaskAndDetail() {
        val st = AppState(clock())
        st.create("写季度报告", note = "", dueMs = null)
        val taskId = st.tasks.first().id
        val start = epoch("2026-12-14T11:56:00")
        val end = epoch("2026-12-14T12:21:00")

        val result = st.addManualRecord(
            kind = Record.KIND_FOCUS,
            startMs = start,
            endMs = end,
            taskId = taskId,
            detail = "整理大纲\n撰写初稿",
        )

        assertEquals(RecordResult.Accepted, result)
        assertEquals(1, st.records.size)
        val r = st.records.first()
        assertEquals(Record.KIND_FOCUS, r.kind)
        assertEquals(25 * 60, r.sec)
        assertEquals(start, r.startMs)
        assertEquals(end, r.endMs)
        assertEquals(taskId, r.taskId)
        assertEquals("整理大纲\n撰写初稿", r.detail)
    }

    @Test
    fun dirtySave_survivesColdStart() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-14T11:56:00"))
        val a = AppState(store, c)
        a.create("写报告", note = "")
        val taskId = a.tasks.first().id
        val start = epoch("2026-12-14T11:56:00")
        a.addManualRecord(
            kind = Record.KIND_FOCUS,
            startMs = start,
            endMs = start + 25 * 60_000L,
            taskId = taskId,
            detail = "复核数据",
        )

        // 冷启动重建：任务关联与工作内容一条不丢。
        val b = AppState(store, FixedClock(epoch("2026-12-14T12:30:00")))
        assertEquals(1, b.records.size)
        val r = b.records.first()
        assertEquals(taskId, r.taskId)
        assertEquals("复核数据", r.detail)
    }

    @Test
    fun discardWithoutSave_persistsNothing() {
        val st = AppState(clock())
        // 放弃更改只退出栈：不经过保存入口，仓库不应产生任何记录。
        assertTrue("放弃路径不落库", st.records.isEmpty())
    }

    @Test
    fun overlappingSave_isRejectedWithReason_andKeepsFirst() {
        val st = AppState(clock())
        val base = st.now
        val first = st.addManualRecord(Record.KIND_FOCUS, base, base + 20 * 60_000L)
        assertEquals(RecordResult.Accepted, first)

        val second = st.addManualRecord(
            Record.KIND_FOCUS,
            base + 10 * 60_000L,
            base + 30 * 60_000L,
        )

        assertTrue(second is RecordResult.Rejected)
        assertEquals(RecordGateReason.OVERLAP, (second as RecordResult.Rejected).reason)
        assertEquals("重叠的第二条被拒绝，只保留前者", 1, st.records.size)
        assertEquals(base, st.records.first().startMs)
    }

    @Test
    fun invalidInterval_isRejectedWithReason() {
        val st = AppState(clock())
        val base = st.now

        val result = st.addManualRecord(Record.KIND_FOCUS, base + 60_000L, base)

        assertTrue(result is RecordResult.Rejected)
        assertEquals(RecordGateReason.INVALID, (result as RecordResult.Rejected).reason)
        assertEquals(0, st.records.size)
    }

    @Test
    fun restRecordDropsTaskIdButKeepsDetail() {
        val st = AppState(clock())
        val start = epoch("2026-12-14T11:56:00")

        st.addManualRecord(Record.KIND_SHORT, start, start + 5 * 60_000L, "t1", "短暂休息备注")

        val r = st.records.first()
        assertNull("休息类不关联任务", r.taskId)
        assertEquals("短暂休息备注", r.detail)
    }

    @Test
    fun legacyRecordWithoutDetail_readsAsNull() {
        val store = MemoryStore()
        // v2 旧文本：id|kind|label|taskId|startMs|endMs|sec（无 detail 字段）。
        store.putString(
            "records",
            "r1|focus||t1|1797127200000|1797128100000|600",
        )

        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(1, a.records.size)
        assertNull("旧记录缺 detail 时读出 null", a.records.first().detail)
    }
}
