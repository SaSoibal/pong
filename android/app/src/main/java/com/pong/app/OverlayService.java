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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Foreground service that floats a compact Pong head above every app, like the
 * Android accessibility floating button.
 *
 * - Always on top (TYPE_APPLICATION_OVERLAY, needs "Display over other apps").
 * - Drag to move; it snaps to the nearest side edge on release.
 * - Fades to 55% opacity after a few idle seconds; touching it brings it back.
 * - Tap to open a small menu: Voice, Scan, Open app. Tap again to close.
 * - A persistent notification with a Stop action is always shown.
 */
public class OverlayService extends Service {

    static final String ACTION_STOP = "com.pong.app.overlay.STOP";

    private static final String CHANNEL_ID = "pong_overlay";
    private static final int NOTIFICATION_ID = 1001;
    private static final int BUBBLE_DP = 60;
    private static final int MARGIN_DP = 8;
    private static final long IDLE_FADE_MS = 4000L;
    private static final long MENU_AUTO_CLOSE_MS = 5000L;
    private static final float IDLE_ALPHA = 0.55f;

    /** True while the bubble is on screen. Read by MainActivity to sync the switch. */
    static volatile boolean running = false;

    private WindowManager wm;
    private SharedPreferences prefs;
    private float density;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private PongBubbleView bubble;
    private WindowManager.LayoutParams lp;

    private LinearLayout menu;
    private WindowManager.LayoutParams menuLp;

    private final Runnable fadeRunnable = () -> setAlpha(IDLE_ALPHA);
    private final Runnable menuCloseRunnable = this::hideMenu;

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = getSharedPreferences("pong_overlay", MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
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
        if (bubble == null) addBubble();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        hideMenu();
        if (bubble != null) {
            try { wm.removeView(bubble); } catch (IllegalArgumentException ignored) { }
            bubble = null;
        }
        super.onDestroy();
    }

    // ----------------------------------------------------------------- bubble

    private void addBubble() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = dp(BUBBLE_DP);

        bubble = new PongBubbleView(this);
        bubble.setOnTouchListener(new DragListener());

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        lp = new WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = prefs.getInt("x", dm.widthPixels - size - dp(MARGIN_DP));
        lp.y = prefs.getInt("y", dm.heightPixels / 3);
        clampToScreen();

        wm.addView(bubble, lp);
        running = true;
        scheduleFade();
    }

    private void setAlpha(float alpha) {
        if (bubble == null || lp == null) return;
        lp.alpha = alpha;
        wm.updateViewLayout(bubble, lp);
    }

    /** Called on every touch: come back to full opacity and restart the idle timer. */
    private void wake() {
        handler.removeCallbacks(fadeRunnable);
        setAlpha(1f);
    }

    private void scheduleFade() {
        handler.removeCallbacks(fadeRunnable);
        if (menu == null) handler.postDelayed(fadeRunnable, IDLE_FADE_MS);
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
        wm.updateViewLayout(bubble, lp);
        prefs.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------------- menu

    private void toggleMenu() {
        if (menu != null) hideMenu(); else showMenu();
    }

    private void showMenu() {
        if (bubble == null) return;
        handler.removeCallbacks(fadeRunnable);
        setAlpha(1f);

        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(6), dp(6), dp(6), dp(6));
        menu.addView(menuItem("Voice", "voice"));
        menu.addView(menuItem("Scan", "context"));
        menu.addView(menuItem("Open Pong", "dashboard"));

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        menuLp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        menuLp.gravity = Gravity.TOP | Gravity.START;

        // Measure first so the menu can sit beside the bubble on the open side.
        menu.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int menuW = menu.getMeasuredWidth();
        int menuH = menu.getMeasuredHeight();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean bubbleOnLeft = lp.x + lp.width / 2 < dm.widthPixels / 2;
        menuLp.x = bubbleOnLeft ? lp.x + lp.width + dp(MARGIN_DP) : lp.x - menuW - dp(MARGIN_DP);
        menuLp.y = clamp(lp.y + lp.height / 2 - menuH / 2, 0, Math.max(0, dm.heightPixels - menuH));
        menuLp.x = clamp(menuLp.x, 0, Math.max(0, dm.widthPixels - menuW));

        wm.addView(menu, menuLp);
        bubble.setOpen(true);
        handler.postDelayed(menuCloseRunnable, MENU_AUTO_CLOSE_MS);
    }

    private void hideMenu() {
        handler.removeCallbacks(menuCloseRunnable);
        if (menu != null) {
            try { wm.removeView(menu); } catch (IllegalArgumentException ignored) { }
            menu = null;
        }
        if (bubble != null) bubble.setOpen(false);
        scheduleFade();
    }

    private TextView menuItem(String label, String screen) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF01B2A3A);
        bg.setCornerRadius(dp(14));
        t.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(6);
        t.setLayoutParams(p);
        t.setOnClickListener(v -> {
            hideMenu();
            openApp(screen);
        });
        return t;
    }

    private void openApp(String screen) {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("screen", screen);
        startActivity(open);
    }

    // ------------------------------------------------------------------ touch

    /** Drag to move; a short tap toggles the quick menu. */
    private class DragListener implements View.OnTouchListener {
        private final int slop = ViewConfiguration.get(OverlayService.this).getScaledTouchSlop();
        private float downRawX, downRawY;
        private int startX, startY;
        private boolean moved;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    wake();
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = lp.x;
                    startY = lp.y;
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        moved = true;
                        if (menu != null) hideMenu();
                    }
                    if (moved) {
                        lp.x = startX + Math.round(dx);
                        lp.y = startY + Math.round(dy);
                        clampToScreen();
                        wm.updateViewLayout(bubble, lp);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (moved) {
                        snapToNearestEdge();
                    } else {
                        toggleMenu();
                    }
                    scheduleFade();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (moved) snapToNearestEdge();
                    scheduleFade();
                    return true;
                default:
                    return true;
            }
        }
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
