package com.pixo.companion.capture

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

/**
 * Play-compliant AccessibilityService (isAccessibilityTool="false").
 *
 * STRICT GUARANTEES:
 * 1. canPerformGestures="false" -> CANNOT click, swipe, or type inside other apps.
 * 2. canRetrieveWindowContent="false" -> CANNOT scrape background UI trees.
 * 3. Only observes foreground package name to auto-hide Pixo on banking/password apps.
 * 4. takeScreenshot() is ONLY invoked inside explicit user tap callbacks.
 */
class PixoAccessibilityService : AccessibilityService() {

    private val screenshotExecutor = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != packageName) {
                _activePackage.value = pkg
            }
        }
    }

    override fun onInterrupt() {
        // No continuous audio/feedback state to interrupt
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        _isConnected.value = false
        screenshotExecutor.shutdownNow()
        super.onDestroy()
    }

    fun captureScreenOnUserTap(
        onSuccess: (Bitmap) -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onError("Requires Android 11+ (API 30) for one-tap screenshot capture.")
            return
        }

        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            screenshotExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBuffer = screenshot.hardwareBuffer
                    val colorSpace = screenshot.colorSpace
                    val hwBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                    if (hwBitmap == null) {
                        hardwareBuffer.close()
                        onError("Could not decode captured screen frame.")
                        return
                    }
                    // Copy to software ARGB_8888 so Canvas can paint black redaction boxes
                    val softwareBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    hwBitmap.recycle()
                    hardwareBuffer.close()
                    if (softwareBitmap == null) {
                        onError("Could not copy screenshot buffer.")
                        return
                    }
                    onSuccess(softwareBitmap)
                }

                override fun onFailure(errorCode: Int) {
                    val msg = when (errorCode) {
                        ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR -> "Capture failed. Try again."
                        ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS -> "Accessibility access disabled."
                        ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> "Please wait a moment before capturing again."
                        ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY -> "Active display unavailable."
                        ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> "Protected screen (FLAG_SECURE). Type or share text instead."
                        else -> "Capture blocked or unavailable (code $errorCode)."
                    }
                    onError(msg)
                }
            }
        )
    }

    companion object {
        private var instanceRef: WeakReference<PixoAccessibilityService>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow<String?>(null)
        val activePackage: StateFlow<String?> = _activePackage.asStateFlow()

        fun getInstance(): PixoAccessibilityService? = instanceRef?.get()
    }
}
