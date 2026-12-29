# Pixo (Floating AI Screen Companion)

Google Play-compliant **Android-first floating AI assistant widget** (Kotlin + Jetpack Compose + Material 3, targeting **Android 16 / API 36**) paired with a **zero-secret Node 22 TypeScript backend proxy** for Google Gemini.

## Repository Layout
- **`android/`** — Native Android Phase 1 app (`minSdk 30`, `targetSdk 36`):
  - Floating draggable/edge-snapping mini-head (`SYSTEM_ALERT_WINDOW` + `ForegroundService`)
  - Play-compliant tap-only `AccessibilityService` (`isAccessibilityTool="false"`, `canPerformGestures="false"`, `canRetrieveWindowContent="false"`)
  - Zero-permission triggers: `ACTION_PROCESS_TEXT` (*"Ask Pixo"*), Share Sheet (`ACTION_SEND`), Quick Settings Tile
  - On-device **ML Kit OCR v2 Privacy Shield** (blacks out OTPs, cards/Luhn, emails, BD/global phones, SSNs, API keys, custom keywords before WebP `<=1024px` upload)
  - Built-in **Local Demo Mode** fallback + configurable **Backend Proxy URL** in the HUD tab
- **`backend/`** — Zero-secret Node 22 TypeScript backend proxy (`GET /health`, `POST /v1/screen/analyze`, `POST /v1/action/execute`, `POST /v1/workflow/commit`, `GET /v1/user/quota`)
- **`docs/launch_blueprint.md`** — Full product architecture, Play Store compliance checklist, roadmap, and unit economics blueprint

## Download Test APK
Download the latest signed debug APK directly from the **GitHub Releases** tab (`app-arm64-v8a-debug.apk` for modern Android 11–16 phones, or `app-universal-debug.apk` for any device/emulator).

## Quick Verification
```bash
# Backend tests (4/4 passing)
cd backend && npm test

# Android unit tests & APK build (9/9 passing)
cd ../android && gradle testDebugUnitTest assembleDebug --no-daemon
```
