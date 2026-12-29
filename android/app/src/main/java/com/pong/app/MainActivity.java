package com.pong.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Hosts the Pong web UI (assets/www/index.html) and exposes a small bridge,
 * window.PongAndroid, that starts and stops the floating overlay service.
 */
public class MainActivity extends Activity {

    private static final int REQ_NOTIFICATIONS = 42;

    private WebView webView;
    private String pendingScreen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        webView.addJavascriptInterface(new PongBridge(), "PongAndroid");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                openPendingScreen();
            }
        });
        webView.loadUrl("file:///android_asset/www/index.html");
        setContentView(webView);

        pendingScreen = getIntent().getStringExtra("screen");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        pendingScreen = intent.getStringExtra("screen");
        openPendingScreen();
    }

    private void openPendingScreen() {
        if (pendingScreen == null || webView == null) return;
        String screen = pendingScreen;
        pendingScreen = null;
        // Only the known screen names are allowed through.
        if (!screen.matches("[a-z]+")) return;
        webView.evaluateJavascript("window.PongApp && PongApp.go('" + screen + "')", null);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    /** Methods the web UI can call. JS runs on a background thread, so UI work goes through runOnUiThread. */
    private class PongBridge {

        @JavascriptInterface
        public boolean hasOverlayPermission() {
            return Settings.canDrawOverlays(MainActivity.this);
        }

        /** Opens the system screen where the user grants "Display over other apps". */
        @JavascriptInterface
        public void requestOverlayPermission() {
            runOnUiThread(() -> {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            });
        }

        /** Starts the floating overlay. Returns false if the permission is missing. */
        @JavascriptInterface
        public boolean startOverlay() {
            if (!Settings.canDrawOverlays(MainActivity.this)) return false;
            Intent svc = new Intent(MainActivity.this, OverlayService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
            return true;
        }

        @JavascriptInterface
        public void stopOverlay() {
            stopService(new Intent(MainActivity.this, OverlayService.class));
        }

        @JavascriptInterface
        public boolean isOverlayRunning() {
            return OverlayService.running;
        }

        /** Sets the overlay width in dp (the web HUD slider / drag). */
        @JavascriptInterface
        public void setOverlaySize(int dp) {
            Intent svc = new Intent(MainActivity.this, OverlayService.class)
                    .setAction(OverlayService.ACTION_RESIZE)
                    .putExtra(OverlayService.EXTRA_DP, dp);
            startService(svc);
        }
    }
}
