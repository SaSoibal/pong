package com.pixo.companion.core.model

enum class MascotVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SCANNING,
    SPEAKING
}

enum class MascotSizeMode {
    MINI_HEAD,   // < 96 dp
    FULL_BODY    // >= 96 dp
}

data class HudPreferences(
    val sizeDp: Int = 64,
    val opacity: Float = 0.90f,
    val autoDockEdge: Boolean = true,
    val clickThrough: Boolean = false,
    val preferredLocale: String = "bn-BD",
    val previewRedactedBeforeUpload: Boolean = false,
    val backendUrl: String = "",
    val allowLocalDemo: Boolean = true
) {
    val sizeMode: MascotSizeMode
        get() = if (sizeDp >= 96) MascotSizeMode.FULL_BODY else MascotSizeMode.MINI_HEAD
}

data class ActionChip(
    val id: String,
    val label: String,
    val icon: String,
    val actionType: String
)

data class RedactionStats(
    val maskedCount: Int,
    val types: List<String>
)

data class ScreenAnalyzeResult(
    val requestId: String,
    val detectedActivity: String,
    val summary: String,
    val chips: List<ActionChip>,
    val quotaRemaining: Int,
    val modelUsed: String,
    val privacyNote: String
)

data class ActionExecuteResult(
    val requestId: String,
    val chipId: String,
    val title: String,
    val content: String,
    val copyableText: String?,
    val quotaRemaining: Int,
    val modelUsed: String
)

data class OverlayAnalysisState(
    val visualState: MascotVisualState = MascotVisualState.IDLE,
    val toolbarExpanded: Boolean = false,
    val statusMessage: String? = null,
    val analyzeResult: ScreenAnalyzeResult? = null,
    val executeResult: ActionExecuteResult? = null,
    val lastSourcePackage: String? = null,
    val lastRedactedText: String? = null,
    val lastRedactedWebpBase64: String? = null,
    val lastRedactionStats: RedactionStats? = null,
    val isHiddenByBlacklist: Boolean = false
)
