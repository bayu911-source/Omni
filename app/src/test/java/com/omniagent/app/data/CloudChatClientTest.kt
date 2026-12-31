package com.omniagent.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import okhttp3.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Test

class CloudChatClientTest {
    @Test fun acceptsHttpsOpenAiCompatibleBaseUrl() {
        assertEquals("https://api.example.com/v1", CloudChatClient.validateEndpoint(" https://api.example.com/v1/ "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCleartextHttp() { CloudChatClient.validateEndpoint("http://api.example.com/v1") }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEndpointWithEmbeddedCredentials() { CloudChatClient.validateEndpoint("https://user:pass@api.example.com/v1") }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEndpointWithQuery() { CloudChatClient.validateEndpoint("https://api.example.com/v1?token=secret") }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEndpointWithoutHost() { CloudChatClient.validateEndpoint("https:///v1") }

    @Test fun parsesValidChatCompletionResponse() {
        val response = """{"choices":[{"message":{"content":"  Halo dari cloud  "}}]}"""
        assertEquals("Halo dari cloud", CloudChatClient.parseResponse(200, response))
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsNonSuccessResponseWithoutExposingServerBody() {
        CloudChatClient.parseResponse(401, """{"error":"secret diagnostic payload"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyResponseBody() {
        CloudChatClient.parseResponse(200, " ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedResponseBody() {
        CloudChatClient.parseResponse(200, "x".repeat(1_048_577))
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsMalformedResponseJson() {
        CloudChatClient.parseResponse(200, """{"choices":""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyModelContent() {
        CloudChatClient.parseResponse(200, """{"choices":[{"message":{"content":"  "}}]}""")
    }
    @Test fun coroutineCancellationCancelsUnderlyingHttpCall() = runBlocking {
        val request = Request.Builder().url("https://api.example.com/v1/chat/completions").build()
        val recordingCall = RecordingCall(request)
        val client = CloudChatClient(Call.Factory { recordingCall })

        val job = launch(Dispatchers.Default) {
            client.complete("https://api.example.com/v1", "test-model", "test-key", "Halo", emptyList())
        }
        assertTrue("HTTP call should be enqueued", recordingCall.enqueued.await(2, TimeUnit.SECONDS))

        job.cancelAndJoin()

        assertTrue("Cancellation must reach OkHttp", recordingCall.cancelled)
    }

    private class RecordingCall(
        private val originalRequest: Request
    ) : Call {
        val enqueued = CountDownLatch(1)
        @Volatile var cancelled = false
            private set
        @Volatile private var executed = false

        override fun request(): Request = originalRequest
        override fun execute(): Response {
            executed = true
            throw IOException("Test call is not executed synchronously")
        }
        override fun enqueue(responseCallback: Callback) {
            executed = true
            enqueued.countDown()
        }
        override fun cancel() { cancelled = true }
        override fun isExecuted(): Boolean = executed
        override fun isCanceled(): Boolean = cancelled
        override fun timeout(): Timeout = Timeout()
        override fun clone(): Call = RecordingCall(originalRequest)
    }

}
