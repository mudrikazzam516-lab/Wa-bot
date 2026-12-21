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

    var replyPrivate: Boolean     // also answer private (1-to-1) chats
        get() = sp.getBoolean("replyPrivate", false)
        set(v) = putBool("replyPrivate", v)

    var gamesEnabled: Boolean
        get() = sp.getBoolean("gamesEnabled", true)
        set(v) = putBool("gamesEnabled", v)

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
        get() = sp.getInt("cooldown", 0)
        set(v) { sp.edit().putInt("cooldown", v).apply() }
}
