package com.rohit.jarvis

import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Streams a reply token-by-token from any OpenAI-compatible API (Groq, Gemini, OpenRouter…).
 * Streaming is what makes JARVIS start talking after ~0.3 s instead of waiting for the full answer.
 */
class Llm(private val prefs: Prefs) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    @Volatile private var current: Call? = null

    fun cancel() { current?.cancel() }

    fun stream(
        history: List<Pair<String, String>>,
        system: String,
        onDelta: (String) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        history.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        val body = JSONObject()
            .put("model", prefs.apiModel)
            .put("stream", true)
            .put("max_tokens", 350)
            .put("temperature", 0.6)
            .put("messages", msgs)

        val req = Request.Builder()
            .url(prefs.apiBase.trimEnd('/') + "/chat/completions")
            .header("Authorization", "Bearer ${prefs.llmKey}")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val call = client.newCall(req)
        current = call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) onError(e.message ?: "No internet")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { r ->
                    if (!r.isSuccessful) {
                        val detail = try { r.body?.string()?.take(120) ?: "" } catch (_: Exception) { "" }
                        onError(when (r.code) {
                            401, 403 -> "AI key chukicha ahe (${prefs.provider}). Settings madhe sahi key paste kara."
                            402 -> "AI balance/limit sampla ahe (${prefs.provider})."
                            429 -> "Khup requests zalya, 10 second thamba."
                            else -> "HTTP ${r.code} $detail"
                        })
                        return
                    }
                    try {
                        val src = r.body!!.source()
                        while (!src.exhausted()) {
                            val line = src.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            val delta = JSONObject(data)
                                .optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                            if (delta != null && !delta.isNull("content")) {
                                val piece = delta.optString("content")
                                if (piece.isNotEmpty()) onDelta(piece)
                            }
                        }
                        onDone()
                    } catch (e: IOException) {
                        if (!call.isCanceled()) onError(e.message ?: "Connection lost")
                    } catch (e: Exception) {
                        onError(e.message ?: "Bad response")
                    }
                }
            }
        })
    }

    /** One normal (non-streaming) request. Used for pictures ("what is this?"). */
    fun once(model: String, messages: JSONArray, onOk: (String) -> Unit, onError: (String) -> Unit) {
        val body = JSONObject().put("model", model).put("max_tokens", 600).put("temperature", 0.5).put("messages", messages)
        val req = Request.Builder()
            .url(prefs.apiBase.trimEnd('/') + "/chat/completions")
            .header("Authorization", "Bearer ${prefs.llmKey}")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { onError(e.message ?: "No internet") }
            override fun onResponse(call: Call, response: Response) {
                response.use { r ->
                    val txt = r.body?.string().orEmpty()
                    if (!r.isSuccessful) { onError("HTTP ${r.code} " + txt.take(140)); return }
                    try {
                        val out = JSONObject(txt).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                        if (out.isBlank()) onError("Empty answer") else onOk(out.trim())
                    } catch (e: Exception) { onError("Bad response") }
                }
            }
        })
    }
}
