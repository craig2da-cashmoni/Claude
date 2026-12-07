package com.craig.claudewatch

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class ChatMessage(val role: String, val text: String) // role: user | assistant | error

object ClaudeClient {
    private const val API_URL = "https://api.anthropic.com/v1/messages"
    private const val API_VERSION = "2023-06-01"

    private const val SYSTEM_PROMPT =
        "You are Claude, answering on a small round smartwatch screen and often read aloud. " +
            "Keep answers short: usually 1-4 sentences, plain text only, no markdown, no bullet " +
            "symbols, no tables, no links. Lead with the answer. If the user wants more detail " +
            "they will ask. The user is based in KwaZulu-Natal, South Africa; use metric units and Rand."

    /** Sends the conversation and returns Claude's reply text. Runs blocking: call off the main thread. */
    fun send(apiKey: String, model: String, history: List<ChatMessage>, webSearch: Boolean): String {
        if (apiKey.isBlank()) throw IOException("Add your API key in Settings")
        try {
            val messages = JSONArray()
            history.forEach {
                messages.put(JSONObject().put("role", it.role).put("content", it.text))
            }
            val reply = StringBuilder()
            // Loop handles "pause_turn" which can happen during longer web searches.
            for (attempt in 0 until 4) {
                val body = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 700)
                    .put("system", SYSTEM_PROMPT)
                    .put("messages", messages)
                if (webSearch) {
                    body.put(
                        "tools", JSONArray().put(
                            JSONObject()
                                .put("type", "web_search_20250305")
                                .put("name", "web_search")
                                .put("max_uses", 3)
                        )
                    )
                }
                val res = post(apiKey, body)
                val content = res.optJSONArray("content") ?: JSONArray()
                for (i in 0 until content.length()) {
                    val block = content.getJSONObject(i)
                    if (block.optString("type") == "text") reply.append(block.optString("text"))
                }
                if (res.optString("stop_reason") != "pause_turn") break
                messages.put(JSONObject().put("role", "assistant").put("content", content))
            }
            val text = clean(reply.toString())
            return text.ifBlank { "(No reply)" }
        } catch (e: UnknownHostException) {
            throw IOException("No internet connection on the watch")
        } catch (e: SocketTimeoutException) {
            throw IOException("Claude took too long. Try again")
        }
    }

    private fun post(apiKey: String, body: JSONObject): JSONObject {
        val conn = URL(API_URL).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json")
            conn.setRequestProperty("x-api-key", apiKey.trim())
            conn.setRequestProperty("anthropic-version", API_VERSION)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: ""
            val json = try {
                JSONObject(raw)
            } catch (e: Exception) {
                throw IOException("Unexpected response (HTTP $code)")
            }
            if (code !in 200..299) {
                val msg = json.optJSONObject("error")?.optString("message").orEmpty()
                throw IOException(
                    when (code) {
                        401 -> "API key rejected. Check it in Settings"
                        429 -> "Rate limited. Wait a moment"
                        529, 503 -> "Claude is busy. Try again shortly"
                        else -> msg.ifBlank { "Error (HTTP $code)" }
                    }
                )
            }
            return json
        } finally {
            conn.disconnect()
        }
    }

    /** Strips leftover markdown so text looks and sounds clean on the watch. */
    private fun clean(s: String): String = s
        .replace(Regex("\\*\\*|__|`"), "")
        .replace(Regex("(?m)^#{1,6}\\s*"), "")
        .replace(Regex("(?m)^\\s*[-*•]\\s+"), "• ")
        .replace(Regex("\\[(.+?)]\\((.+?)\\)"), "$1")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}
