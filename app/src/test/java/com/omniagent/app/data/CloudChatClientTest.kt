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
}