package com.wabot.ai

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * A command made by the user inside the app.
 * reply: text to send (|| = random pick), or JavaScript code when advanced = true.
 * anywhere: also answer when a message simply contains the word (no prefix needed).
 */
data class Custom(
    val name: String,
    val reply: String,
    val anywhere: Boolean,
    val advanced: Boolean = false
)

object CustomCommands {
    // kept in memory so replies are instant (no JSON parsing for every message)
    private var cache: List<Custom>? = null
    private var disabledCache: Set<String>? = null

    @Synchronized
    private fun load(prefs: Prefs): List<Custom> {
        cache?.let { return it }
        val arr = try { JSONArray(prefs.getRaw("custom", "[]")) } catch (e: Exception) { JSONArray() }
        val out = mutableListOf<Custom>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                Custom(
                    o.getString("name"), o.optString("reply", ""),
                    o.optBoolean("anywhere", false), o.optBoolean("advanced", false)
                )
            )
        }
        cache = out
        return out
    }

    @Synchronized
    fun all(prefs: Prefs): MutableList<Custom> = load(prefs).toMutableList()

    private fun save(prefs: Prefs, list: List<Custom>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("name", it.name).put("reply", it.reply)
                    .put("anywhere", it.anywhere).put("advanced", it.advanced)
            )
        }
        prefs.putRaw("custom", arr.toString())
        cache = list.toList()
    }

    @Synchronized
    fun put(prefs: Prefs, c: Custom) {
        val l = all(prefs)
        l.removeAll { it.name.equals(c.name, true) }
        l.add(c)
        save(prefs, l)
    }

    @Synchronized
    fun remove(prefs: Prefs, name: String) {
        val l = all(prefs)
        l.removeAll { it.name.equals(name, true) }
        save(prefs, l)
    }

    fun find(prefs: Prefs, name: String): Custom? =
        load(prefs).firstOrNull { it.name.equals(name, true) }

    /** Finds a custom command whose word appears in a normal message (the "anywhere" ones). */
    fun matchKeyword(prefs: Prefs, text: String): Custom? =
        load(prefs).firstOrNull {
            it.anywhere && try {
                Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(it.name) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
                    .containsMatchIn(text)
            } catch (e: Exception) { false }
        }

    fun render(prefs: Prefs, c: Custom, sender: String, chat: String, text: String, args: String): String {
        if (c.advanced) return ScriptEngine.run(c.reply, prefs, chat, sender, text, args)
        val options = c.reply.split("||").map { it.trim() }.filter { it.isNotEmpty() }
        val pick = options.randomOrNull() ?: ""
        val now = Date()
        return pick
            .replace("\\n", "\n")
            .replace("{sender}", sender)
            .replace("{chat}", chat)
            .replace("{time}", SimpleDateFormat("HH:mm", Locale.getDefault()).format(now))
            .replace("{date}", SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(now))
            .replace("{random}", Random.nextInt(1, 101).toString())
    }

    // ---- turning built-in commands off ----
    @Synchronized
    private fun disabledSet(prefs: Prefs): Set<String> {
        disabledCache?.let { return it }
        val arr = try { JSONArray(prefs.getRaw("disabled", "[]")) } catch (e: Exception) { JSONArray() }
        val s = mutableSetOf<String>()
        for (i in 0 until arr.length()) s.add(arr.getString(i))
        disabledCache = s
        return s
    }

    fun isDisabled(prefs: Prefs, name: String) = disabledSet(prefs).contains(name)

    @Synchronized
    fun setDisabled(prefs: Prefs, name: String, v: Boolean) {
        val s = disabledSet(prefs).toMutableSet()
        if (v) s.add(name) else s.remove(name)
        val arr = JSONArray()
        s.forEach { arr.put(it) }
        prefs.putRaw("disabled", arr.toString())
        disabledCache = s
    }
}
