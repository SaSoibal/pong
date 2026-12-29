package com.pixo.companion.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBlacklistManagerTest {

    @Test
    fun `blocks default banking, BD wallets, and password managers`() {
        val mgr = AppBlacklistManager()
        assertTrue(mgr.isBlacklisted("com.bKash.customerapp"))
        assertTrue(mgr.isBlacklisted("com.konasl.nagad"))
        assertTrue(mgr.isBlacklisted("com.x8bit.bitwarden"))
        assertTrue(mgr.isBlacklisted("com.example.myauthenticator"))
    }

    @Test
    fun `allows normal apps and respects custom exclusions`() {
        val mgr = AppBlacklistManager()
        assertFalse(mgr.isBlacklisted("com.android.chrome"))
        mgr.addExclusion("com.example.privatecrm")
        assertTrue(mgr.isBlacklisted("com.example.privatecrm"))
        mgr.removeCustomExclusion("com.example.privatecrm")
        assertFalse(mgr.isBlacklisted("com.example.privatecrm"))
    }
}
