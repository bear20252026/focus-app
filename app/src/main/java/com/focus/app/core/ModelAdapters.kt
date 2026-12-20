package com.focus.app.core

import com.focus.app.domain.model.DeletedTask as DomainDeletedTask
import com.focus.app.domain.model.Task as DomainTask
import com.focus.app.domain.model.ActivityRecord as DomainRecord

/**
 * core 内存模型 ↔ 领域模型映射（纯 Kotlin）。
 *
 * 两侧字段口径一致；适配器只做类型搬运，不夹带持久化或编解码逻辑。
 * core 内存持有者为 UI / 计时引擎的同步读侧，领域仓库为后台持久化写侧。
 */

internal fun DomainTask.toCore(): Task = Task(
    id = id,
    title = title,
    note = note,
    due = due,
    slot = slot,
    segments = segments,
    minutes = minutes,
    plannedMinutes = plannedMinutes,
    done = done,
    deleted = deleted,
    color = color,
)

internal fun Task.toDomain(): DomainTask = DomainTask(
    id = id,
    title = title,
    note = note,
    due = due,
    slot = slot,
    segments = segments,
    minutes = minutes,
    plannedMinutes = plannedMinutes,
    done = done,
    deleted = deleted,
    color = color,
)

internal fun DomainDeletedTask.toCore(): DeletedTask = DeletedTask(
    id = id,
    title = title,
    whenLabel = whenLabel,
    snapshot = snapshot?.toCore(),
)

internal fun DeletedTask.toDomain(): DomainDeletedTask = DomainDeletedTask(
    id = id,
    title = title,
    whenLabel = whenLabel,
    snapshot = snapshot?.toDomain(),
)

internal fun DomainRecord.toCore(): Record = Record(
    id = id,
    kind = kind,
    label = label,
    taskId = taskId,
    startMs = startMs,
    endMs = endMs,
    sec = sec,
    detail = detail,
)

internal fun Record.toDomain(): DomainRecord = DomainRecord(
    id = id,
    kind = kind,
    label = label,
    taskId = taskId,
    startMs = startMs,
    endMs = endMs,
    sec = sec,
    detail = detail,
)

internal fun com.focus.app.domain.model.Lang.toCore(): Lang =
    runCatching { Lang.valueOf(name) }.getOrDefault(Lang.SYSTEM)

internal fun Lang.toDomain(): com.focus.app.domain.model.Lang =
    runCatching { com.focus.app.domain.model.Lang.valueOf(name) }
        .getOrDefault(com.focus.app.domain.model.Lang.SYSTEM)

internal fun com.focus.app.domain.model.ThemeMode.toCore(): ThemeMode =
    runCatching { ThemeMode.valueOf(name) }.getOrDefault(ThemeMode.LIGHT)

internal fun ThemeMode.toDomain(): com.focus.app.domain.model.ThemeMode =
    runCatching { com.focus.app.domain.model.ThemeMode.valueOf(name) }
        .getOrDefault(com.focus.app.domain.model.ThemeMode.LIGHT)
