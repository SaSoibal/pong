package com.pixo.companion.privacy

import com.pixo.companion.core.model.RedactionStats

data class RedactionMatch(
    val type: String,
    val original: String,
    val replacement: String,
    val start: Int,
    val end: Int
)

data class RedactionResult(
    val redactedText: String,
    val matches: List<RedactionMatch>,
    val stats: RedactionStats
)

/**
 * Pure-Kotlin on-device PII redactor (runs zero-network, unit-testable on JVM).
 * Masks credit cards (Luhn verified), API keys, emails, OTP codes, SSNs,
 * phone numbers (including Bangladesh +880/01X), and user custom keywords.
 */
class PiiRedactor {

    private val apiKeyRegex = Regex(
        """\b(AIza[0-9A-Za-z\-_]{20,}|sk-[A-Za-z0-9\-_]{20,}|ghp_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16})\b"""
    )
    private val emailRegex = Regex(
        """\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"""
    )
    private val ssnRegex = Regex(
        """\b\d{3}-\d{2}-\d{4}\b"""
    )
    private val cardCandidateRegex = Regex(
        """\b(?:\d[ -]?){13,19}\b"""
    )
    private val otpContextRegex = Regex(
        """(?i)(?:otp|code|pin|verification|passcode|কোড|পিন)\s*[:\-is]*\s*(\d{4,8})\b"""
    )
    private val phoneRegex = Regex(
        """(?<!\d)(?:\+?880\s?1[3-9]\d{2}[- ]?\d{6}|01[3-9]\d{2}[- ]?\d{6}|\+?\d{1,3}[-.\s]\(?\d{2,4}\)?[-.\s]\d{3,4}[-.\s]\d{3,4})(?!\d)"""
    )

    fun redact(text: String, customKeywords: Set<String> = emptySet()): RedactionResult {
        if (text.isBlank()) {
            return RedactionResult(text, emptyList(), RedactionStats(0, emptyList()))
        }

        val matches = mutableListOf<RedactionMatch>()
        var output = text

        // 1. Custom keywords (longest first to prevent partial overlaps)
        val sortedKeywords = customKeywords
            .map { it.trim() }
            .filter { it.length >= 2 }
            .sortedByDescending { it.length }

        for (keyword in sortedKeywords) {
            val regex = Regex(Regex.escape(keyword), RegexOption.IGNORE_CASE)
            output = replaceAndRecord(output, regex, "KEYWORD", "[REDACTED_SECRET]", matches)
        }

        // 2. API keys / cloud tokens
        output = replaceAndRecord(output, apiKeyRegex, "API_KEY", "[REDACTED_API_KEY]", matches)

        // 3. Payment cards (Luhn-checked so order IDs / tracking numbers aren't falsely flagged)
        val cardBuilder = StringBuilder()
        var lastIdx = 0
        for (m in cardCandidateRegex.findAll(output)) {
            val digits = m.value.filter { it.isDigit() }
            if (digits.length in 13..19 && passesLuhn(digits)) {
                cardBuilder.append(output, lastIdx, m.range.first)
                cardBuilder.append("[REDACTED_CARD]")
                matches.add(RedactionMatch("CARD", m.value, "[REDACTED_CARD]", m.range.first, m.range.last + 1))
                lastIdx = m.range.last + 1
            }
        }
        if (lastIdx > 0) {
            cardBuilder.append(output.substring(lastIdx))
            output = cardBuilder.toString()
        }

        // 4. SSNs
        output = replaceAndRecord(output, ssnRegex, "SSN", "[REDACTED_SSN]", matches)

        // 5. Contextual OTP / verification codes (mask only the numeric group)
        val otpBuilder = StringBuilder()
        var otpIdx = 0
        for (m in otpContextRegex.findAll(output)) {
            val codeGroup = m.groups[1] ?: continue
            otpBuilder.append(output, otpIdx, codeGroup.range.first)
            otpBuilder.append("[REDACTED_OTP]")
            matches.add(RedactionMatch("OTP", codeGroup.value, "[REDACTED_OTP]", codeGroup.range.first, codeGroup.range.last + 1))
            otpIdx = codeGroup.range.last + 1
        }
        if (otpIdx > 0) {
            otpBuilder.append(output.substring(otpIdx))
            output = otpBuilder.toString()
        }

        // 6. Emails
        output = replaceAndRecord(output, emailRegex, "EMAIL", "[REDACTED_EMAIL]", matches)

        // 7. Phone numbers (BD + international)
        output = replaceAndRecord(output, phoneRegex, "PHONE", "[REDACTED_PHONE]", matches)

        val types = matches.map { it.type }.distinct().sorted()
        return RedactionResult(
            redactedText = output,
            matches = matches,
            stats = RedactionStats(maskedCount = matches.size, types = types)
        )
    }

    fun containsSensitiveContent(text: String, customKeywords: Set<String> = emptySet()): Boolean {
        return redact(text, customKeywords).stats.maskedCount > 0
    }

    private fun replaceAndRecord(
        input: String,
        regex: Regex,
        type: String,
        replacement: String,
        matches: MutableList<RedactionMatch>
    ): String {
        val sb = StringBuilder()
        var cursor = 0
        var changed = false
        for (m in regex.findAll(input)) {
            if (m.value.startsWith("[REDACTED_")) continue
            sb.append(input, cursor, m.range.first)
            sb.append(replacement)
            matches.add(RedactionMatch(type, m.value, replacement, m.range.first, m.range.last + 1))
            cursor = m.range.last + 1
            changed = true
        }
        if (!changed) return input
        sb.append(input.substring(cursor))
        return sb.toString()
    }

    internal fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}
