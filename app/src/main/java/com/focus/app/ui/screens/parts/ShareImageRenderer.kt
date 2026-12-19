package com.focus.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.focus.app.core.FocusDimensTokens
import com.focus.app.core.FocusGlassTokens
import com.focus.app.core.FocusMotionTokens
import com.focus.app.core.LocalFocusColors
import com.focus.app.core.LocalFocusDimens
import com.focus.app.core.LocalFocusGlass
import com.focus.app.core.LocalFocusMotion
import com.focus.app.core.LocalPalette
import com.focus.app.core.Palette
import com.focus.app.core.ThemeMode
import com.focus.app.core.resolveThemeTokens
import com.focus.app.core.toFocusColors
import com.focus.app.ui.screens.parts.ShareCardPage
import com.focus.app.ui.screens.parts.ShareCardSpec
import com.focus.app.ui.screens.parts.ShareMetrics

internal const val SHARE_BITMAP_W = 1080
internal const val SHARE_BITMAP_H = 1000

/** 从任意 Context 找到宿主 Activity；找不到返回 null（导出降级为无图分享文案）。 */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 离屏导出句柄：取消挂起的抓帧监听 / 超时回调并释放离屏视图，
 * 避免 sheet 在首帧前关闭时残留 1080×1000 ARGB_8888 位图与 composition。
 */
internal class ShareCaptureHandle internal constructor(
    private val view: ComposeView,
    private val decor: ViewGroup?,
    private val listener: ViewTreeObserver.OnPreDrawListener,
    private val timeoutRunnable: Runnable,
    private val onDone: (Bitmap?) -> Unit,
) {
    @Volatile
    private var finished = false

    /** 取消导出：释放离屏视图，不交付位图。 */
    fun cancel() {
        if (finished) return
        finished = true
        release()
        onDone(null)
    }

    internal fun complete(bmp: Bitmap?) {
        if (finished) {
            bmp?.let { runCatching { it.recycle() } }
            return
        }
        finished = true
        release()
        onDone(bmp)
    }

    private fun release() {
        runCatching { decor?.removeCallbacks(timeoutRunnable) }
        runCatching { view.viewTreeObserver.removeOnPreDrawListener(listener) }
        runCatching { view.disposeComposition() }
        runCatching { decor?.removeView(view) }
    }
}

/**
 * 分享导出（R27 架构）：不维护第二套 Canvas 绘制，直接把当前页的 [ShareCardSpec] 交给与屏幕
 * 完全相同的 [ShareCardPage] Composable，经离屏 ComposeView 以 1080×1000 高分辨率渲染成 Bitmap。
 * 离屏视图挂在宿主 decor 的屏幕外位置（translationX 负值 + 透明），不闪屏、不参与业务布局；
 * 首帧预绘制回调后抓取位图并释放视图；sheet 关闭时经 [ShareCaptureHandle.cancel] 取消未完成抓帧。
 *
 * 主题隔离：离屏组合只按入参 [mode] / [systemDark] 解析自己的明/暗令牌快照并经 LocalFocus*
 * 显式提供，不读取宿主组合的主题，也不写任何全局 Tok 状态；宿主明暗切换不影响离屏卡片取色。
 */
internal fun exportShareCardBitmap(
    activity: Activity,
    spec: ShareCardSpec,
    palette: Palette,
    mode: ThemeMode,
    systemDark: Boolean,
    onDone: (Bitmap?) -> Unit,
): ShareCaptureHandle {
    val decor = activity.window?.decorView as? ViewGroup
    val density = SHARE_BITMAP_W / ShareMetrics.CARD_WIDTH_DP
    // 离屏令牌快照：纯函数解析，与宿主当前主题互不影响。
    val offTokens = resolveThemeTokens(mode, systemDark)
    val offColors = offTokens.toFocusColors()
    val offGlass = FocusGlassTokens.from(dark = offTokens.dark)
    val offDimens = FocusDimensTokens.fromStatic()
    val offMotion = FocusMotionTokens.fromStatic()
    val view = ComposeView(activity).apply {
        layoutParams = ViewGroup.LayoutParams(SHARE_BITMAP_W, SHARE_BITMAP_H)
        translationX = -(SHARE_BITMAP_W + 200).toFloat()
        alpha = 0f
        setContent {
            CompositionLocalProvider(LocalPalette provides palette) {
                CompositionLocalProvider(
                    LocalFocusColors provides offColors,
                    LocalFocusGlass provides offGlass,
                    LocalFocusDimens provides offDimens,
                    LocalFocusMotion provides offMotion,
                ) {
                    CompositionLocalProvider(LocalDensity provides Density(density)) {
                        Box(Modifier.requiredSize(ShareMetrics.CARD_WIDTH_DP.dp, ShareMetrics.CARD_HEIGHT_DP.dp)) {
                            ShareCardPage(spec, Modifier)
                        }
                    }
                }
            }
        }
    }

    var captured = false
    // 句柄先以可空占位，监听 / 回调闭包捕获该引用；构造完成后再赋值，避免前向引用。
    var handle: ShareCaptureHandle? = null

    fun captureNow() {
        if (captured) return
        captured = true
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
        handle?.complete(bmp)
    }

    val listener = object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            view.viewTreeObserver.removeOnPreDrawListener(this)
            if (activity.isFinishing || activity.isDestroyed) {
                handle?.complete(null)
                return false
            }
            captureNow()
            return false
        }
    }
    val timeoutRunnable = Runnable { captureNow() }
    handle = ShareCaptureHandle(view, decor, listener, timeoutRunnable, onDone)

    val boundHandle = requireNotNull(handle)
    if (decor == null) {
        boundHandle.complete(null)
        return boundHandle
    }
    decor.addView(view)
    view.viewTreeObserver.addOnPreDrawListener(listener)
    // 兜底：预绘制监听因离屏视图 quirks 未触发时，短延迟后抓一次；句柄取消时一并移除回调。
    decor.postDelayed(timeoutRunnable, 420L)
    return boundHandle
}
