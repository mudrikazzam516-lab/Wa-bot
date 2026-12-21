package com.wabot.ai

import org.json.JSONObject
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import org.mozilla.javascript.Context as JsContext

/** Functions that advanced (JavaScript) commands can call. Keep the methods public. */
class ScriptApi(private val prefs: Prefs, private val chat: String, private val sender: String) {
    val out = StringBuilder()

    fun say(s: String) {
        if (out.isNotEmpty()) out.append("\n")
        out.append(s)
    }

    fun rand(min: Int, max: Int): Int = if (max < min) min else Random.nextInt(min, max + 1)
    fun get(key: String): String = ScriptStore.get(prefs, chat, key)
    fun set(key: String, value: String) { ScriptStore.set(prefs, chat, key, value) }
    fun points(): Int = Scores.of(prefs, chat, sender)
    fun addPoints(n: Int) { Scores.add(prefs, chat, sender, n) }
    fun time(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    fun date(): String = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
}

/** Values saved by scripts with set("key","value"), kept separately for every chat. */
object ScriptStore {
    @Synchronized
    fun get(prefs: Prefs, chat: String, key: String): String {
        val root = try { JSONObject(prefs.getRaw("scriptstore", "{}")) } catch (e: Exception) { JSONObject() }
        return root.optJSONObject(chat)?.optString(key, "") ?: ""
    }

    @Synchronized
    fun set(prefs: Prefs, chat: String, key: String, value: String) {
        val root = try { JSONObject(prefs.getRaw("scriptstore", "{}")) } catch (e: Exception) { JSONObject() }
        val room = root.optJSONObject(chat) ?: JSONObject().also { root.put(chat, it) }
        room.put(key, value)
        prefs.putRaw("scriptstore", root.toString())
    }
}

object ScriptEngine {
    private class Factory : ContextFactory() {
        val start = ThreadLocal<Long>()

        override fun makeContext(): JsContext {
            val cx = super.makeContext()
            cx.optimizationLevel = -1                 // required on Android (no runtime bytecode)
            cx.languageVersion = JsContext.VERSION_ES6
            cx.instructionObserverThreshold = 20000
            return cx
        }

        override fun observeInstructionCount(cx: JsContext?, instructionCount: Int) {
            val s = start.get() ?: return
            if (System.currentTimeMillis() - s > 1500) throw Error("script took too long")
        }
    }

    private val factory = Factory()

    // only pure JavaScript here; everything that needs the app is added as plain functions below
    private const val PRELUDE = """
var argv = args.trim() === "" ? [] : args.trim().split(/\s+/);
function pick(arr) { return arr[Math.floor(Math.random() * arr.length)]; }
"""

    private fun str(a: List<Any?>, i: Int): String = if (i < a.size) JsContext.toString(a[i]) else ""
    private fun num(a: List<Any?>, i: Int): Int = if (i < a.size) JsContext.toNumber(a[i]).toInt() else 0

    /** Adds a JavaScript function that runs Kotlin code (no Java reflection involved). */
    private fun def(scope: Scriptable, name: String, body: (List<Any?>) -> Any?) {
        val f = object : BaseFunction() {
            override fun call(
                cx: JsContext?, s: Scriptable?, thisObj: Scriptable?, args: Array<out Any?>?
            ): Any? = body(args?.toList() ?: emptyList())
        }
        ScriptRuntime.setFunctionProtoAndParent(f, scope)
        ScriptableObject.putProperty(scope, name, f)
    }

    fun run(code: String, prefs: Prefs, chat: String, sender: String, text: String, args: String): String {
        val api = ScriptApi(prefs, chat, sender)
        val clean = code.replace('“', '"').replace('”', '"').replace('‘', '\'').replace('’', '\'')
        val cx = factory.enterContext()
        try {
            factory.start.set(System.currentTimeMillis())
            val scope = cx.initSafeStandardObjects()

            def(scope, "say") { a -> api.say(str(a, 0)); Undefined.instance }
            def(scope, "rand") { a -> api.rand(num(a, 0), num(a, 1)).toDouble() }
            def(scope, "get") { a -> api.get(str(a, 0)) }
            def(scope, "set") { a -> api.set(str(a, 0), str(a, 1)); Undefined.instance }
            def(scope, "points") { _ -> api.points().toDouble() }
            def(scope, "addPoints") { a -> api.addPoints(num(a, 0)); Undefined.instance }
            def(scope, "time") { _ -> api.time() }
            def(scope, "date") { _ -> api.date() }

            ScriptableObject.putProperty(scope, "sender", sender)
            ScriptableObject.putProperty(scope, "chat", chat)
            ScriptableObject.putProperty(scope, "text", text)
            ScriptableObject.putProperty(scope, "args", args)
            ScriptableObject.putProperty(scope, "prefix", prefs.prefix)

            cx.evaluateString(scope, PRELUDE, "prelude", 1, null)
            val result = cx.evaluateString(scope, "(function(){\n$clean\n})()", "command", 1, null)
            val ret = if (result == null || result is Undefined) "" else JsContext.toString(result)
            val said = api.out.toString()
            return when {
                ret.isNotEmpty() && said.isNotEmpty() -> said + "\n" + ret
                ret.isNotEmpty() -> ret
                else -> said
            }
        } catch (e: Throwable) {
            return "⚠️ Script error: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(150)
        } finally {
            JsContext.exit()
        }
    }
}
