package com.pixo.companion.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiiRedactorTest {

    private val redactor = PiiRedactor()

    @Test
    fun `masks emails, BD phone numbers, and OTP codes`() {
        val sample = "Email me at rafiq@example.com or +880 1712-345678. Your OTP: 482910."
        val result = redactor.redact(sample)

        assertFalse(result.redactedText.contains("rafiq@example.com"))
        assertFalse(result.redactedText.contains("1712-345678"))
        assertFalse(result.redactedText.contains("482910"))
        assertTrue(result.redactedText.contains("[REDACTED_EMAIL]"))
        assertTrue(result.redactedText.contains("[REDACTED_PHONE]"))
        assertTrue(result.redactedText.contains("[REDACTED_OTP]"))
        assertEquals(3, result.stats.maskedCount)
    }

    @Test
    fun `masks Bangla-labeled OTP and local 01X phone number`() {
        val sample = "ভেরিফিকেশন কোড: 774211 এবং নম্বর 01812345678"
        val result = redactor.redact(sample)

        assertFalse(result.redactedText.contains("774211"))
        assertFalse(result.redactedText.contains("01812345678"))
        assertTrue(result.stats.types.contains("OTP"))
        assertTrue(result.stats.types.contains("PHONE"))
    }

    @Test
    fun `validates Luhn before redacting credit card numbers`() {
        val validCard = "4532 0151 1283 0366" // passes Luhn
        val randomOrder = "Order 12345678901234" // fails Luhn
        val result = redactor.redact("Card: $validCard | $randomOrder")

        assertTrue(result.redactedText.contains("[REDACTED_CARD]"))
        assertTrue(result.redactedText.contains("12345678901234"))
    }

    @Test
    fun `masks API keys, SSNs, and custom keywords case-insensitively`() {
        val sample = "Key sk-1234567890abcdefghijklmnop SSN 123-45-6789 Client: AcmeSecretCorp"
        val result = redactor.redact(sample, customKeywords = setOf("acmesecretcorp"))

        assertFalse(result.redactedText.contains("sk-123456"))
        assertFalse(result.redactedText.contains("123-45-6789"))
        assertFalse(result.redactedText.contains("AcmeSecretCorp"))
        assertEquals(3, result.stats.maskedCount)
    }

    @Test
    fun `leaves benign receipt text intact`() {
        val sample = "Shwapno Supermarket - Total BDT 1,250.00 - Thank you!"
        val result = redactor.redact(sample)

        assertEquals(sample, result.redactedText)
        assertEquals(0, result.stats.maskedCount)
    }
}
