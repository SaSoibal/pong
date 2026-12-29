package com.pixo.companion.agent

import com.pixo.companion.core.model.RedactionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentApiClientDemoTest {

    private val client = AgentApiClient(defaultBaseUrl = "")

    @Test
    fun `detects receipt and reports redaction stats in local demo mode`() {
        val result = client.localDemoAnalyze(
            sourceAppPackage = "com.google.android.apps.photos",
            userLocale = "bn-BD",
            redactedText = "Store: Shwapno\nTotal: BDT 1,250.00\nOTP: [REDACTED_OTP]",
            stats = RedactionStats(maskedCount = 1, types = listOf("OTP"))
        )
        assertEquals("receipt", result.detectedActivity)
        assertEquals("local-demo", result.modelUsed)
        assertTrue(result.privacyNote.contains("1 item(s)"))
        assertTrue(result.chips.isNotEmpty())
    }

    @Test
    fun `generates Bangla draft reply in local demo execute`() {
        val exec = client.localDemoExecute(
            chipId = "draft_reply",
            sourceAppPackage = "com.whatsapp",
            userLocale = "bn-BD",
            redactedText = "Hey, meeting tomorrow?",
            userPrompt = null
        )
        assertEquals("local-demo", exec.modelUsed)
        assertTrue(exec.content.contains("ধন্যবাদ"))
    }
}
