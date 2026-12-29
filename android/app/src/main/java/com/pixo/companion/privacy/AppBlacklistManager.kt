package com.pixo.companion.privacy

/**
 * Default package exclusions where the floating overlay automatically hides
 * and refuses to capture screenshots (banking, wallets, password managers, auth apps).
 */
class AppBlacklistManager(
    initialCustomExclusions: Set<String> = emptySet()
) {
    private val defaultExcludedPackages = setOf(
        // Bangladesh & South Asia mobile wallets / banking
        "com.bKash.customerapp",
        "com.konasl.nagad",
        "com.dbbl.nexus.pay",
        "com.dbbl.rocket",
        "com.bracbank.astha",
        "com.citybank.citytouch",
        // Password managers & authenticators
        "com.x8bit.bitwarden",
        "com.agilebits.onepassword",
        "com.lastpass.lpandroid",
        "keepass2android.keepass2android",
        "com.google.android.apps.authenticator2",
        "com.authy.authy",
        // Global wallets / banking helpers
        "com.google.android.apps.walletnfcrel",
        "com.paypal.android.p2pmobile"
    )

    private val customExcluded = initialCustomExclusions.toMutableSet()

    fun isBlacklisted(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val normalized = packageName.lowercase()
        if (defaultExcludedPackages.any { it.equals(packageName, ignoreCase = true) }) return true
        if (customExcluded.any { it.equals(packageName, ignoreCase = true) }) return true
        // Heuristic safeguard for common banking/authenticator naming patterns
        return normalized.contains("authenticator") || normalized.contains("passwordmanager")
    }

    fun getAllExcluded(): Set<String> = defaultExcludedPackages + customExcluded

    fun addExclusion(packageName: String) {
        if (packageName.isNotBlank()) customExcluded.add(packageName.trim())
    }

    fun removeCustomExclusion(packageName: String) {
        customExcluded.remove(packageName.trim())
    }
}
