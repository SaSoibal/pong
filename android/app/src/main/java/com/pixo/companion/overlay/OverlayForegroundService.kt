package com.pixo.companion.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.pixo.companion.PixoApplication
import com.pixo.companion.R
import com.pixo.companion.capture.PixoAccessibilityService
import com.pixo.companion.core.model.ActionChip
import com.pixo.companion.core.model.MascotVisualState
import com.pixo.companion.core.model.OverlayAnalysisState
import com.pixo.companion.core.model.RedactionStats
import com.pixo.companion.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Persistent foreground service hosting the floating Pixo button above any app.
 * Auto-hides on blacklisted banking/password apps and captures ONLY on user tap.
 */
class OverlayForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams

    private var bubbleContainer: LinearLayout? = null
    private var mascotView: PixoMascotView? = null
    private var toolbarContainer: LinearLayout? = null
    private var resultPanel: LinearLayout? = null

    private var lastState = OverlayAnalysisState()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        attachFloatingBubble()
        observeSignals()
        _isRunning.value = true
    }

    override fun onDestroy() {
        _isRunning.value = false
        removePanel()
        bubbleContainer?.let { runCatching { windowManager.removeView(it) } }
        bubbleContainer = null
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val channelId = "pixo_overlay_channel"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                channelId,
                getString(R.string.overlay_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
        )

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun attachFloatingBubble() {
        val app = application as PixoApplication
        val prefs = app.container.hudPreferences.value
        val sizePx = dp(prefs.sizeDp)

        bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - sizePx - dp(12)
            y = resources.displayMetrics.heightPixels / 3
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = prefs.opacity
        }

        val toolbar = buildToolbar().apply { visibility = View.GONE }
        toolbarContainer = toolbar

        val mascot = PixoMascotView(this).apply {
            isFullBodyMode = prefs.sizeDp >= 96
            visualState = MascotVisualState.IDLE
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }
        mascotView = mascot

        root.addView(toolbar)
        root.addView(mascot)

        installDragAndTap(mascot, root)
        windowManager.addView(root, bubbleParams)
        bubbleContainer = root
    }

    private fun buildToolbar(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = roundedBg("#F2FFFFFF", "#38BDF8", dp(24).toFloat())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }

            addView(pillButton("Scan") { triggerScreenAnalyze() })
            addView(pillButton("App") {
                toolbarContainer?.visibility = View.GONE
                startActivity(Intent(this@OverlayForegroundService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                })
            })
            addView(pillButton("X") {
                removePanel()
                toolbarContainer?.visibility = View.GONE
            })
        }
    }

    private fun pillButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = roundedBg("#E0F2FE", "#BAE6FD", dp(16).toFloat())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(4)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun installDragAndTap(handle: View, root: LinearLayout) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = bubbleParams.x
                    initialY = bubbleParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    bubbleParams.x = initialX + dx
                    bubbleParams.y = initialY + dy
                    windowManager.updateViewLayout(root, bubbleParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val expanded = toolbarContainer?.visibility != View.VISIBLE
                        toolbarContainer?.visibility = if (expanded) View.VISIBLE else View.GONE
                        lastState = lastState.copy(toolbarExpanded = expanded)
                        if (expanded) {
                            mascotView?.visualState = MascotVisualState.LISTENING
                        } else {
                            mascotView?.visualState = MascotVisualState.IDLE
                        }
                    } else {
                        val app = application as PixoApplication
                        if (app.container.hudPreferences.value.autoDockEdge) {
                            val screenW = resources.displayMetrics.widthPixels
                            val viewW = root.width.coerceAtLeast(dp(64))
                            bubbleParams.x = if (bubbleParams.x + viewW / 2 < screenW / 2) {
                                dp(6)
                            } else {
                                screenW - viewW - dp(6)
                            }
                            windowManager.updateViewLayout(root, bubbleParams)
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun triggerScreenAnalyze() {
        val app = application as PixoApplication
        val activePkg = PixoAccessibilityService.activePackage.value

        if (app.container.blacklistManager.isBlacklisted(activePkg)) {
            showResultPanel(
                title = "Protected App",
                body = "Pixo automatically paused on $activePkg for your privacy.",
                chips = emptyList(),
                copyText = null
            )
            return
        }

        val service = PixoAccessibilityService.getInstance()
        if (service == null) {
            showResultPanel(
                title = "Enable One-Tap Capture",
                body = "Open Pixo Companion and accept the Accessibility disclosure to scan screens on tap — or use Share / Select Text -> Ask Pixo without extra permissions.",
                chips = emptyList(),
                copyText = null
            )
            return
        }

        toolbarContainer?.visibility = View.GONE
        bubbleContainer?.visibility = View.INVISIBLE
        mascotView?.visualState = MascotVisualState.SCANNING

        service.captureScreenOnUserTap(
            onSuccess = { bitmap ->
                scope.launch {
                    bubbleContainer?.visibility = View.VISIBLE
                    mascotView?.visualState = MascotVisualState.THINKING
                    try {
                        val masked = app.container.ocrShield.processScreenshot(
                            sourceBitmap = bitmap,
                            customKeywords = app.container.customKeywords.value
                        )
                        bitmap.recycle()
                        val prefs = app.container.hudPreferences.value

                        val analysis = app.container.apiClient.analyzeScreen(
                            sourceAppPackage = activePkg,
                            userLocale = prefs.preferredLocale,
                            redactedText = masked.redactedText,
                            webpBase64 = masked.webpBase64,
                            redactionStats = masked.stats,
                            backendUrlOverride = prefs.backendUrl,
                            allowLocalDemo = prefs.allowLocalDemo
                        )

                        lastState = lastState.copy(
                            visualState = MascotVisualState.SPEAKING,
                            analyzeResult = analysis,
                            lastSourcePackage = activePkg,
                            lastRedactedText = masked.redactedText,
                            lastRedactedWebpBase64 = masked.webpBase64,
                            lastRedactionStats = masked.stats
                        )
                        mascotView?.visualState = MascotVisualState.SPEAKING
                        showResultPanel(
                            title = "${analysis.detectedActivity.replaceFirstChar { it.uppercase() }} • ${analysis.modelUsed}",
                            body = "${analysis.summary}\n\n${analysis.privacyNote}",
                            chips = analysis.chips,
                            copyText = analysis.summary
                        )
                        masked.maskedBitmap.recycle()
                    } catch (e: Exception) {
                        mascotView?.visualState = MascotVisualState.IDLE
                        showResultPanel(
                            title = "Could not analyze",
                            body = e.message ?: "Network or backend proxy unreachable. Check backend URL.",
                            chips = emptyList(),
                            copyText = null
                        )
                    }
                }
            },
            onError = { message ->
                scope.launch {
                    bubbleContainer?.visibility = View.VISIBLE
                    mascotView?.visualState = MascotVisualState.IDLE
                    showResultPanel(
                        title = "Capture unavailable",
                        body = message,
                        chips = emptyList(),
                        copyText = null
                    )
                }
            }
        )
    }

    private fun executeChip(chip: ActionChip) {
        if (chip.actionType == "copy_text") {
            copyToClipboard(lastState.lastRedactedText ?: lastState.analyzeResult?.summary.orEmpty())
            return
        }
        val app = application as PixoApplication
        val prefs = app.container.hudPreferences.value
        mascotView?.visualState = MascotVisualState.THINKING
        scope.launch {
            try {
                val res = app.container.apiClient.executeAction(
                    chipId = chip.id,
                    sourceAppPackage = lastState.lastSourcePackage,
                    userLocale = prefs.preferredLocale,
                    redactedText = lastState.lastRedactedText,
                    webpBase64 = lastState.lastRedactedWebpBase64,
                    backendUrlOverride = prefs.backendUrl,
                    allowLocalDemo = prefs.allowLocalDemo
                )
                mascotView?.visualState = MascotVisualState.SPEAKING
                showResultPanel(
                    title = "${res.title} (${res.modelUsed})",
                    body = res.content,
                    chips = emptyList(),
                    copyText = res.copyableText ?: res.content
                )
            } catch (e: Exception) {
                mascotView?.visualState = MascotVisualState.IDLE
                showResultPanel(
                    title = "Action failed",
                    body = e.message ?: "Unknown error",
                    chips = emptyList(),
                    copyText = null
                )
            }
        }
    }

    private fun showResultPanel(
        title: String,
        body: String,
        chips: List<ActionChip>,
        copyText: String?
    ) {
        removePanel()
        val widthPx = (resources.displayMetrics.widthPixels * 0.88f).toInt()
        panelParams = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(48)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedBg("#FAFFFFFF", "#38BDF8", dp(20).toFloat())
        }

        val titleView = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            paint.isFakeBoldText = true
        }
        container.addView(titleView)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }
        val bodyView = TextView(this).apply {
            text = body
            setTextColor(Color.parseColor("#334155"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        scroll.addView(bodyView)
        container.addView(scroll)

        if (chips.isNotEmpty()) {
            val chipRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            }
            for (chip in chips.take(3)) {
                chipRow.addView(pillButton(chip.label) { executeChip(chip) })
            }
            container.addView(chipRow)
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        if (!copyText.isNullOrBlank()) {
            footer.addView(Button(this).apply {
                text = "Copy"
                setOnClickListener { copyToClipboard(copyText) }
            })
        }
        footer.addView(Button(this).apply {
            text = "Close"
            setOnClickListener {
                removePanel()
                mascotView?.visualState = MascotVisualState.IDLE
            }
        })
        container.addView(footer)

        resultPanel = container
        windowManager.addView(container, panelParams)
    }

    private fun removePanel() {
        resultPanel?.let { runCatching { windowManager.removeView(it) } }
        resultPanel = null
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Pixo", text))
        Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun observeSignals() {
        val app = application as PixoApplication
        scope.launch {
            app.container.hudPreferences.collectLatest { prefs ->
                val sizePx = dp(prefs.sizeDp)
                mascotView?.apply {
                    isFullBodyMode = prefs.sizeDp >= 96
                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
                }
                bubbleContainer?.apply {
                    alpha = prefs.opacity
                    bubbleParams.flags = if (prefs.clickThrough) {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    } else {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    }
                    runCatching { windowManager.updateViewLayout(this, bubbleParams) }
                }
            }
        }

        scope.launch {
            PixoAccessibilityService.activePackage.collectLatest { pkg ->
                val blacklisted = app.container.blacklistManager.isBlacklisted(pkg)
                bubbleContainer?.visibility = if (blacklisted) View.GONE else View.VISIBLE
                if (blacklisted) removePanel()
            }
        }
    }

    private fun roundedBg(fillHex: String, strokeHex: String, radiusPx: Float) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        private const val NOTIFICATION_ID = 1001
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, OverlayForegroundService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayForegroundService::class.java))
        }
    }
}
