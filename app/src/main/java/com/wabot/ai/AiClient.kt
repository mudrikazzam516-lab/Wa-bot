package com.wabot.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Talks to Anthropic (Claude) or any OpenAI-compatible chat endpoint. */
object AiClient {
    const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
    const val OPENAI_URL = "https://api.openai.com/v1/chat/completions"
    const val ANTHROPIC_MODEL = "claude-sonnet-4-5"
    const val OPENAI_MODEL = "gpt-4o-mini"

    /** history = list of (role, content) where role is "user" or "assistant". */
    fun ask(prefs: Prefs, history: List<Pair<String, String>>, userText: String): String {
        if (prefs.apiKey.isBlank()) {
            return "⚠️ AI is not set up yet. Open the WaBot app and add an API key."
        }
        return try {
            val answer = if (prefs.provider == "anthropic") anthropic(prefs, history, userText)
            else openAi(prefs, history, userText)
            answer.take(3500)
        } catch (e: Exception) {
            "⚠️ AI error: ${e.message?.take(160)}"
        }
    }

    private fun anthropic(prefs: Prefs, history: List<Pair<String, String>>, userText: String): String {
        val msgs = JSONArray()
        history.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject()
            .put("model", prefs.model.ifBlank { ANTHROPIC_MODEL })
            .put("max_tokens", 600)
            .put("system", prefs.persona)
            .put("messages", msgs)
        val url = prefs.apiUrl.ifBlank { ANTHROPIC_URL }
        val resp = post(
            url,
            mapOf(
                "content-type" to "application/json",
                "x-api-key" to prefs.apiKey,
                "anthropic-version" to "2023-06-01"
            ),
            body.toString()
        )
        val arr = JSONObject(resp).getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("type") == "text") sb.append(o.optString("text"))
        }
        return sb.toString().trim().ifEmpty { "(no answer)" }
    }

    private fun openAi(prefs: Prefs, history: List<Pair<String, String>>, userText: String): String {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", prefs.persona))
        history.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject()
            .put("model", prefs.model.ifBlank { OPENAI_MODEL })
            .put("max_tokens", 600)
            .put("messages", msgs)
        val url = prefs.apiUrl.ifBlank { OPENAI_URL }
        val resp = post(
            url,
            mapOf(
                "content-type" to "application/json",
                "Authorization" to "Bearer ${prefs.apiKey}"
            ),
            body.toString()
        )
        val text = JSONObject(resp).getJSONArray("choices")
            .getJSONObject(0).getJSONObject("message").optString("content")
        return text.trim().ifEmpty { "(no answer)" }
    }

    private fun post(url: String, headers: Map<String, String>, body: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 45000
        c.doOutput = true
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) throw RuntimeException("HTTP $code ${text.take(150)}")
        return text
    }
}
