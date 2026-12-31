package com.omniagent.app.data

import org.junit.Assert.assertEquals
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
}