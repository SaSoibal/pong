package com.pixo.companion.agent

import com.pixo.companion.core.model.ActionChip
import com.pixo.companion.core.model.ActionExecuteResult
import com.pixo.companion.core.model.RedactionStats
import com.pixo.companion.core.model.ScreenAnalyzeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Calls the Pixo Backend Proxy (never calls Google Gemini directly from the APK).
 * If no backend URL is reachable and allowLocalDemo=true, falls back gracefully to
 * an honest on-device [Demo Mode] analyzer so physical devices can test the full UX immediately.
 */
class AgentApiClient(
    private val defaultBaseUrl: String,
    private val devUserId: String = "android-dev-user"
) {

    suspend fun analyzeScreen(
        sourceAppPackage: String?,
        userLocale: String,
        redactedText: String?,
        webpBase64: String?,
        redactionStats: RedactionStats,
        backendUrlOverride: String = "",
        allowLocalDemo: Boolean = true
    ): ScreenAnalyzeResult = withContext(Dispatchers.IO) {
        val targetUrl = backendUrlOverride.trim().ifBlank { defaultBaseUrl }
        if (targetUrl.isBlank()) {
            if (allowLocalDemo) return@withContext localDemoAnalyze(sourceAppPackage, userLocale, redactedText, redactionStats)
            throw IllegalStateException("Backend URL is empty.")
        }

        val requestId = UUID.randomUUID().toString()
        val body = JSONObject().apply {
            put("requestId", requestId)
            put("sourceAppPackage", sourceAppPackage ?: "unknown")
            put("userLocale", userLocale)
            put("preferredAction", "auto_chips")
            if (!redactedText.isNullOrBlank()) put("redactedText", redactedText)
            if (!webpBase64.isNullOrBlank()) put("imageBase64", webpBase64)
            put(
                "redactionStats",
                JSONObject().apply {
                    put("maskedCount", redactionStats.maskedCount)
                    put("types", JSONArray(redactionStats.types))
                }
            )
        }

        try {
            val response = postJson(targetUrl, "/v1/screen/analyze", body)
            val chipsArr = response.optJSONArray("chips") ?: JSONArray()
            val chips = buildList {
                for (i in 0 until chipsArr.length()) {
                    val c = chipsArr.getJSONObject(i)
                    add(
                        ActionChip(
                            id = c.optString("id"),
                            label = c.optString("label"),
                            icon = c.optString("icon"),
                            actionType = c.optString("actionType")
                        )
                    )
                }
            }

            ScreenAnalyzeResult(
                requestId = response.optString("requestId", requestId),
                detectedActivity = response.optString("detectedActivity", "other"),
                summary = response.optString("summary", "Screen analyzed."),
                chips = chips,
                quotaRemaining = response.optInt("quotaRemaining", 0),
                modelUsed = response.optString("modelUsed", "unknown"),
                privacyNote = response.optString("privacyNote", "Processed transiently.")
            )
        } catch (e: Exception) {
            if (allowLocalDemo) {
                localDemoAnalyze(sourceAppPackage, userLocale, redactedText, redactionStats)
            } else {
                throw e
            }
        }
    }

    suspend fun executeAction(
        chipId: String,
        sourceAppPackage: String?,
        userLocale: String,
        redactedText: String?,
        webpBase64: String?,
        userPrompt: String? = null,
        depth: String = "fast",
        backendUrlOverride: String = "",
        allowLocalDemo: Boolean = true
    ): ActionExecuteResult = withContext(Dispatchers.IO) {
        val targetUrl = backendUrlOverride.trim().ifBlank { defaultBaseUrl }
        val requestId = UUID.randomUUID().toString()
        val body = JSONObject().apply {
            put("requestId", requestId)
            put("chipId", chipId)
            put("sourceAppPackage", sourceAppPackage ?: "unknown")
            put("userLocale", userLocale)
            put("depth", depth)
            if (!redactedText.isNullOrBlank()) put("redactedText", redactedText)
            if (!webpBase64.isNullOrBlank()) put("imageBase64", webpBase64)
            if (!userPrompt.isNullOrBlank()) put("userPrompt", userPrompt)
        }

        try {
            val response = postJson(targetUrl, "/v1/action/execute", body)
            ActionExecuteResult(
                requestId = response.optString("requestId", requestId),
                chipId = response.optString("chipId", chipId),
                title = response.optString("title", "Result"),
                content = response.optString("content", ""),
                copyableText = response.optString("copyableText").takeIf { it.isNotBlank() },
                quotaRemaining = response.optInt("quotaRemaining", 0),
                modelUsed = response.optString("modelUsed", "unknown")
            )
        } catch (e: Exception) {
            if (allowLocalDemo) {
                localDemoExecute(chipId, sourceAppPackage, userLocale, redactedText, userPrompt)
            } else {
                throw e
            }
        }
    }

    internal fun localDemoAnalyze(
        sourceAppPackage: String?,
        userLocale: String,
        redactedText: String?,
        stats: RedactionStats
    ): ScreenAnalyzeResult {
        val pkg = sourceAppPackage.orEmpty().lowercase()
        val txt = redactedText.orEmpty().trim()
        val lower = "$pkg ${txt.lowercase()}"
        val bn = userLocale.startsWith("bn", ignoreCase = true)

        val activity = when {
            Regex("whatsapp|telegram|messenger|slack|gmail|outlook|messages|reply|hey |hi |meeting").containsMatchIn(lower) -> "message"
            Regex("receipt|invoice|subtotal|total:|vat|tax|bdt|usd|\\$|৳|order #").containsMatchIn(lower) -> "receipt"
            Regex("daraz|amazon|ebay|flipkart|shopify|add to cart|buy now|reviews").containsMatchIn(lower) -> "shopping"
            Regex("flight|hotel|check-in|booking|airlines|boarding|tokyo|dhaka").containsMatchIn(lower) -> "travel"
            txt.length > 220 || Regex("chrome|firefox|medium|news|wikipedia").containsMatchIn(pkg) -> "article"
            else -> "other"
        }

        val chips = when (activity) {
            "message" -> listOf(
                ActionChip("draft_reply", if (bn) "রিপ্লাই ড্রাফট" else "Draft Reply", "reply", "llm_expand"),
                ActionChip("translate", if (bn) "বাংলায় অনুবাদ" else "Translate", "translate", "llm_expand"),
                ActionChip("summarize", if (bn) "সারাংশ" else "Summarize", "doc", "llm_expand")
            )
            "receipt" -> listOf(
                ActionChip("extract_receipt", if (bn) "রসিদ এক্সট্রাক্ট" else "Extract Expense", "sheet", "llm_expand"),
                ActionChip("copy_json", if (bn) "কপি করুন" else "Copy Details", "doc", "copy_text")
            )
            else -> listOf(
                ActionChip("summarize", if (bn) "সারাংশ করুন" else "Summarize", "doc", "llm_expand"),
                ActionChip("translate", if (bn) "অনুবাদ" else "Translate", "translate", "llm_expand"),
                ActionChip("draft_reply", if (bn) "উত্তর লিখুন" else "Draft Reply", "reply", "llm_expand")
            )
        }

        val preview = if (txt.isNotBlank()) txt.take(140) + if (txt.length > 140) "…" else "" else "Screen captured locally."
        val privacyNote = if (stats.maskedCount > 0) {
            "On-device shield masked ${stats.maskedCount} item(s): ${stats.types.joinToString(", ")}."
        } else {
            "On-device demo mode (no backend server connected yet)."
        }

        return ScreenAnalyzeResult(
            requestId = UUID.randomUUID().toString(),
            detectedActivity = activity,
            summary = "[Local Demo] Detected $activity screen:\n$preview",
            chips = chips,
            quotaRemaining = 99,
            modelUsed = "local-demo",
            privacyNote = privacyNote
        )
    }

    internal fun localDemoExecute(
        chipId: String,
        sourceAppPackage: String?,
        userLocale: String,
        redactedText: String?,
        userPrompt: String?
    ): ActionExecuteResult {
        val bn = userLocale.startsWith("bn", ignoreCase = true)
        val txt = (redactedText ?: userPrompt).orEmpty().trim().take(240)
        val (title, content) = when (chipId) {
            "draft_reply" -> (if (bn) "রিপ্লাই ড্রাফট (Demo)" else "Suggested Reply (Demo)") to
                (if (bn) "ধন্যবাদ আপনার মেসেজের জন্য! আমি বিষয়টি দেখে দ্রুত আপনাকে জানাচ্ছি।" else "Thanks for the message! I'll check this and get back to you shortly.")
            "translate" -> (if (bn) "অনুবাদ (Demo)" else "Translation (Demo)") to
                "[Connect backend + Gemini API key for live translation]\n\nSource:\n$txt"
            "extract_receipt" -> "Extracted Expense (Demo)" to
                "Source: ${sourceAppPackage ?: "screen"}\nRedacted excerpt:\n$txt"
            else -> (if (bn) "সারাংশ (Demo)" else "Quick Summary (Demo)") to
                "• Screen: ${sourceAppPackage ?: "active app"}\n• Text captured (redacted):\n$txt"
        }

        return ActionExecuteResult(
            requestId = UUID.randomUUID().toString(),
            chipId = chipId,
            title = title,
            content = content,
            copyableText = content,
            quotaRemaining = 99,
            modelUsed = "local-demo"
        )
    }

    private fun postJson(baseUrl: String, path: String, payload: JSONObject): JSONObject {
        val url = URL("${baseUrl.trimEnd('/')}$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 4_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Dev-User-Id", devUserId)
            setRequestProperty("X-Dev-Tier", "free")
        }

        conn.outputStream.use { out ->
            out.write(payload.toString().toByteArray(Charsets.UTF_8))
        }

        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val raw = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        conn.disconnect()

        if (status !in 200..299) {
            throw RuntimeException("Backend HTTP $status: $raw")
        }
        return JSONObject(raw)
    }
}
