# Pixo Companion — Android Phase 1 (Kotlin + Compose)

Google Play-compliant floating AI screen companion targeting **Android 16 (API 36)** (`minSdk 30`).

## Key Safety & Play Policy Guarantees
- **Zero Gemini API keys in APK:** talks exclusively to `pixo/backend` (`BuildConfig.BACKEND_BASE_URL`).
- **`android:isAccessibilityTool="false"`** with `canPerformGestures="false"` and `canRetrieveWindowContent="false"`.
- **Dedicated Prominent Disclosure Dialog** shown before routing to Accessibility Settings.
- **Tap-only `takeScreenshot()`** + **Auto-hide Blacklist** (bKash, Nagad, banks, password managers, authenticators).
- **On-device ML Kit OCR v2 Privacy Shield** paints solid black redaction boxes before WebP (`<=1024px`) upload.
- **Zero-permission fallbacks:** `ACTION_PROCESS_TEXT` (*"Ask Pixo"*) + Share Sheet (`ACTION_SEND`).

## Local Setup
1. Start the backend proxy:
   ```bash
   cd ../backend && npm test && npm start
   ```
2. Build & run unit tests:
   ```bash
   gradle testDebugUnitTest assembleDebug
   ```
3. On an Android emulator, `10.0.2.2:8787` automatically maps to your host machine's `localhost:8787`. On a physical phone, pass your LAN IP or HTTPS deployed proxy URL.
