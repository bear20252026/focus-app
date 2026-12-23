package com.focus.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import com.focus.app.domain.timer.TimerCheckpointStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * 设置与检查点 DataStore 封装（#13 §1.5）。
 *
 * 所有读写经 DataStore 异步执行；构造期不读盘，冷启动不产生主线程同步 IO。
 * 有序列表以换行分隔单串存储（Preferences stringSet 不保证顺序）。
 * [name] 区分存储文件；测试可传入唯一名避免进程内单例跨用例串扰。
 */
class SettingsDataStore(
    context: Context,
    private val name: String = "focus_settings",
) : TimerCheckpointStore {

    /**
     * 进程内按文件名缓存底层 [DataStore]：DataStore 同一文件只允许一个活动连接，
     * 重复构造（如测试 / 二次装配）复用同一实例，避免 "multiple DataStores active" 冲突。
     */
    private val dataStore: DataStore<Preferences> = storeFor(name, context)

    /** 损坏 / 读盘失败兜底为默认空设置，绝不让异常从后台流冒出杀死进程。 */
    private val safeData: Flow<Preferences> = dataStore.data.catch { emit(emptyPreferences()) }

    /** 当前全部设置的可观察流。 */
    val settings: Flow<FocusSettings> = safeData.map { it.toSettings() }

    /** 以当前值为底做一次变更并持久化；[mutate] 为纯变换。 */
    suspend fun update(mutate: (FocusSettings) -> FocusSettings) {
        dataStore.edit { prefs ->
            val next = mutate(prefs.toSettings())
            prefs.write(next)
        }
    }

    // ---- 计时检查点（冷启动恢复用；只读一次的快照字符串） ----

    /** 计时检查点持久化字符串；null 表示无检查点。 */
    suspend fun writeCheckpoint(json: String?) {
        dataStore.edit { prefs ->
            if (json == null) prefs.remove(KEY_CHECKPOINT) else prefs[KEY_CHECKPOINT] = json
        }
    }

    /** 计时检查点流。 */
    fun checkpoint(): Flow<String?> = safeData.map { it[KEY_CHECKPOINT] }

    // ---- TimerCheckpointStore 契约（#13 §4.3） ----

    override suspend fun loadCheckpoint(): String? = checkpoint().first()

    override suspend fun saveCheckpoint(raw: String?) = writeCheckpoint(raw)

    // ---- 一次性迁移标记 ----

    suspend fun setMigratedV3(flag: Boolean) {
        dataStore.edit { it[KEY_MIGRATED] = flag }
    }

    fun migratedV3(): Flow<Boolean> = safeData.map { it[KEY_MIGRATED] ?: false }

    // ---- Preferences ↔ FocusSettings 映射 ----

    private fun Preferences.toSettings(): FocusSettings {
        val themeMode = runCatching { ThemeMode.valueOf(this[KEY_THEME_MODE] ?: ThemeMode.LIGHT.name) }
            .getOrDefault(ThemeMode.LIGHT)
        val lang = runCatching { Lang.valueOf(this[KEY_LANG] ?: Lang.SYSTEM.name) }
            .getOrDefault(Lang.SYSTEM)
        val dashOrder = decodeList(this[KEY_DASH_ORDER]).ifEmpty { FocusSettings.DEFAULT_DASH_ORDER }
        val actOrder = decodeList(this[KEY_ACT_ORDER]).ifEmpty { FocusSettings.DEFAULT_ACT_ORDER }
        return FocusSettings(
            themeMode = themeMode,
            accentHex = normalizeStoredAccentHex(this[KEY_ACCENT_HEX]),
            shortBreakMin = (this[KEY_SHORT_BREAK] ?: FocusSettings.DEFAULT_SHORT_BREAK).coerceIn(1, 120),
            longBreakMin = (this[KEY_LONG_BREAK] ?: FocusSettings.DEFAULT_LONG_BREAK).coerceIn(1, 120),
            dailyGoal = (this[KEY_GOAL] ?: FocusSettings.DEFAULT_GOAL).coerceAtLeast(1),
            weekStart = (this[KEY_WEEK_START] ?: 0).coerceIn(0, 6),
            notifications = this[KEY_NOTIFICATIONS] ?: true,
            preventSleep = this[KEY_PREVENT_SLEEP] ?: false,
            appIcon = (this[KEY_APP_ICON] ?: 0).coerceIn(0, 2),
            lang = lang,
            onboarded = this[KEY_ONBOARDED] ?: false,
            onboardStep = (this[KEY_ONBOARD_STEP] ?: 0).coerceIn(0, 2),
            dashOrder = dashOrder,
            dashHidden = decodeList(this[KEY_DASH_HIDDEN]).toSet(),
            actOrder = actOrder,
            compareFlags = ActivityCompareFlags(
                week = this[KEY_CMP_WEEK] ?: true,
                slots = this[KEY_CMP_SLOTS] ?: true,
                focusTime = this[KEY_CMP_FOCUS] ?: true,
            ),
            quoteIndex = this[KEY_QUOTE_INDEX] ?: -1,
        )
    }

    private fun MutablePreferences.write(s: FocusSettings) {
        this[KEY_THEME_MODE] = s.themeMode.name
        this[KEY_ACCENT_HEX] = s.accentHex
        this[KEY_SHORT_BREAK] = s.shortBreakMin
        this[KEY_LONG_BREAK] = s.longBreakMin
        this[KEY_GOAL] = s.dailyGoal
        this[KEY_WEEK_START] = s.weekStart
        this[KEY_NOTIFICATIONS] = s.notifications
        this[KEY_PREVENT_SLEEP] = s.preventSleep
        this[KEY_APP_ICON] = s.appIcon
        this[KEY_LANG] = s.lang.name
        this[KEY_ONBOARDED] = s.onboarded
        this[KEY_ONBOARD_STEP] = s.onboardStep
        this[KEY_DASH_ORDER] = encodeList(s.dashOrder)
        this[KEY_DASH_HIDDEN] = encodeList(s.dashHidden.toList())
        this[KEY_ACT_ORDER] = encodeList(s.actOrder)
        this[KEY_CMP_WEEK] = s.compareFlags.week
        this[KEY_CMP_SLOTS] = s.compareFlags.slots
        this[KEY_CMP_FOCUS] = s.compareFlags.focusTime
        this[KEY_QUOTE_INDEX] = s.quoteIndex
    }

    private fun encodeList(values: List<String>): String = values.joinToString("\n")

    private fun decodeList(raw: String?): List<String> =
        raw?.split("\n")?.filter { it.isNotEmpty() }.orEmpty()

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("themeMode")
        val KEY_ACCENT_HEX = stringPreferencesKey("accentHex")
        val KEY_SHORT_BREAK = intPreferencesKey("shortBreakMin")
        val KEY_LONG_BREAK = intPreferencesKey("longBreakMin")
        val KEY_GOAL = intPreferencesKey("goal")
        val KEY_WEEK_START = intPreferencesKey("weekStart")
        val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications")
        val KEY_PREVENT_SLEEP = booleanPreferencesKey("preventSleep")
        val KEY_APP_ICON = intPreferencesKey("appIcon")
        val KEY_LANG = stringPreferencesKey("lang")
        val KEY_ONBOARDED = booleanPreferencesKey("onboarded")
        val KEY_ONBOARD_STEP = intPreferencesKey("onboardStep")
        val KEY_DASH_ORDER = stringPreferencesKey("dashOrder")
        val KEY_DASH_HIDDEN = stringPreferencesKey("dashHidden")
        val KEY_ACT_ORDER = stringPreferencesKey("actOrder")
        val KEY_CMP_WEEK = booleanPreferencesKey("actCompareWeek")
        val KEY_CMP_SLOTS = booleanPreferencesKey("actCompareSlots")
        val KEY_CMP_FOCUS = booleanPreferencesKey("actCompareFocusTime")
        val KEY_QUOTE_INDEX = intPreferencesKey("quoteIndex")
        val KEY_CHECKPOINT = stringPreferencesKey("timer_checkpoint")
        val KEY_MIGRATED = booleanPreferencesKey("migrated_v3")

        private val stores = mutableMapOf<String, DataStore<Preferences>>()
        private val storeLock = Any()

        private fun normalizeStoredAccentHex(raw: String?): String {
            val v = raw?.trim()?.uppercase()?.let { if (it.startsWith("#")) it else "#$it" } ?: return FocusSettings.DEFAULT_ACCENT_HEX
            val full = when (v.length) {
                4 -> "#" + v.drop(1).map { "$it$it" }.joinToString("")
                7 -> v
                else -> return FocusSettings.DEFAULT_ACCENT_HEX
            }
            val fixed = when (full) {
                "#FFFFFF" -> "#DDE1E7"
                "#000000" -> "#1F2430"
                else -> full
            }
            return if (Regex("^#[0-9A-F]{6}$").matches(fixed)) fixed else FocusSettings.DEFAULT_ACCENT_HEX
        }

        private fun storeFor(name: String, context: Context): DataStore<Preferences> =
            synchronized(storeLock) {
                stores.getOrPut(name) {
                    PreferenceDataStoreFactory.create(
                        // 损坏 / 截断 / 非 Preferences 文件：替换为空设置重新启动，避免 CorruptionException 杀进程。
                        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                        produceFile = {
                            File(context.applicationContext.filesDir, "datastore/$name.preferences_pb")
                        },
                    )
                }
            }
    }
}
