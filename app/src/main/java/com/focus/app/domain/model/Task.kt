package com.focus.app.domain.model

/**
 * 任务领域模型（纯 Kotlin 不可变数据类）。
 *
 * @param id 稳定标识
 * @param title 标题（非空，落库前由调用方去空白）
 * @param note 备注
 * @param due 到期日 ISO `yyyy-MM-dd`；无到期日为 null
 * @param slot 时段槽位；无则 null
 * @param segments 已完成专注时段数
 * @param minutes 单段预估分钟
 * @param plannedMinutes 计划投入总分钟（AllocSheet Time 模式直编；缺省 0）
 * @param done 是否完成
 * @param deleted 是否进入回收站（软删标记）
 * @param color 任务色；空归一为 null
 */
data class Task(
    val id: String,
    val title: String,
    val note: String = "",
    val due: String? = null,
    val slot: String? = null,
    val segments: Int = 0,
    val minutes: Int = 25,
    val plannedMinutes: Int = 0,
    val done: Boolean = false,
    val deleted: Boolean = false,
    val color: String? = null,
)

/**
 * 任务分类筛选（全部 / 今日 / 即将到期 / 已完成 / 回收站）。
 * 领域纯枚举，core/data/ui 共享；WO-6 起从旧 core/Nav.kt 收口到 domain.model。
 */
enum class TaskKind { ALL, TODAY, DUE, DONE, DELETED }

/**
 * 已删除任务（回收站条目）；[snapshot] 保留被删前的任务字段，用于恢复。
 */
data class DeletedTask(
    val id: String,
    val title: String,
    val whenLabel: String,
    val snapshot: Task? = null,
)
