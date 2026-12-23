package com.focus.app.data.local

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.focus.app.data.local.DeletedTaskEntity
import com.focus.app.data.local.TaskEntity
import com.focus.app.data.local.ActivityRecordEntity
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/**
 * 一次性 v3 → v4 遗留数据迁移器（#13 §1.5 / §2）。
 *
 * 职责：
 * - 幂等：DataStore 标记 `migrated_v3` 为 true 后再次运行直接跳过，不重复导入；
 * - 备份：导入前把旧 `filesDir/focus/` 整目录复制到备份目录，保留原始遗留数据；
 * - 读取：旧 v3 JSON 任务 / 回收站 / 活动记录 / 计时检查点，以及旧 SharedPreferences 设置；
 *   兼容旧 v1/v2 `|` 文本行；单条损坏跳过，不阻断整批；
 * - 写入：任务 / 回收站 / 记录进 Room，设置 / 检查点进 DataStore。
 *
 * 只读遗留解析器只存在于本文件；生产运行时不再回读旧文件格式。迁移在后台 IO 线程执行，
 * 冷启动构造期不调用本类的同步读盘。
 */
class LegacyV3Migrator(
    private val context: Context,
    private val database: FocusDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val scope: CoroutineScope? = null,
) {
    /** 最近一次迁移捕获到的异常（供测试断言定位；生产路径不向外抛出）。 */
    @Volatile
    var lastError: Throwable? = null
        private set
    private companion object {
        const val TAG = "LegacyV3Migrator"
        const val LEGACY_DIR = "focus"
        const val BACKUP_DIR = "focus_backup_v3"
        const val PREFS_NAME = "focus"
        const val KEY_TIMER = "timer"
        val LEGACY_THEME_HEXES: List<String> = listOf(
            "#55A5F8", "#7E17ED", "#BC36E2", "#E0406A", "#EC6865", "#EC8E43",
            "#F2BB4B", "#78B855", "#1F2430", "#7FB5F2", "#6B70F6", "#E56196",
        )
    }

    /** 入口：后台执行迁移；重复调用由幂等标记短路。 */
    fun migrateAsync() {
        scope?.launch(ioDispatcher()) { runMigration() }
    }

    /** 同步执行迁移（供 androidTest 直接调用断言）。 */
    suspend fun migrate() = runMigration()

    private fun ioDispatcher() = kotlinx.coroutines.Dispatchers.IO

    private suspend fun runMigration() {
        lastError = null
        try {
            val alreadyMigrated = runCatching { settingsDataStore.migratedV3().first() }.getOrDefault(false)
            if (alreadyMigrated) {
                Log.i(TAG, "already migrated, skip")
                return
            }
            backupLegacyDir()

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val taskDao = database.taskDao()
            val recordDao = database.activityDao()

            val legacyTasks = readLegacyTasks()
            val legacyDeleted = readLegacyDeleted()
            val legacyRecords = readLegacyRecords()

            // 单事务批量写入：避免逐条提交触发 Room Flow 连续失效风暴。
            database.withTransaction {
                legacyTasks.forEachIndexed { index, task ->
                    taskDao.upsert(task.toEntity(index))
                }
                legacyDeleted.forEach { deleted ->
                    taskDao.upsertDeleted(deleted)
                }
                legacyRecords.forEach { record ->
                    recordDao.upsert(record)
                }
            }

            applyLegacySettings(prefs)

            val checkpoint = readLegacyCheckpoint()
            if (checkpoint != null) {
                settingsDataStore.saveCheckpoint(checkpoint)
            }

            settingsDataStore.setMigratedV3(true)
            Log.i(TAG, "migration done: tasks=${legacyTasks.size} deleted=${legacyDeleted.size} records=${legacyRecords.size}")
        } catch (t: Throwable) {
            // 迁移失败不落幂等标记，下次启动重试；不向主线程抛异常阻断冷启动。
            lastError = t
            Log.w(TAG, "migration failed, will retry next launch", t)
        }
    }

    // ---------- 备份 ----------

    private fun backupLegacyDir() {
        val src = File(context.filesDir, LEGACY_DIR)
        if (!src.exists() || !src.isDirectory) return
        val backup = File(context.filesDir, BACKUP_DIR)
        src.listFiles()?.forEach { file ->
            if (file.isFile) {
                val target = File(backup, file.name)
                runCatching { file.copyTo(target, overwrite = true) }
            }
        }
    }

    // ---------- 遗留读取（只读解析器，仅限本类） ----------

    private fun readLegacyFile(name: String): String? {
        val file = File(context.filesDir, "$LEGACY_DIR/$name")
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun readLegacyTasks(): List<TaskEntity> {
        val raw = readLegacyFile("tasks") ?: return emptyList()
        val objects = parseObjectList(raw)
        return objects.mapNotNull { obj ->
            runCatching {
                val id = str(obj["id"]) ?: return@runCatching null
                TaskEntity(
                    id = id,
                    title = str(obj["title"]).orEmpty(),
                    note = str(obj["note"]).orEmpty(),
                    due = str(obj["due"]),
                    slot = str(obj["slot"]),
                    segments = num(obj["segments"])?.toInt() ?: 0,
                    minutes = num(obj["minutes"])?.toInt() ?: 25,
                    plannedMinutes = num(obj["plannedMinutes"])?.toInt() ?: 0,
                    done = obj["done"] == true,
                    deleted = false,
                    color = str(obj["color"]),
                    orderIndex = 0,
                )
            }.getOrNull()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun readLegacyDeleted(): List<DeletedTaskEntity> {
        val raw = readLegacyFile("deleted") ?: return emptyList()
        val objects = parseObjectList(raw)
        return objects.mapNotNull { obj ->
            runCatching {
                val id = str(obj["id"]) ?: return@runCatching null
                val snap = (obj["snapshot"] as? Map<String, Any?>)
                DeletedTaskEntity(
                    id = id,
                    title = str(obj["title"]).orEmpty(),
                    whenLabel = str(obj["whenLabel"]).orEmpty(),
                    snapshotNote = snap?.let { str(it["note"]) },
                    snapshotDue = snap?.let { str(it["due"]) },
                    snapshotSlot = snap?.let { str(it["slot"]) },
                    snapshotSegments = snap?.let { num(it["segments"])?.toInt() } ?: 0,
                    snapshotMinutes = snap?.let { num(it["minutes"])?.toInt() } ?: 25,
                    snapshotPlannedMinutes = snap?.let { num(it["plannedMinutes"])?.toInt() } ?: 0,
                    snapshotDone = snap?.let { it["done"] == true } ?: false,
                    snapshotColor = snap?.let { str(it["color"]) },
                )
            }.getOrNull()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun readLegacyRecords(): List<ActivityRecordEntity> {
        val raw = readLegacyFile("records") ?: return emptyList()
        val objects = parseObjectList(raw)
        return objects.mapNotNull { obj ->
            runCatching {
                val id = str(obj["id"]) ?: return@runCatching null
                ActivityRecordEntity(
                    id = id,
                    kind = str(obj["kind"]).orEmpty(),
                    label = str(obj["label"]),
                    taskId = str(obj["taskId"]),
                    startMs = num(obj["startMs"]) ?: 0L,
                    endMs = num(obj["endMs"]) ?: 0L,
                    sec = num(obj["sec"])?.toInt() ?: 0,
                    detail = str(obj["detail"]),
                )
            }.getOrNull()
        }
    }

    /** 解析 v3 JSON 数组；失败回退按 `|` 旧格式逐行解析。 */
    private fun parseObjectList(raw: String): List<Map<String, Any?>> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            return runCatching {
                LegacyJson.decodeArray(trimmed).filterIsInstance<Map<String, Any?>>()
            }.getOrDefault(emptyList())
        }
        return parseLegacyPipeLines(trimmed)
    }

    /** 旧 v1/v2 `|` 文本行：容错拆分，仅作迁移兜底。 */
    private fun parseLegacyPipeLines(raw: String): List<Map<String, Any?>> =
        raw.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val fields = line.split("|")
            if (fields.size < 2) return@mapNotNull null
            mapOf("id" to (fields.getOrNull(0) ?: ""), "title" to (fields.getOrNull(1) ?: ""))
        }

    private fun readLegacyCheckpoint(): String? {
        val fromFile = readLegacyFile(KEY_TIMER)
        if (!fromFile.isNullOrBlank()) return fromFile
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_TIMER, null)
    }

    /** R31 FileStore 每个键落 `files/focus/<key>`；主文件缺失/损坏回退 `.bak`，再回退旧 SharedPreferences。 */
    private fun legacyString(key: String, prefs: android.content.SharedPreferences): String? {
        val dir = File(context.filesDir, LEGACY_DIR)
        sequenceOf(File(dir, key), File(dir, "$key.bak")).forEach { f ->
            val v = runCatching { if (f.exists()) f.readText().trim() else null }.getOrNull()
            if (!v.isNullOrEmpty()) return v
        }
        return runCatching { prefs.all[key]?.toString() }.getOrNull()
    }

    private fun legacyInt(key: String, prefs: android.content.SharedPreferences, def: Int): Int =
        legacyString(key, prefs)?.toIntOrNull() ?: def

    private fun legacyBool(key: String, prefs: android.content.SharedPreferences, def: Boolean): Boolean =
        legacyString(key, prefs)?.toBooleanStrictOrNull() ?: def

    private suspend fun applyLegacySettings(prefs: android.content.SharedPreferences) {
        val themeMode = runCatching {
            ThemeMode.valueOf(legacyString("themeMode", prefs) ?: FocusSettings().themeMode.name)
        }.getOrDefault(ThemeMode.LIGHT)
        val lang = runCatching {
            Lang.valueOf(legacyString("lang", prefs) ?: Lang.SYSTEM.name)
        }.getOrDefault(Lang.SYSTEM)
        val rawAccent = legacyString("themeHex", prefs)
            ?: legacyThemeHex(legacyInt("theme", prefs, 3))
        val accentHex = normalizeAccentHex(rawAccent)
        settingsDataStore.update { current ->
            current.copy(
                themeMode = themeMode,
                accentHex = accentHex,
                shortBreakMin = legacyInt("shortBreakMin", prefs, FocusSettings.DEFAULT_SHORT_BREAK).coerceIn(1, 120),
                longBreakMin = legacyInt("longBreakMin", prefs, FocusSettings.DEFAULT_LONG_BREAK).coerceIn(1, 120),
                dailyGoal = legacyInt("goal", prefs, FocusSettings.DEFAULT_GOAL).coerceAtLeast(1),
                weekStart = legacyInt("weekStart", prefs, 0).coerceIn(0, 6),
                notifications = legacyBool("notifications", prefs, legacyBool("reminders", prefs, true)),
                preventSleep = legacyBool("preventSleep", prefs, false),
                appIcon = legacyInt("appIcon", prefs, 0).coerceIn(0, 2),
                lang = lang,
                onboarded = legacyBool("onboarded", prefs, false),
                onboardStep = legacyInt("onboardStep", prefs, 0).coerceIn(0, 2),
                quoteIndex = legacyInt("quoteIndex", prefs, -1),
            )
        }
    }

    private fun normalizeAccentHex(raw: String?): String {
        val v = raw?.trim()?.uppercase()?.let { if (it.startsWith("#")) it else "#$it" } ?: return FocusSettings.DEFAULT_ACCENT_HEX
        val full = when (v.length) {
            4 -> "#" + v.drop(1).map { "$it$it" }.joinToString("")
            7 -> v
            else -> return FocusSettings.DEFAULT_ACCENT_HEX
        }
        val fixed = when (full) { "#FFFFFF" -> "#DDE1E7"; "#000000" -> "#1F2430"; else -> full }
        return if (Regex("^#[0-9A-F]{6}$").matches(fixed)) fixed else FocusSettings.DEFAULT_ACCENT_HEX
    }

    private fun legacyThemeHex(index: Int): String? =
        LEGACY_THEME_HEXES.getOrNull(index.coerceIn(0, LEGACY_THEME_HEXES.lastIndex))

    // ---------- 字段取值容错 ----------

    private fun str(value: Any?): String? = when (value) {
        is String -> value.ifBlank { null }
        is Number -> value.toString()
        else -> null
    }

    private fun num(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }

    private fun TaskEntity.toEntity(orderIndex: Int): TaskEntity = copy(orderIndex = orderIndex)

    /** 遗留 v3 JSON 极简只读解码器（仅本迁移器使用）。 */
    private object LegacyJson {
        fun decodeArray(text: String): List<Any?> {
            val p = Parser(text)
            p.skipWs()
            val list = p.parseArray()
            p.skipWs()
            return list
        }

        fun decodeObject(text: String): Map<String, Any?> {
            val p = Parser(text)
            p.skipWs()
            return p.parseObject()
        }

        private class Parser(private val src: String) {
            private var i = 0

            fun skipWs() {
                while (i < src.length && src[i].isWhitespace()) i++
            }

            fun parseArray(): List<Any?> {
                expect('[')
                skipWs()
                val out = mutableListOf<Any?>()
                if (peek() == ']') { i++; return out }
                while (true) {
                    skipWs()
                    out.add(parseValue())
                    skipWs()
                    when (peek()) {
                        ',' -> { i++ }
                        ']' -> { i++; break }
                        else -> throw IllegalArgumentException("expected , or ]")
                    }
                }
                return out
            }

            fun parseObject(): Map<String, Any?> {
                expect('{')
                skipWs()
                val out = mutableMapOf<String, Any?>()
                if (peek() == '}') { i++; return out }
                while (true) {
                    skipWs()
                    val key = parseString()
                    skipWs()
                    expect(':')
                    skipWs()
                    out[key] = parseValue()
                    skipWs()
                    when (peek()) {
                        ',' -> { i++ }
                        '}' -> { i++; break }
                        else -> throw IllegalArgumentException("expected , or }")
                    }
                }
                return out
            }

            private fun parseValue(): Any? {
                skipWs()
                return when (peek()) {
                    '{' -> parseObject()
                    '[' -> parseArray()
                    '"' -> parseString()
                    't' -> readLiteral("true", true)
                    'f' -> readLiteral("false", false)
                    'n' -> readLiteral("null", null)
                    else -> parseNumber()
                }
            }

            private fun readLiteral(literal: String, value: Any?): Any? {
                require(src.startsWith(literal, i)) { "bad literal" }
                i += literal.length
                return value
            }

            private fun parseNumber(): Any? {
                val start = i
                while (i < src.length && (src[i].isDigit() || src[i] in "-+.eE")) i++
                val text = src.substring(start, i)
                return text.toDoubleOrNull()?.let { d ->
                    if (d % 1.0 == 0.0) d.toLong() else d
                }
            }

            fun parseString(): String {
                expect('"')
                val sb = StringBuilder()
                while (i < src.length) {
                    val c = src[i]
                    when {
                        c == '"' -> { i++; return sb.toString() }
                        c == '\\' -> {
                            i++
                            val e = src.getOrElse(i) { throw IllegalArgumentException("bad escape") }
                            i++
                            when (e) {
                                '"' -> sb.append('"')
                                '\\' -> sb.append('\\')
                                '/' -> sb.append('/')
                                'n' -> sb.append('\n')
                                't' -> sb.append('\t')
                                'u' -> {
                                    val hex = src.substring(i, i + 4)
                                    i += 4
                                    sb.append(hex.toInt(16).toChar())
                                }
                                else -> sb.append(e)
                            }
                        }
                        else -> { sb.append(c); i++ }
                    }
                }
                throw IllegalArgumentException("unterminated string")
            }

            private fun peek(): Char = src.getOrElse(i) { '\u0000' }

            private fun expect(c: Char) {
                require(peek() == c) { "expected $c" }
                i++
            }
        }
    }
}
