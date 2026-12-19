package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R23 #10 回归锁：仓库对外暴露的列表是运行期不可变只读视图（[ReadOnlyList]）。
 *
 * 覆盖：
 *  1. 外部对 `repo.tasks` / `repo.records` / `repo.deleted` 强转 MutableList 再
 *     add/remove/clear 必须失败（强转被拒 ClassCastException，或 mutator 抛
 *     UnsupportedOperationException，两者都算不可变）；
 *  2. 仓库内部写入后，同一 view 对象读到的 size / 元素即时更新；
 *  3. `toMutableList()` 返回副本，改副本不影响仓库；
 *  4. 门面 [AppState] 别名绑定的也是同一只读视图；包装对象稳定复用。
 */
class R23ReadOnlyViewTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    /** 断言句柄不可变：强转 MutableList 失败（未实现该接口）即通过；强转成功则 mutator 必须抛异常。 */
    private fun <T> assertImmutable(view: List<T>, sample: T) {
        val cast = runCatching { view as MutableList<T> }
        if (cast.isSuccess) {
            val mutable = cast.getOrThrow()
            assertTrue("add 必须被拒绝", runCatching { mutable.add(sample) }.isFailure)
            assertTrue("remove 必须被拒绝", runCatching { mutable.remove(sample) }.isFailure)
            assertTrue("clear 必须被拒绝", runCatching { mutable.clear() }.isFailure)
        }
    }

    // ---------- 1. 三句柄运行期不可变 ----------

    @Test
    fun tasks_publicHandle_isImmutable() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        repo.create("A", estMin = 25)
        val view: List<Task> = repo.tasks
        assertImmutable(view, Task(id = "x", title = "x"))
        assertEquals(1, view.size)
    }

    @Test
    fun records_publicHandle_isImmutable() {
        val repo = ActivityRepository(MemoryStore(), clock = clock())
        val sample = Record(
            id = "r-x", kind = Record.KIND_FOCUS,
            startMs = 0L, endMs = 60_000L, sec = 60,
        )
        repo.addRecord(sample)
        assertImmutable(repo.records, sample)
        assertEquals(1, repo.records.size)
    }

    @Test
    fun deleted_publicHandle_isImmutable() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        val t = repo.create("A", estMin = 25)
        repo.softDeleteTask(t.id)
        val view: List<DeletedTask> = repo.deleted
        assertImmutable(
            view,
            DeletedTask(id = "x", title = "x", whenLabel = "", snapshot = null),
        )
        assertEquals(1, view.size)
    }

    // ---------- 2. 同一 view 反映仓库最新写入 ----------

    @Test
    fun view_reflectsRepoWrites_onSameObject() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        val view: List<Task> = repo.tasks
        assertEquals(0, view.size)

        val a = repo.create("甲", estMin = 25)
        val b = repo.create("乙", estMin = 25)
        assertEquals(2, view.size)
        assertTrue(view.any { it.id == a.id })
        assertTrue(view.any { it.id == b.id })

        repo.softDeleteTask(b.id)
        assertEquals(1, view.size)
        assertFalse(view.any { it.id == b.id })
        assertEquals(1, repo.deleted.size)
    }

    @Test
    fun recordsView_reflectsRepoWrites() {
        val repo = ActivityRepository(MemoryStore(), clock = clock())
        val view: List<Record> = repo.records
        assertEquals(0, view.size)

        repo.addReadingActivity("读书", 10)
        assertEquals(1, view.size)
        assertEquals(Record.KIND_READING, view.first().kind)

        repo.addManualRecord(Record.KIND_FOCUS, 0L, 60_000L, taskId = null)
        assertEquals(2, view.size)
    }

    // ---------- 3. 副本隔离 ----------

    @Test
    fun toMutableList_returnsCopy_notView() {
        val repo = ActivityRepository(MemoryStore(), clock = clock())
        repo.addRecord(
            Record(id = "r1", kind = Record.KIND_FOCUS, startMs = 0L, endMs = 60_000L, sec = 60),
        )
        val copy = repo.records.toMutableList()
        copy.clear()
        assertEquals(1, repo.records.size)
    }

    // ---------- 4. 门面别名 + 包装对象稳定复用 ----------

    @Test
    fun appState_aliases_bindReadOnlyView() {
        val st = AppState(clock = clock())
        val t = st.create("A", estMin = 25)
        assertImmutable(st.tasks, t)
        assertEquals(1, st.tasks.size)
        assertEquals(0, st.records.size)
        assertEquals(0, st.deleted.size)
    }

    @Test
    fun wrapper_instance_isStableAcrossReads() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        assertTrue("tasks 包装对象应稳定复用", repo.tasks === repo.tasks)
        assertTrue("deleted 包装对象应稳定复用", repo.deleted === repo.deleted)

        val activities = ActivityRepository(MemoryStore(), clock = clock())
        assertTrue("records 包装对象应稳定复用", activities.records === activities.records)
    }
}
