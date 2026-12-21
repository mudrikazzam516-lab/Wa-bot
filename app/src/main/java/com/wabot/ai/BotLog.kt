package com.wabot.ai

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small on-phone log so we can see what the bot saw and why it did (or didn't) answer. */
object BotLog {
    private val lines = ArrayList<String>()
    private var loaded = false

    private fun load(prefs: Prefs) {
        if (!loaded) {
            lines.addAll(prefs.getRaw("log", "").split("\n").filter { it.isNotBlank() })
            loaded = true
        }
    }

    @Synchronized
    fun add(prefs: Prefs, line: String) {
        load(prefs)
        val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        lines.add("$t $line")
        while (lines.size > 80) lines.removeAt(0)
        prefs.putRaw("log", lines.joinToString("\n"))
    }

    @Synchronized
    fun text(prefs: Prefs): String {
        load(prefs)
        return lines.joinToString("\n")
    }

    @Synchronized
    fun clear(prefs: Prefs) {
        lines.clear()
        loaded = true
        prefs.putRaw("log", "")
    }
}
