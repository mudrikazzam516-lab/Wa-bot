package com.wabot.ai

import android.content.Context
import android.content.SharedPreferences

class Prefs(ctx: Context) {
    private val sp: SharedPreferences =
        ctx.applicationContext.getSharedPreferences("wabot", Context.MODE_PRIVATE)

    fun getRaw(key: String, def: String): String = sp.getString(key, def) ?: def
    fun putRaw(key: String, v: String) { sp.edit().putString(key, v).apply() }

    private fun putBool(key: String, v: Boolean) { sp.edit().putBoolean(key, v).apply() }

    var botEnabled: Boolean
        get() = sp.getBoolean("botEnabled", false)
        set(v) = putBool("botEnabled", v)

    var aiAll: Boolean            // AI answers every message in enabled chats
        get() = sp.getBoolean("aiAll", false)
        set(v) = putBool("aiAll", v)

    var replyPrivate: Boolean     // also answer private (1-to-1) chats
        get() = sp.getBoolean("replyPrivate", false)
        set(v) = putBool("replyPrivate", v)

    var gamesEnabled: Boolean
        get() = sp.getBoolean("gamesEnabled", true)
        set(v) = putBool("gamesEnabled", v)

    var provider: String          // "anthropic" or "openai"
        get() = getRaw("provider", "anthropic")
        set(v) = putRaw("provider", v)

    var apiKey: String
        get() = getRaw("apiKey", "")
        set(v) = putRaw("apiKey", v)

    var apiUrl: String
        get() = getRaw("apiUrl", "")
        set(v) = putRaw("apiUrl", v)

    var model: String
        get() = getRaw("model", "")
        set(v) = putRaw("model", v)

    var persona: String
        get() = getRaw("persona", DEFAULT_PERSONA)
        set(v) = putRaw("persona", v)

    var prefix: String
        get() = getRaw("prefix", ".")
        set(v) = putRaw("prefix", v)

    var replyTag: String
        get() = getRaw("replyTag", "🤖 ")
        set(v) = putRaw("replyTag", v)

    var botName: String
        get() = getRaw("botName", "WaBot")
        set(v) = putRaw("botName", v)

    var cooldownSec: Int
        get() = sp.getInt("cooldown", 2)
        set(v) { sp.edit().putInt("cooldown", v).apply() }

    companion object {
        const val DEFAULT_PERSONA =
            "You are a friendly, helpful WhatsApp assistant inside a group chat. " +
            "Keep answers short (under 800 characters), clear, and use plain text with light WhatsApp formatting like *bold*."
    }
}
