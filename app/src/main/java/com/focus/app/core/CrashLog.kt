package com.focus.app.core

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import com.focus.app.R
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 崩溃现场保留：无电脑时用户能直接截图给我们。
 * 只写 filesDir/crash/last.txt，不依赖 Compose / 资源 / 任何第三方库，
 * 显示用系统 AlertDialog，避免在崩溃后的不稳定环境里二次崩溃。
 *
 * 仅未捕获异常处理器会写入 last.txt；图标切换等非致命错误走独立诊断文件，
 * 不会在这里制造假崩溃弹窗。
 */
object CrashLog {

    private const val DIR = "crash"
    private const val FILE = "last.txt"

    private fun dir(ctx: Context) = File(ctx.filesDir, DIR).apply { mkdirs() }

    fun file(ctx: Context) = File(dir(ctx), FILE)

    /** 处理器是否已安装：AtomicBoolean 保证并发回调下只注册一次。 */
    private val installed = AtomicBoolean(false)

    /** 安装未捕获异常处理器：先落盘，再交回系统默认处理（保持系统崩溃行为，不吞异常）。 */
    fun install(ctx: Context) {
        if (!installed.compareAndSet(false, true)) return
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                File(dir(app), FILE).writeText(
                    buildString {
                        appendLine("time=" + System.currentTimeMillis())
                        appendLine("thread=" + thread.name)
                        appendLine(sw.toString())
                    },
                )
            }
            prev?.uncaughtException(thread, error)
        }
    }

    /**
     * 若上次有崩溃记录，用一种极简系统对话框显示，并提供「清除」与「复制到剪贴板」两个动作。
     * 关闭（按钮 / 返回 / 点外部）或复制后即清除记录，避免下次启动反复弹同一假崩溃；
     * ClipboardManager 经安全转型，设备上不存在该服务时不崩。
     */
    fun showLastIfAny(activity: Activity) {
        val f = file(activity)
        if (!f.exists()) return
        val text = runCatching { f.readText() }.getOrNull() ?: return
        if (text.isBlank()) { runCatching { f.delete() }; return }
        val summary = text.lineSequence()
            .firstOrNull { it.startsWith("java") || it.startsWith("kotlin") || it.contains("Exception") }
            ?: text.lineSequence().take(3).joinToString(" ")
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        runCatching {
            AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.crash_title))
                .setMessage(summary.take(600) + "\n\n" + activity.getString(R.string.crash_message))
                .setPositiveButton(activity.getString(R.string.crash_copy)) { _, _ ->
                    runCatching {
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("crash", text))
                    }
                    runCatching { f.delete() }
                }
                .setNegativeButton(activity.getString(R.string.crash_close)) { _, _ ->
                    runCatching { f.delete() }
                }
                .setOnDismissListener { runCatching { f.delete() } }
                .setCancelable(true)
                .show()
        }
    }
}
