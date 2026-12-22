package com.focus.app.ui.feature.activity

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Summary
import com.focus.app.core.toCore
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.FocusSheetScaffold
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.focusTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

/**
 * 分享弹层（#18 特性化迁移）：四张可横滑卡片（296×274dp、圆角32、相邻页窄条可见）；
 * 底部圆点 + 共享按钮。纯数据快照来自 [ActivityUiState]，动作经 [onAction] 上送；
 * 离屏抓帧 / 落库 / 系统分享复用 [ShareRenderer] 与 [ShareLogic]。
 */
@Composable
internal fun ActivityShareScreen(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val hostView = LocalView.current
    val shareScope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val themeMode = state.themeMode
    val sysDark = isSystemInDarkTheme()
    val zone = state.zone
    val coreRecords = state.records.map { it.toCore() }
    // R27：分享卡跟着活动页当前选中日期；日期统一完整年月日（不走今天/昨天映射）。
    val selMs = state.selectedMs ?: state.nowMs
    val selIso = LocaleHelper.isoDate(selMs, zone)
    val day = dayInfoAt(selMs, zone)
    val summary = state.summary
    val dateText = LocaleHelper.yearMonthDay(ctx, day.ms)
    val prefix = "%04d-%02d".format(day.year, day.month)
    val (monthSessions, monthMinutes) = remember(coreRecords.size, day.year, day.month) {
        var cnt = 0
        var sec = 0
        coreRecords.forEach { r ->
            if (r.kind == Record.KIND_FOCUS && Repo.plausible(r) && Repo.recordDate(r, zone).startsWith(prefix)) {
                cnt += 1
                sec += r.sec
            }
        }
        cnt to (sec / 60)
    }
    val sessionDelta = remember(coreRecords.size, day.year, day.month) {
        Repo.monthSessionDelta(coreRecords, day.year, day.month, zone)
    }
    val secDelta = remember(coreRecords.size, day.year, day.month) {
        Repo.monthSecDelta(coreRecords, day.year, day.month, zone)
    }
    val textSummary = shareText(ctx, summary, dateText)
    val pagerState = rememberPagerState(pageCount = { 4 })
    var exporting by remember { mutableStateOf(false) }
    // 离屏抓帧句柄：sheet 关闭时取消未完成的抓帧，避免位图 / composition 泄漏。
    var captureHandle by remember { mutableStateOf<ShareCaptureHandle?>(null) }
    // 旧版本运行期权限申请挂起的宿主 Activity 与待导出规格；权限回调后继续导出。
    val pendingActivity = remember { mutableStateOf<Activity?>(null) }
    val pendingSpec = remember { mutableStateOf<ShareCardSpec?>(null) }
    // 唯一 ShareCardSpec：屏幕 pager 与离屏导出共用同一份数据 + 同一个 ShareCardPage Composable。
    fun specFor(page: Int) = shareCardSpecFor(
        page = page, dateText = dateText, sessions = summary.focus.count, minutes = summary.focusMinutes,
        goal = state.goal, year = day.year, month = day.month,
        monthSessions = monthSessions, monthMinutes = monthMinutes,
        sessionDelta = sessionDelta, secDelta = secDelta,
    )

    /** 离屏出图 → 按版本/授权选落库目标 → 兜底 FileProvider 缓存 → 拉起系统分享。 */
    fun captureAndExport(activity: Activity, spec: ShareCardSpec, legacyPermitted: Boolean) {
        exporting = true
        Log.d("ActivityShare", "export start page=${spec.page + 1}")
        captureHandle = exportShareCardBitmap(activity, spec, palette, themeMode, sysDark) { bmp ->
            if (bmp == null) {
                Log.w("ActivityShare", "capture null page=${spec.page + 1}")
                onAction(ActivityAction.ShowHint("share_failed"))
                exporting = false
                return@exportShareCardBitmap
            }
            shareScope.launch {
                try {
                    val target = decideShareImageTarget(Build.VERSION.SDK_INT, legacyPermitted)
                    // 主线程抓到 Bitmap 后立刻切 IO：按目标落库；主目标失败再兜底缓存，避免阻塞主线程。
                    val uri = withContext(Dispatchers.IO) {
                        val primary = when (target) {
                            ShareImageTarget.MEDIA_STORE ->
                                runCatching { persistShareImage(activity, bmp, state.nowMs, spec.page) }
                                    .onFailure { Log.e("ActivityShare", "persist failed", it) }.getOrNull()
                            ShareImageTarget.FILE_PROVIDER_CACHE ->
                                runCatching { persistShareImageToCache(activity, bmp, state.nowMs, spec.page) }
                                    .onFailure { Log.e("ActivityShare", "cache persist failed", it) }.getOrNull()
                        }
                        primary ?: runCatching { persistShareImageToCache(activity, bmp, state.nowMs, spec.page) }
                            .onFailure { Log.e("ActivityShare", "cache fallback failed", it) }.getOrNull()
                    }
                    Log.d("ActivityShare", "persist page=${spec.page + 1} uri=$uri bmp=${bmp.width}x${bmp.height}")
                    // 切回 Main 拉起系统分享，并在用完后回收 Bitmap。
                    val ok = withContext(Dispatchers.Main) {
                        val launched = if (activity.isFinishing || activity.isDestroyed) {
                            Log.d("ActivityShare", "skip launch: activity finishing/destroyed")
                            false
                        } else {
                            // uri 为空时仍带文案走系统分享（纯文案降级），不静默失败只剩 hint。
                            runCatching { launchShare(activity, buildShareSpec(textSummary, uri)) }
                                .onFailure { Log.e("ActivityShare", "launch failed", it) }.getOrDefault(false)
                        }
                        Log.d("ActivityShare", "launch page=${spec.page + 1} ok=$launched")
                        runCatching { bmp.recycle() }
                        launched
                    }
                    if (!ok) {
                        Log.w("ActivityShare", "share failed")
                        onAction(ActivityAction.ShowHint("share_failed"))
                    }
                } finally {
                    // 取消/异常路径兜底回收，避免大位图泄漏。
                    if (!bmp.isRecycled) runCatching { bmp.recycle() }
                    exporting = false
                }
            }
        }
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val act = pendingActivity.value
        val spec = pendingSpec.value
        pendingActivity.value = null
        pendingSpec.value = null
        if (act != null && spec != null) captureAndExport(act, spec, legacyPermitted = granted)
    }

    val closeSheet = {
        captureHandle?.cancel()
        captureHandle = null
        onClose()
    }

    FocusSheetScaffold(
        onClose = closeSheet,
        minHeight = ShareMetrics.SHEET_MIN_HEIGHT_DP.dp,
        glow = true,
        glass = true,
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(
                onClick = closeSheet,
                mod = Modifier.a11y(R.string.common_close),
                size = 44.dp,
            ) { Ico.X(size = 22.dp, tint = focusTokens.ink) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.act_share_title), fontSize = 20.sp, fontWeight = focusTokens.w700, color = focusTokens.ink)
            }
            Box(Modifier.size(44.dp))
        }

        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val sidePad = ((maxWidth - ShareMetrics.CARD_WIDTH_DP.dp) / 2).coerceAtLeast(0.dp)
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = sidePad),
                pageSpacing = ShareMetrics.PAGE_SPACING_DP.dp,
                pageSize = PageSize.Fixed(ShareMetrics.CARD_WIDTH_DP.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                // 切换动画：当前页 1.0，相邻页 0.94 + 轻微透明（只读 graphicsLayer，不重组）。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(ShareMetrics.CARD_HEIGHT_DP.dp)
                        .graphicsLayer {
                            val off = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                .absoluteValue.coerceIn(0f, 1f)
                            val s = 1f - 0.06f * off
                            scaleX = s
                            scaleY = s
                            alpha = 1f - 0.12f * off
                        },
                ) {
                    ShareCardPage(specFor(page), Modifier)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { i ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(ShareMetrics.DOT_DP.dp)
                        .clip(CircleShape)
                        .background(if (i == pagerState.currentPage) focusTokens.ink else focusTokens.muted),
                )
            }
        }

        val shareExportDesc = stringResource(R.string.act_share_export_desc)
        val shareInteraction = remember { MutableInteractionSource() }
        val sharePressed by shareInteraction.collectIsPressedAsState()
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .width(ShareMetrics.CARD_WIDTH_DP.dp)
                    .height(ShareMetrics.BUTTON_HEIGHT_DP.dp)
                    .scale(if (sharePressed) Motion.pressScale else 1f)
                    .alpha(if (exporting) 0.6f else 1f)
                    .clip(RoundedCornerShape(50))
                    .background(LocalPalette.current.accent)
                    .semantics { contentDescription = shareExportDesc }
                    .clickable(interactionSource = shareInteraction, indication = null, onClick = {
                        if (exporting) return@clickable
                        val activity = ctx.findActivity()
                            ?: hostView.context.findActivity()
                        Log.d("ActivityShare", "click ctx=${ctx.javaClass.name} viewCtx=${hostView.context.javaClass.name} act=${activity?.javaClass?.name}")
                        if (activity == null) {
                            Log.w("ActivityShare", "no activity for export")
                            onAction(ActivityAction.ShowHint("share_failed"))
                            return@clickable
                        }
                        val page = pagerState.currentPage
                        val spec = specFor(page)
                        // API 24–28 写共享 MediaStore 需要旧版存储运行期权限；未授予则先申请，
                        // 回调里按授权结果继续；拒绝时由落库决策降级到 FileProvider 缓存。
                        val needsPerm = needsLegacyStoragePermission(Build.VERSION.SDK_INT)
                        val legacyGranted = !needsPerm ||
                            ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                                PackageManager.PERMISSION_GRANTED
                        if (needsPerm && !legacyGranted) {
                            pendingActivity.value = activity
                            pendingSpec.value = spec
                            storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            return@clickable
                        }
                        captureAndExport(activity, spec, legacyPermitted = legacyGranted)
                    }),
                contentAlignment = Alignment.Center,
            ) {
                if (exporting) {
                    CircularProgressIndicator(
                        color = androidx.compose.ui.graphics.Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Text(
                        stringResource(R.string.act_share_share),
                        fontSize = 17.sp, fontWeight = focusTokens.w600, color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
        }
    }
}

/** 分享文案：所选日 focus 时段 / 专注分钟 + 读书活动次数 / 分钟，全部来自 core 汇总；日期取自所选日。 */
private fun shareText(ctx: Context, d: Summary, dateText: String): String {
    val sessionNoun = ctx.resources.getQuantityString(R.plurals.act_share_session, d.focus.count)
    val activityNoun = ctx.resources.getQuantityString(R.plurals.act_share_activity, d.reading.count)
    return ctx.getString(
        R.string.act_share_summary,
        dateText,
        d.focus.count,
        sessionNoun,
        LocaleHelper.durationMin(ctx, d.focusMinutes),
        d.reading.count,
        activityNoun,
        LocaleHelper.durationMin(ctx, d.readingMinutes),
    )
}
