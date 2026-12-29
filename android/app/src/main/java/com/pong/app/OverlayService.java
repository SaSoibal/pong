package com.pong.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Foreground service that floats the Pong rig above every other app.
 *
 * Uses TYPE_APPLICATION_OVERLAY, which requires the user to grant
 * "Display over other apps" (SYSTEM_ALERT_WINDOW) in Settings.
 *
 * - Drag Pong anywhere; it snaps to the nearest side edge on release.
 * - Drag the corner handle to resize (40–260 dp). Below 96 dp Pong shows as a Mini-Head.
 * - Tap Pong to open the app on the voice screen.
 * - A persistent notification with a Stop action is always shown.
 */
public class OverlayService extends Service {

    static final String ACTION_STOP = "com.pong.app.overlay.STOP";
    static final String ACTION_RESIZE = "com.pong.app.overlay.RESIZE";
    static final String EXTRA_DP = "dp";

    private static final String CHANNEL_ID = "pong_overlay";
    private static final int NOTIFICATION_ID = 1001;
    private static final int MIN_DP = 40;
    private static final int MAX_DP = 260;
    private static final float RATIO = 1.2f; // height = width * 1.2, same as the web HUD
    private static final int MARGIN_DP = 8;

    /** True while the overlay window is on screen. Read by MainActivity to sync the UI. */
    static volatile boolean running = false;

    private WindowManager wm;
    private SharedPreferences prefs;
    private float density;
    private int sizeDp = 150;
    private FrameLayout root;
    private WebView web;
    private WindowManager.LayoutParams lp;

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = getSharedPreferences("pong_overlay", MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
        sizeDp = prefs.getInt("size_dp", 150);
        createChannel();
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_RESIZE.equals(action) && intent != null) {
            int dp = intent.getIntExtra(EXTRA_DP, sizeDp);
            if (root == null) {
                sizeDp = clamp(dp, MIN_DP, MAX_DP);
            } else {
                setSizeDp(dp);
                prefs.edit().putInt("size_dp", sizeDp).apply();
            }
            return START_STICKY;
        }
        if (root == null) addOverlay();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (root != null) {
            try { wm.removeView(root); } catch (IllegalArgumentException ignored) { }
            root = null;
            web = null;
        }
        super.onDestroy();
    }

    // ----------------------------------------------------------------- overlay

    private void addOverlay() {
        DisplayMetrics dm = getResources().getDisplayMetrics();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);

        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript("window.PongHud && PongHud.setSize(" + sizeDp + ")", null);
            }
        });
        web.setOnTouchListener(new DragListener());
        web.loadUrl("file:///android_asset/www/hud.html");
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        // Resize handle, bottom-right corner
        View handle = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(Color.WHITE);
        dot.setStroke(dp(2), 0xFF2EA6BB);
        handle.setBackground(dot);
        handle.setOnTouchListener(new ResizeListener());
        int h = dp(22);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(h, h, Gravity.END | Gravity.BOTTOM);
        root.addView(handle, hp);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        lp = new WindowManager.LayoutParams(
                dp(sizeDp), dp(boxHeightFor(sizeDp)),
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = prefs.getInt("x", dm.widthPixels - dp(sizeDp) - dp(MARGIN_DP));
        lp.y = prefs.getInt("y", dm.heightPixels / 3);

        wm.addView(root, lp);
        running = true;
    }

    private void setSizeDp(int dp) {
        sizeDp = clamp(dp, MIN_DP, MAX_DP);
        if (lp != null && root != null) {
            lp.width = dp(sizeDp);
            lp.height = dp(boxHeightFor(sizeDp));
            clampToScreen();
            wm.updateViewLayout(root, lp);
        }
        if (web != null) {
            web.evaluateJavascript("window.PongHud && PongHud.setSize(" + sizeDp + ")", null);
        }
    }

    private void clampToScreen() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        lp.x = clamp(lp.x, 0, Math.max(0, dm.widthPixels - lp.width));
        lp.y = clamp(lp.y, 0, Math.max(0, dm.heightPixels - lp.height));
    }

    private void snapToNearestEdge() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int margin = dp(MARGIN_DP);
        int center = lp.x + lp.width / 2;
        lp.x = center < dm.widthPixels / 2 ? margin : dm.widthPixels - lp.width - margin;
        clampToScreen();
        wm.updateViewLayout(root, lp);
        savePosition();
    }

    private void savePosition() {
        prefs.edit().putInt("x", lp.x).putInt("y", lp.y).putInt("size_dp", sizeDp).apply();
    }

    private static int boxHeightFor(int widthDp) {
        return Math.round(widthDp * RATIO);
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private float pxToDp(float px) {
        return px / density;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------- touch

    /** Drag to move; a short tap opens the app on the voice screen. */
    private class DragListener implements View.OnTouchListener {
        private final int slop = ViewConfiguration.get(OverlayService.this).getScaledTouchSlop();
        private float downRawX, downRawY;
        private int startX, startY;
        private boolean moved;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = lp.x;
                    startY = lp.y;
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) moved = true;
                    if (moved) {
                        lp.x = startX + Math.round(dx);
                        lp.y = startY + Math.round(dy);
                        clampToScreen();
                        wm.updateViewLayout(root, lp);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (moved) {
                        snapToNearestEdge();
                    } else {
                        openApp();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (moved) snapToNearestEdge();
                    return true;
                default:
                    return true;
            }
        }
    }

    /** Drag the corner handle to change Pong's size. */
    private class ResizeListener implements View.OnTouchListener {
        private float downRawX;
        private int startSize;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    startSize = sizeDp;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dxDp = pxToDp(e.getRawX() - downRawX);
                    setSizeDp(Math.round(startSize + dxDp));
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    savePosition();
                    return true;
                default:
                    return true;
            }
        }
    }

    private void openApp() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("screen", "voice");
        startActivity(open);
    }

    // ----------------------------------------------------------- notification

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Pong floating assistant",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Shown while Pong is floating over other apps");
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        PendingIntent openPi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopPi = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Pong is floating")
                .setContentText("Tap Stop to hide Pong from your screen")
                .setContentIntent(openPi)
                .setOngoing(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            b.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPi).build());
        }
        return b.build();
    }
}
