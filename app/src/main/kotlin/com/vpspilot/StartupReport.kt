package com.vpspilot

import android.app.Activity
import android.content.Context
import android.os.Build
import android.widget.*
import java.io.File

internal object StartupReport {
    private fun file(context: Context) = File(context.noBackupFilesDir, "last-failure.txt")

    fun summary(error: Throwable): String = buildString {
        appendLine("Android API ${Build.VERSION.SDK_INT}")
        var cause: Throwable? = error
        repeat(5) {
            val t = cause ?: return@buildString
            appendLine(t.javaClass.name)
            val frames = t.stackTrace
            (frames.take(5) + frames.filter { it.className.startsWith("com.vpspilot.") }.take(3))
                .distinct().forEach { appendLine("${it.className}.${it.methodName}:${it.lineNumber}") }
            cause = t.cause
        }
    }

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                runCatching { file(context).writeText(summary(error)) }
            } finally {
                previous.uncaughtException(thread, error)
            }
        }
    }

    fun showPrevious(activity: Activity): Boolean {
        val report = file(activity)
        val trace = runCatching { report.readText() }.getOrNull() ?: return false
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 80, 36, 56)
            addView(TextView(activity).apply {
                text = "上次运行异常 · 仅保存在本机\n长按可选择复制，或截图反馈。\n\n$trace"
                setTextIsSelectable(true)
            })
            addView(Button(activity).apply {
                text = "清除本次报告并重试"
                setOnClickListener { if (report.delete()) activity.recreate() }
            })
        }
        activity.setContentView(ScrollView(activity).apply { addView(panel) })
        return true
    }
}
