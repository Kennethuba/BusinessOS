package com.example.businessos.assistant

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where the assistant's thinking happens. Today that is the Claude API; the rest of the assistant only
 * talks to this interface, so it can be pointed at our own server later without touching anything else.
 */
interface AssistantBackend {
    /** Sends one request and returns the raw reply, or a failure whose message is fit to show the owner. */
    suspend fun send(system: String, messages: JSONArray, tools: JSONArray): Result<JSONObject>
}

/** The Claude API key lives only on this phone, in the app's private storage. */
class AssistantKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) { prefs.edit().putString("api_key", value.trim()).apply() }

    /** The owner agreed that questions and the business figures needed to answer them go to Claude. */
    var agreed: Boolean
        get() = prefs.getBoolean("agreed", false)
        set(value) { prefs.edit().putBoolean("agreed", value).apply() }

    val ready: Boolean get() = apiKey.isNotBlank() && agreed
}

class AssistantException(message: String) : Exception(message)

class ClaudeApiBackend(
    private val keys: AssistantKeyStore,
    private val model: String = "claude-sonnet-5-5"
) : AssistantBackend {

    override suspend fun send(system: String, messages: JSONArray, tools: JSONArray): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 2048)
                    .put("system", system)
                    .put("messages", messages)
                    .put("tools", tools)
                    .toString()
                var result = post(body, "2023-06-01")
                // If the service asks for a newer API version, try the one its documentation now shows.
                if (result.first == 400 && result.second.contains("anthropic-version", ignoreCase = true)) {
                    result = post(body, "2026-10-21")
                }
                val (code, text) = result
                if (code !in 200..299) throw AssistantException(friendly(code, text))
                JSONObject(text)
            }.recoverCatching { e ->
                throw when (e) {
                    is AssistantException -> e
                    is java.net.UnknownHostException, is java.net.ConnectException ->
                        AssistantException("No internet connection. The assistant needs internet; the rest of the app does not.")
                    is java.net.SocketTimeoutException ->
                        AssistantException("Claude took too long to answer. Try again.")
                    else -> AssistantException("Could not reach Claude: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }

    private fun post(body: String, version: String): Pair<Int, String> {
        val conn = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("x-api-key", keys.apiKey)
            setRequestProperty("anthropic-version", version)
            setRequestProperty("content-type", "application/json")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun friendly(code: Int, text: String): String {
        val detail = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        return when (code) {
            401, 403 -> "Claude did not accept this key. Open Change key and check it."
            429 -> "Too many requests right now. Wait a minute and try again."
            413 -> "This chat has become too long. Tap New chat."
            529, 500, 502, 503 -> "Claude is busy right now. Try again in a moment."
            else -> if (detail.isNotBlank()) detail else "Claude returned an error ($code)."
        }
    }
}
