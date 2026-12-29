package com.pixo.companion.core

import android.content.Context
import com.pixo.companion.BuildConfig
import com.pixo.companion.agent.AgentApiClient
import com.pixo.companion.core.model.HudPreferences
import com.pixo.companion.privacy.AppBlacklistManager
import com.pixo.companion.privacy.LocalOcrShield
import com.pixo.companion.privacy.PiiRedactor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Simple manual DI container for Phase 1 (keeps build fast & clean without kapt/KSP overhead).
 */
class AppContainer(context: Context) {
    private val prefs = context.getSharedPreferences("pixo_prefs", Context.MODE_PRIVATE)

    val piiRedactor = PiiRedactor()
    val ocrShield = LocalOcrShield(piiRedactor)
    val blacklistManager = AppBlacklistManager(loadCustomBlacklist())
    val apiClient = AgentApiClient(defaultBaseUrl = BuildConfig.BACKEND_BASE_URL)

    private val _hudPreferences = MutableStateFlow(loadHudPreferences())
    val hudPreferences: StateFlow<HudPreferences> = _hudPreferences.asStateFlow()

    private val _disclosureAccepted = MutableStateFlow(prefs.getBoolean(KEY_DISCLOSURE_ACCEPTED, false))
    val disclosureAccepted: StateFlow<Boolean> = _disclosureAccepted.asStateFlow()

    private val _customKeywords = MutableStateFlow(loadCustomKeywords())
    val customKeywords: StateFlow<Set<String>> = _customKeywords.asStateFlow()

    fun setDisclosureAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_DISCLOSURE_ACCEPTED, accepted).apply()
        _disclosureAccepted.value = accepted
    }

    fun updateHudPreferences(updated: HudPreferences) {
        prefs.edit()
            .putInt(KEY_SIZE_DP, updated.sizeDp.coerceIn(48, 140))
            .putFloat(KEY_OPACITY, updated.opacity.coerceIn(0.35f, 1.0f))
            .putBoolean(KEY_AUTO_DOCK, updated.autoDockEdge)
            .putBoolean(KEY_CLICK_THROUGH, updated.clickThrough)
            .putString(KEY_LOCALE, updated.preferredLocale)
            .putBoolean(KEY_PREVIEW_REDACTED, updated.previewRedactedBeforeUpload)
            .putString(KEY_BACKEND_URL, updated.backendUrl.trim())
            .putBoolean(KEY_ALLOW_LOCAL_DEMO, updated.allowLocalDemo)
            .apply()
        _hudPreferences.value = updated
    }

    fun addCustomKeyword(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.length < 2) return
        val next = _customKeywords.value + trimmed
        prefs.edit().putStringSet(KEY_CUSTOM_KEYWORDS, next).apply()
        _customKeywords.value = next
    }

    fun removeCustomKeyword(keyword: String) {
        val next = _customKeywords.value - keyword
        prefs.edit().putStringSet(KEY_CUSTOM_KEYWORDS, next).apply()
        _customKeywords.value = next
    }

    private fun loadHudPreferences() = HudPreferences(
        sizeDp = prefs.getInt(KEY_SIZE_DP, 64),
        opacity = prefs.getFloat(KEY_OPACITY, 0.90f),
        autoDockEdge = prefs.getBoolean(KEY_AUTO_DOCK, true),
        clickThrough = prefs.getBoolean(KEY_CLICK_THROUGH, false),
        preferredLocale = prefs.getString(KEY_LOCALE, "bn-BD") ?: "bn-BD",
        previewRedactedBeforeUpload = prefs.getBoolean(KEY_PREVIEW_REDACTED, false),
        backendUrl = prefs.getString(KEY_BACKEND_URL, "") ?: "",
        allowLocalDemo = prefs.getBoolean(KEY_ALLOW_LOCAL_DEMO, true)
    )

    private fun loadCustomKeywords(): Set<String> =
        prefs.getStringSet(KEY_CUSTOM_KEYWORDS, emptySet())?.toSet() ?: emptySet()

    private fun loadCustomBlacklist(): Set<String> =
        prefs.getStringSet(KEY_CUSTOM_BLACKLIST, emptySet())?.toSet() ?: emptySet()

    private companion object {
        const val KEY_DISCLOSURE_ACCEPTED = "disclosure_accepted"
        const val KEY_SIZE_DP = "hud_size_dp"
        const val KEY_OPACITY = "hud_opacity"
        const val KEY_AUTO_DOCK = "hud_auto_dock"
        const val KEY_CLICK_THROUGH = "hud_click_through"
        const val KEY_LOCALE = "hud_locale"
        const val KEY_PREVIEW_REDACTED = "preview_redacted"
        const val KEY_BACKEND_URL = "backend_url"
        const val KEY_ALLOW_LOCAL_DEMO = "allow_local_demo"
        const val KEY_CUSTOM_KEYWORDS = "custom_keywords"
        const val KEY_CUSTOM_BLACKLIST = "custom_blacklist"
    }
}
