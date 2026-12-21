package com.meowcenzo.data

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

object AppLog {
    private const val MAX_LINES = 400
    private const val TAG = "Meowcenzo"

    private val lines = CopyOnWriteArrayList<String>()
    private var file: File? = null

    fun init(context: Context) {
        try {
            val f = File(context.filesDir, "meowcenzo.log")
            file = f
            if (f.exists() && lines.isEmpty()) {
                f.readLines().takeLast(200).forEach { lines.add(it) }
            }
        } catch (_: Exception) {
        }
    }

    fun log(msg: String) = add("I", msg)
    fun error(msg: String) = add("E", msg)

    private fun add(level: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "[$ts][$level] $msg"
        if (level == "E") Log.e(TAG, msg) else Log.i(TAG, msg)

        lines.add(line)
        while (lines.size > MAX_LINES) {
            lines.removeAt(0)
        }
        try {
            file?.appendText(line + "\n")
        } catch (_: Exception) {
        }
    }

    fun dump(): String = if (lines.isEmpty()) "(no kotlin log yet)" else lines.joinToString("\n")

    fun clear() {
        lines.clear()
        try {
            file?.writeText("")
        } catch (_: Exception) {
        }
    }
}