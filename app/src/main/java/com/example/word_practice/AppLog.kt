package com.example.word_practice

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 简单的文件日志，便于在卓易通等无 ADB 环境下排查问题 */
object AppLog {

    private const val MAX_LINES = 500
    private var file: File? = null

    fun init(context: Context) {
        file = File(context.filesDir, "app.log")
    }

    fun d(tag: String, msg: String) = log("D", tag, msg)
    fun w(tag: String, msg: String) = log("W", tag, msg)
    fun e(tag: String, msg: String) = log("E", tag, msg)

    private fun log(level: String, tag: String, msg: String) {
        val f = file ?: return
        val ts = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$ts $level/$tag: $msg\n"
        try {
            val lines = if (f.exists()) f.readLines() else emptyList()
            val trimmed = if (lines.size >= MAX_LINES) lines.takeLast(MAX_LINES - 1) else lines
            f.writeText(trimmed.joinToString("\n") + (if (trimmed.isNotEmpty()) "\n" else "") + line)
        } catch (_: Exception) {
        }
        android.util.Log.println(
            when (level) {
                "E" -> android.util.Log.ERROR
                "W" -> android.util.Log.WARN
                else -> android.util.Log.DEBUG
            },
            tag, msg,
        )
    }

    fun readAll(): String {
        val f = file ?: return "日志文件未初始化"
        return if (f.exists()) f.readText() else "暂无日志"
    }

    fun clear() {
        file?.delete()
    }
}
