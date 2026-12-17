package com.focus.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.focus.app.core.FocusTheme
import com.focus.app.core.Palette
import com.focus.app.core.ThemeMode

internal const val SHARE_BITMAP_W = 1080
internal const val SHARE_BITMAP_H = 1000

/** 从任意 Context 找到宿主 Activity；找不到返回 null（导出降级为无图分享文案）。 */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 分享导出（R27 架构）：不维护第二套 Canvas 绘制，直接把当前页的 [ShareCardSpec] 交给与屏幕
 * 完全相同的 [ShareCardPage] Composable，经离屏 ComposeView 以 1080×1000 高分辨率渲染成 Bitmap。
 * 离屏视图挂在宿主 decor 的屏幕外位置（translationX 负值 + 透明），不闪屏、不参与业务布局；
 * 绘制完成后由回调交付 Bitmap 并异步移除。
 */
internal fun exportShareCardBitmap(
    activity: Activity,
    spec: ShareCardSpec,
    palette: Palette,
    mode: ThemeMode,
    systemDark: Boolean,
    onDone: (Bitmap?) -> Unit,
) {
    val decor = activity.window?.decorView as? ViewGroup
    if (decor == null) { onDone(null); return }
    val density = SHARE_BITMAP_W / ShareMetrics.CARD_WIDTH_DP
    val view = ComposeView(activity).apply {
        layoutParams = ViewGroup.LayoutParams(SHARE_BITMAP_W, SHARE_BITMAP_H)
        translationX = -(SHARE_BITMAP_W + 200).toFloat()
        alpha = 0f
        setContent {
            // 关键：离屏 ComposeView 必须提供 LocalPalette / 主题令牌，否则 ShareCardPage 读
            // LocalPalette.current 会抛 "Palette not provided via FocusTheme"，位图与落库全失败。
            FocusTheme(palette, mode, systemDark) {
                CompositionLocalProvider(LocalDensity provides Density(density)) {
                    Box(Modifier.requiredSize(ShareMetrics.CARD_WIDTH_DP.dp, ShareMetrics.CARD_HEIGHT_DP.dp)) {
                        ShareCardPage(spec, Modifier)
                    }
                }
            }
        }
    }
    var finished = false
    fun releaseView() {
        // R28：先 disposeComposition 释放离屏 Compose 的 Recomposer/快照订阅，再从 decor 移除，
        // 避免每次导出泄漏 composition 与观察者。
        runCatching { view.disposeComposition() }
            .onFailure { Log.w("ActivityShare", "disposeComposition failed", it) }
        runCatching { decor.removeView(view) }
            .onFailure { Log.w("ActivityShare", "removeView failed", it) }
    }
    fun captureNow() {
        if (finished) return
        finished = true
        val bmp = runCatching {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(SHARE_BITMAP_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SHARE_BITMAP_H, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, SHARE_BITMAP_W, SHARE_BITMAP_H)
            Bitmap.createBitmap(SHARE_BITMAP_W, SHARE_BITMAP_H, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }.onFailure { Log.e("ActivityShare", "capture failed", it) }.getOrNull()
        Log.d("ActivityShare", "captureNow bmp=${bmp != null} ${bmp?.width}x${bmp?.height}")
        releaseView()
        onDone(bmp)
    }
    decor.addView(view)
    // 离屏 Compose 需要先完成一次 composition + layout + draw 再抓取；固定延迟保证首帧已绘制，
    // 同时不依赖会被 removeView 清空的 View.post 回调（R27 run 49981315073 导出文件缺失根因）。
    decor.postDelayed({
        if (finished) return@postDelayed
        // R28：延迟回调期间宿主 Activity 可能已销毁；直接放弃抓取并释放离屏视图，避免泄漏/闪退。
        if (activity.isFinishing || activity.isDestroyed) {
            finished = true
            Log.d("ActivityShare", "skip capture: activity finishing/destroyed")
            releaseView()
            return@postDelayed
        }
        captureNow()
    }, 420L)
}
