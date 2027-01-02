package com.omniagent.app.data

import kotlinx.coroutines.suspendCancellableCoroutine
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
import java.net.URI
import java.util.concurrent.TimeUnit

class CloudChatClient internal constructor(
    private val http: Call.Factory = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).callTimeout(75, TimeUnit.SECONDS).build()
) {

    suspend fun complete(baseUrl: String, model: String, apiKey: String, prompt: String, context: List<Pair<String, String>>): String {
        val endpoint = validateEndpoint(baseUrl)
        require(model.isNotBlank() && model.length <= 128) { "Nama model harus berisi 1–128 karakter." }
        require(apiKey.isNotBlank() && apiKey.length <= 512) { "API key tidak valid." }
        require(prompt.isNotBlank()) { "Pesan tidak boleh kosong." }
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
        context.takeLast(24).forEach { (role, content) ->
            if ((role == "user" || role == "assistant") && content.isNotBlank())
                messages.put(JSONObject().put("role", role).put("content", content.take(4000)))
        }
        messages.put(JSONObject().put("role", "user").put("content", prompt.take(12000)))
        val body = JSONObject().put("model", model).put("messages", messages).put("temperature", 0.4).toString()
        val request = Request.Builder().url(endpoint + "/chat/completions")
            .header("Authorization", "Bearer $apiKey").header("Content-Type", "application/json")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType())).build()

        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            if (!it.isSuccessful) parseResponse(it.code, null)
                            val responseBody = it.body
                            val responseText = if (responseBody == null) {
                                null
                            } else {
                                val source = responseBody.source()
                                source.request(MAX_RESPONSE_BYTES.toLong() + 1L)
                                require(source.buffer.size <= MAX_RESPONSE_BYTES) {
                                    "Respons cloud terlalu besar."
                                }
                                source.buffer.clone().readString(Charsets.UTF_8)
                            }
                            parseResponse(it.code, responseText)
                        }
                    }
                    continuation.resumeWith(result)
                }
            })
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_048_576
        private const val SYSTEM_PROMPT = "You are OmniAgent, a careful Android assistant. Never claim device actions occurred unless verified. Require explicit approval before consequential actions. Never request secrets in chat. Reply in the user's language."

        internal fun parseResponse(statusCode: Int, body: String?): String {
            if (statusCode !in 200..299) {
                throw IllegalStateException("Permintaan cloud gagal (HTTP $statusCode). Periksa endpoint, model, dan kredensial.")
            }
            require(!body.isNullOrBlank() && body.length <= MAX_RESPONSE_BYTES) {
                "Respons cloud kosong atau terlalu besar."
            }
            val content = try {
                JSONObject(body)
                    .getJSONArray("choices")
                    .optJSONObject(0)
                    ?.getJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                    .trim()
            } catch (_: Exception) {
                throw IllegalStateException("Format respons cloud tidak valid.")
            }
            require(content.isNotBlank()) { "Model cloud mengembalikan jawaban kosong." }
            return content
        }

        internal fun validateEndpoint(baseUrl: String): String {
            require(baseUrl.length <= 2048) { "Endpoint terlalu panjang." }
            val uri = try { URI(baseUrl.trim()) } catch (_: Exception) {
                throw IllegalArgumentException("Endpoint URL tidak valid.")
            }
            require(uri.scheme.equals("https", ignoreCase = true)) { "Endpoint wajib menggunakan HTTPS." }
            require(!uri.host.isNullOrBlank()) { "Endpoint harus memiliki hostname yang valid." }
            require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null) {
                "Endpoint tidak boleh berisi kredensial, query, atau fragment."
            }
            return uri.toASCIIString().trimEnd('/')
        }
    }
}