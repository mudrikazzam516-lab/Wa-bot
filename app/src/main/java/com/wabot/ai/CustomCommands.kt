package com.wabot.ai

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * A command made by the user inside the app.
 * reply: text to send. Use || between several replies to pick one at random.
 * anywhere: if true the bot also answers when a message just contains the word (no prefix needed).
 */
data class Custom(val name: String, val reply: String, val anywhere: Boolean)

object CustomCommands {
    @Synchronized
    fun all(prefs: Prefs): MutableList<Custom> {
        val arr = try { JSONArray(prefs.getRaw("custom", "[]")) } catch (e: Exception) { JSONArray() }
        val out = mutableListOf<Custom>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(Custom(o.getString("name"), o.optString("reply", ""), o.optBoolean("anywhere", false)))
        }
        return out
    }

    private fun save(prefs: Prefs, list: List<Custom>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("name", it.name).put("reply", it.reply).put("anywhere", it.anywhere))
        }
        prefs.putRaw("custom", arr.toString())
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
        all(prefs).firstOrNull { it.name.equals(name, true) }

    /** Finds a custom command whose word appears in a normal message (the "anywhere" ones). */
    fun matchKeyword(prefs: Prefs, text: String): Custom? =
        all(prefs).firstOrNull {
            it.anywhere && try {
                Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(it.name) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
                    .containsMatchIn(text)
            } catch (e: Exception) { false }
        }

    fun render(c: Custom, sender: String, chat: String): String {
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
    private fun disabledSet(prefs: Prefs): MutableSet<String> {
        val arr = try { JSONArray(prefs.getRaw("disabled", "[]")) } catch (e: Exception) { JSONArray() }
        val s = mutableSetOf<String>()
        for (i in 0 until arr.length()) s.add(arr.getString(i))
        return s
    }

    fun isDisabled(prefs: Prefs, name: String) = disabledSet(prefs).contains(name)

    @Synchronized
    fun setDisabled(prefs: Prefs, name: String, v: Boolean) {
        val s = disabledSet(prefs)
        if (v) s.add(name) else s.remove(name)
        val arr = JSONArray()
        s.forEach { arr.put(it) }
        prefs.putRaw("disabled", arr.toString())
    }
}
