package com.pixo.companion.capture

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.pixo.companion.ui.MainActivity

/**
 * Zero-permission Share Sheet receiver for text snippets or screenshot images.
 */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == Intent.ACTION_SEND) {
            val launch = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                when {
                    intent.type == "text/plain" -> {
                        putExtra(
                            ProcessTextActivity.EXTRA_SHARED_TEXT,
                            intent.getStringExtra(Intent.EXTRA_TEXT)
                        )
                    }
                    intent.type?.startsWith("image/") == true -> {
                        val imageUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(Intent.EXTRA_STREAM)
                        }
                        if (imageUri != null) {
                            putExtra(EXTRA_SHARED_IMAGE_URI, imageUri.toString())
                        }
                    }
                }
            }
            startActivity(launch)
        }
        finish()
    }

    companion object {
        const val EXTRA_SHARED_IMAGE_URI = "com.pixo.companion.EXTRA_SHARED_IMAGE_URI"
    }
}
