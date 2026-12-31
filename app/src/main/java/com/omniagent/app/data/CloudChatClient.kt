package com.omniagent.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class CloudChatClient {
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).callTimeout(75, TimeUnit.SECONDS).build()
    suspend fun complete(baseUrl: String, model: String, apiKey: String, prompt: String, context: List<Pair<String,String>>): String = withContext(Dispatchers.IO) {
        require(baseUrl.startsWith("https://", true)) { "Endpoint wajib menggunakan HTTPS." }
        require(model.isNotBlank() && apiKey.isNotBlank()) { "Model dan API key wajib diisi." }
        val messages = JSONArray().put(JSONObject().put("role","system").put("content", SYSTEM_PROMPT))
        context.takeLast(24).forEach { (role, content) ->
            if ((role == "user" || role == "assistant") && content.isNotBlank())
                messages.put(JSONObject().put("role",role).put("content",content.take(4000)))
        }
        messages.put(JSONObject().put("role","user").put("content",prompt.take(12000)))
        val body = JSONObject().put("model",model).put("messages",messages).put("temperature",0.4).toString()
        val request = Request.Builder().url(baseUrl.trimEnd('/') + "/chat/completions")
            .header("Authorization","Bearer $apiKey").header("Content-Type","application/json")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Cloud HTTP ${response.code}: ${text.take(240)}")
            JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
        }
    }
    companion object {
        private const val SYSTEM_PROMPT = "You are OmniAgent, a careful Android assistant. Never claim device actions occurred unless verified. Require explicit approval before consequential actions. Never request secrets in chat. Reply in the user's language."
    }
}
