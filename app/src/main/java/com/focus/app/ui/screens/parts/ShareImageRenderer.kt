package com.focus.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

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
            CompositionLocalProvider(LocalDensity provides Density(density)) {
                Box(Modifier.requiredSize(ShareMetrics.CARD_WIDTH_DP.dp, ShareMetrics.CARD_HEIGHT_DP.dp)) {
                    ShareCardPage(spec, Modifier)
                }
            }
        }
    }
    var finished = false
    val capture = object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            if (finished) return true
            finished = true
            view.viewTreeObserver.removeOnPreDrawListener(this)
            val bmp = runCatching {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(SHARE_BITMAP_W, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(SHARE_BITMAP_H, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, SHARE_BITMAP_W, SHARE_BITMAP_H)
                Bitmap.createBitmap(SHARE_BITMAP_W, SHARE_BITMAP_H, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }.getOrNull()
            decor.post { runCatching { decor.removeView(view) } }
            view.post { onDone(bmp) }
            return true
        }
    }
    decor.addView(view)
    view.viewTreeObserver.addOnPreDrawListener(capture)
    // 兜底：个别机型离屏视图不触发 preDraw（例如父层被裁剪），下一帧直接尝试抓取并清理。
    view.postDelayed({
        if (!finished) {
            finished = true
            runCatching { view.viewTreeObserver.removeOnPreDrawListener(capture) }
            val bmp = runCatching {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(SHARE_BITMAP_W, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(SHARE_BITMAP_H, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, SHARE_BITMAP_W, SHARE_BITMAP_H)
                Bitmap.createBitmap(SHARE_BITMAP_W, SHARE_BITMAP_H, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }.getOrNull()
            runCatching { decor.removeView(view) }
            onDone(bmp)
        }
    }, 1200L)
}
