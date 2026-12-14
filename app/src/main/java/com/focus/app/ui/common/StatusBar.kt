package com.focus.app.ui.common

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.core.AppState
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Tok
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 自绘状态栏（B4）：替代系统状态栏，所有屏幕共享同一外壳顶部。
 *
 * 几何（设计稿 1170×2532 @3x 实测，÷3 折算 dp）：
 * - 整栏高 44dp；时间墨迹 x32.3 / y19.3 / 高 13.3 ≈ 16sp w700；
 * - 右侧簇右距 26.7dp：四枚点阵 + WiFi + 电量。
 *
 * 数据真实性：
 * - 时间读 [AppState.clock]（生产即系统墙钟），格式跟随语言与系统 12/24 小时制；
 * - 电量读 [BatteryManager] 真实容量；WiFi 读 [ConnectivityManager] 真实传输类型；
 * - 服务不可用（测试 / 无设备环境）时降级为轮廓，不写死电量或 WiFi 状态。
 */
@Composable
internal fun StatusBar(st: AppState, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val now = st.now
    val cal = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
    val locale: Locale = remember(st.lang) { LocaleHelper.toLocale(st.lang) }
    val is24h = remember(ctx) { runCatching { android.text.format.DateFormat.is24HourFormat(ctx) }.getOrDefault(true) }
    val pattern = if (is24h) "HH:mm" else "h:mm"
    val timeText = remember(now, locale, pattern) { SimpleDateFormat(pattern, locale).format(Date(now)) }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val isNight = hour < 6 || hour >= 19

    val batteryPct = remember(ctx) { readBatteryPct(ctx) }
    val wifiOn = remember(ctx) { readWifiOn(ctx) }

    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(start = 32.3.dp, end = 26.7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = timeText,
                fontSize = 16.sp,
                fontWeight = FontWeight(700),
                color = Tok.ink,
                maxLines = 1,
            )
            if (isNight) {
                MoonIcon(Modifier.size(15.dp), Tok.ink)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            DotsIcon(Modifier.size(16.dp, 5.dp))
            WifiIcon(Modifier.size(17.dp, 13.dp), active = wifiOn != false)
            BatteryIcon(Modifier.size(25.dp, 12.dp), pct = batteryPct)
        }
    }
}

/** 读取真实电量百分比；服务不可用返回 null（画空轮廓，不写死数值）。 */
private fun readBatteryPct(ctx: Context): Int? = runCatching {
    val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return@runCatching null
    bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 1..100 }
}.getOrNull()

/** 读取当前网络是否走 WiFi；能力查询不可用返回 null。 */
private fun readWifiOn(ctx: Context): Boolean? = runCatching {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        ?: return@runCatching null
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching null
    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
}.getOrNull()

/** 夜间月亮：实心圆 + 底色圆错位叠出月牙。 */
@Composable
private fun MoonIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val r = size.minDimension * 0.46f
        drawCircle(tint, radius = r, center = Offset(size.width * 0.44f, size.height * 0.5f))
        drawCircle(Tok.bg, radius = r * 0.92f, center = Offset(size.width * 0.66f, size.height * 0.38f))
    }
}

/** 四枚浅灰点阵（原型状态簇左侧占位点）。 */
@Composable
private fun DotsIcon(modifier: Modifier) {
    Canvas(modifier) {
        val dotR = size.height * 0.18f
        val gap = (size.width - dotR * 2) / 3f
        repeat(4) { i ->
            drawCircle(
                Color(0xFFC4C8CE),
                radius = dotR,
                center = Offset(dotR + i * gap, size.height / 2f),
            )
        }
    }
}

/** WiFi：两道弧 + 底点；无 WiFi 时降为浅色。 */
@Composable
private fun WifiIcon(modifier: Modifier, active: Boolean) {
    val tint = if (active) Tok.ink else Tok.faint
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = h * 0.16f
        val cx = w / 2f
        val dotY = h * 0.86f
        drawCircle(tint, radius = h * 0.12f, center = Offset(cx, dotY))
        // 两道向上张开的弧（从左下到右上，顶部居中）
        listOf(h * 0.30f, h * 0.52f).forEachIndexed { i, rad ->
            val arcW = rad * 2f
            drawArc(
                color = tint,
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - rad, dotY - rad - h * 0.06f),
                size = Size(arcW, arcW),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/** 电量：圆角轮廓 + 按真实百分比填充 + 右侧电极；pct 为 null 时只画空轮廓。 */
@Composable
private fun BatteryIcon(modifier: Modifier, pct: Int?) {
    val outline = Color(0xFFA9AEB6)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bodyW = w * 0.82f
        val stroke = h * 0.12f
        val radius = h * 0.28f
        // 电极
        drawRoundRect(
            color = outline,
            topLeft = Offset(bodyW + w * 0.05f, h * 0.32f),
            size = Size(w * 0.08f, h * 0.36f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.04f, h * 0.18f),
        )
        // 轮廓
        drawRoundRect(
            color = outline,
            topLeft = Offset(0f, 0f),
            size = Size(bodyW, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
        )
        // 真实电量填充（两侧留轮廓内边距）
        if (pct != null) {
            val pad = stroke * 1.4f
            val innerW = bodyW - pad * 2
            val fillW = innerW * (pct / 100f).coerceIn(0f, 1f)
            if (fillW > pad) {
                drawRoundRect(
                    color = Tok.ink,
                    topLeft = Offset(pad, pad),
                    size = Size(fillW, h - pad * 2),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius * 0.6f, radius * 0.6f),
                )
            }
        }
    }
}
