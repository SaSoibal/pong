package com.pixo.companion.capture

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.pixo.companion.ui.MainActivity

/**
 * Zero-permission trigger: adds "Ask Pixo" directly to Android's native text-selection popup menu.
 */
class ProcessTextActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        if (!selectedText.isNullOrBlank()) {
            val launch = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_SHARED_TEXT, selectedText)
            }
            startActivity(launch)
        }
        finish()
    }

    companion object {
        const val EXTRA_SHARED_TEXT = "com.pixo.companion.EXTRA_SHARED_TEXT"
    }
}
