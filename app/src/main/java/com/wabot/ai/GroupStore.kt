package com.wabot.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Chat(val name: String, var type: String, var enabled: Boolean)

/** Remembers the groups / communities the bot knows about and which ones are switched on. */
object GroupStore {
    private const val KEY = "groups"

    private var cache: MutableList<Chat>? = null

    @Synchronized
    fun all(ctx: Context): MutableList<Chat> {
        val c = cache ?: run {
            val arr = try { JSONArray(Prefs(ctx).getRaw(KEY, "[]")) } catch (e: Exception) { JSONArray() }
            val out = mutableListOf<Chat>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Chat(o.getString("name"), o.optString("type", "group"), o.optBoolean("enabled", false)))
            }
            cache = out
            out
        }
        return c.map { it.copy() }.toMutableList()   // copies, so callers can edit freely
    }

    private fun save(ctx: Context, list: List<Chat>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("name", it.name).put("type", it.type).put("enabled", it.enabled))
        }
        Prefs(ctx).putRaw(KEY, arr.toString())
        cache = list.map { it.copy() }.toMutableList()
    }

    /** Called when a group message notification shows up. New groups start switched OFF. */
    @Synchronized
    fun discover(ctx: Context, name: String) {
        val l = all(ctx)
        if (l.none { it.name.equals(name, true) }) {
            val type = if (name.contains("communit", true)) "community" else "group"
            l.add(Chat(name, type, false))
            save(ctx, l)
        }
    }

    @Synchronized
    fun add(ctx: Context, name: String, type: String, enabled: Boolean = true) {
        val l = all(ctx)
        val existing = l.firstOrNull { it.name.equals(name, true) }
        if (existing != null) { existing.type = type; existing.enabled = enabled }
        else l.add(Chat(name, type, enabled))
        save(ctx, l)
    }

    @Synchronized
    fun isEnabled(ctx: Context, name: String): Boolean =
        all(ctx).any { it.name.equals(name, true) && it.enabled }

    @Synchronized
    fun setEnabled(ctx: Context, name: String, v: Boolean) {
        val l = all(ctx)
        l.filter { it.name.equals(name, true) }.forEach { it.enabled = v }
        save(ctx, l)
    }

    @Synchronized
    fun setAll(ctx: Context, v: Boolean) {
        val l = all(ctx)
        l.forEach { it.enabled = v }
        save(ctx, l)
    }

    @Synchronized
    fun setType(ctx: Context, name: String, type: String) {
        val l = all(ctx)
        l.filter { it.name.equals(name, true) }.forEach { it.type = type }
        save(ctx, l)
    }

    @Synchronized
    fun remove(ctx: Context, name: String) {
        val l = all(ctx)
        l.removeAll { it.name.equals(name, true) }
        save(ctx, l)
    }
}
