package com.focus.app.ui.shell
import com.focus.app.ui.navigation.NavTab

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * R25「所有操作序列」状态机穷举 + 随机 fuzz（纯 JVM）：对 [ShellModel] 的可测外壳状态机
 * 枚举长度 1..4 的全部动作序列（24^4 ≈ 33 万条）并叠加固定种子 100_000 条随机序列（长度 1..14），
 * 每条序列每一步都断言不变量；发现反例即返回并以最短长度前缀打印序列。
 *
 * 不变量：
 *  I1 当前路由的 ScrollState 摘要存在且 0 ≤ value ≤ max；
 *  I2 转场完成（transition==1）时旧转场 slot 已全部释放（oldSlots 为空）；
 *  I3 回到某路由（tab/push/pop）后手势锁已清（inEdge=false、dragX=0）、无残余全屏拦截层
 *     （切 NavTab 后 overlays 为空、编辑态退出）；
 *  I4 停留在当前路由时若有全屏弹层，内容列 scroll.inProgress 必为 false（弹层吃掉触摸）；
 *  I5 tab 根路由与 backStack 自洽：backStack 为空时 route == tabRoot(tab)。
 */
class ShellInvariantFuzzTest {

    private fun check(m: ShellModel, last: ShellOp?, before: ShellModel?): String? {
        val s = m.scrolls[m.route]
        if (s == null) return "I1 缺 scroll 摘要 route=${m.route}"
        if (s.value < 0 || s.value > s.max) return "I1 scroll 越界 ${s.value}/${s.max}"
        if (m.transition >= 1f && m.oldSlots.isNotEmpty()) return "I2 旧 slot 未释放 ${m.oldSlots}"
        if (m.overlays.isNotEmpty() && s.inProgress) return "I4 全屏弹层下内容列仍在滚 ${m.overlays}"
        if (m.backStack.isEmpty() && m.route != tabRoot(m.tab)) return "I5 route=${m.route} 与 tab=${m.tab} 不一致"
        // I3：切 NavTab / push / pop 或转场 settle 后必须已复位——手势锁清、不带着上一屏的 inProgress、
        // 无残余全屏弹层/编辑态进新屏。（纯 EDGE_START 进行中的边缘拖拽本身合法，不在此列。）
        if (last != null) {
            // 以「前后帧路由/tab 是否真的变了」判定切页（no-op POP 不算切页）。
            val switched = before != null && (m.route != before.route || m.tab != before.tab)
            if ((switched || last == ShellOp.TRANSITION_SETTLE) && (m.inEdge || m.dragX != 0f))
                return "I3 切页/转场后残留手势锁 inEdge=${m.inEdge} dragX=${m.dragX}"
            if (switched && m.scrolls.values.any { it.inProgress }) return "切页后残留 inProgress"
            if (switched && before != null && before.tab != m.tab &&
                (m.overlays.isNotEmpty() || m.dashEditing || m.actEditing))
                return "切 NavTab 后残留浮层/编辑态 overlays=${m.overlays}"
        }
        return null
    }

    private fun run(seq: List<ShellOp>): String? {
        var m = ShellModel()
        seq.forEachIndexed { i, op ->
            val before = m
            m = shellStep(m, op)
            val err = check(m, op, before)
            if (err != null) return "第 ${i + 1} 步失败：$err｜序列=${seq.subList(0, i + 1)}"
        }
        return null
    }

    @Test
    fun exhaustiveUpToLength4_allInvariantsHold() {
        val ops = ShellOp.values().toList()
        var checked = 0
        for (len in 1..4) {
            val idx = IntArray(len)
            while (true) {
                val seq = idx.map { ops[it] }
                val err = run(seq)
                checked++
                assertTrue("反例：$err", err == null)
                var k = len - 1
                while (k >= 0 && ++idx[k] == ops.size) { idx[k] = 0; k-- }
                if (k < 0) break
            }
        }
        assertTrue("穷举序列数异常：$checked", checked == 24 + 576 + 13824 + 331776)
    }

    @Test
    fun randomFuzzFixedSeed_100kSequences_allInvariantsHold() {
        val rnd = Random(20261216L)
        val ops = ShellOp.values().toList()
        repeat(100_000) { n ->
            val len = 1 + rnd.nextInt(14)
            val seq = List(len) { ops[rnd.nextInt(ops.size)] }
            val err = run(seq)
            assertTrue("seed=20261216 第 $n 条反例：$err", err == null)
        }
    }

    @Test
    fun goldenPath_taskSwipe_tabActivity_swipeBackToTask_neverLocks() {
        // 用户黄金复现路径：任务 swipe → 切活动 → 活动 swipe×3 → 切任务 → swipe，×10 轮
        var m = ShellModel(tab = ShellTab.ACTIVITY, route = "Activity")
        repeat(10) {
            m = shellStep(m, ShellOp.TAB_TASKS)
            m = shellStep(m, ShellOp.SCROLL_START); m = shellStep(m, ShellOp.SCROLL_MOVE); m = shellStep(m, ShellOp.SCROLL_END)
            m = shellStep(m, ShellOp.TAB_ACTIVITY)
            repeat(3) { m = shellStep(m, ShellOp.SCROLL_START); m = shellStep(m, ShellOp.SCROLL_MOVE); m = shellStep(m, ShellOp.SCROLL_END) }
            m = shellStep(m, ShellOp.TAB_TASKS)
            m = shellStep(m, ShellOp.SCROLL_START); m = shellStep(m, ShellOp.SCROLL_MOVE); m = shellStep(m, ShellOp.SCROLL_END)
            assertTrue(check(m, ShellOp.SCROLL_END, m) == null)
        }
        // 活动页应仍可滚（max>0），任务总览固定页 max=0 且 value=0（无越界）
        val act = m.scrolls["Activity"]!!
        val tasks = m.scrolls["Tasks"]!!
        assertTrue(act.max > 0 && act.value in 0..act.max)
        assertTrue(tasks.max == 0 && tasks.value == 0)
        m = shellStep(m, ShellOp.TAB_ACTIVITY)
        m = shellStep(m, ShellOp.SCROLL_START); m = shellStep(m, ShellOp.SCROLL_MOVE)
        assertTrue(m.scrolls["Activity"]!!.value > 0)
    }
}
