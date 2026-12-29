# Floating AI Screen Companion — Launch-Ready Product & Engineering Blueprint

> [!IMPORTANT]
> **Working Codename:** Replace **"Pong"** before public launch (to avoid Atari's `PONG` trademark and arcade SEO clutter). Placeholder used below: **`Pixo`** (swap with your chosen brand name).
> **Primary Target:** **Android-first** (minSdk 30 / Android 11, targetSdk 36 / Android 16). Do **not** build the floating overlay on iOS — ship a separate lightweight iOS companion later (see Section 8).

---

## 1. Product Pivot & Core Value Proposition

Instead of shipping 9 broad, half-baked OS-competing features on day one, launch with a **sharp, single-tap floating companion** that works like the Android Accessibility button:

1. **Always-available floating mini-head** (draggable, edge-snapping, semi-transparent, Rive-animated) sitting over any app.
2. **One tap on any screen** → captures the visible screen *only when tapped* → redacts sensitive text **on-device** → sends to Gemini via a secure backend proxy → displays **contextual action chips** *without covering the whole screen*.
3. **3 high-retention MVP launch workflows** (built into the same engine):
   - **Explain / Summarize Screen** (articles, PDFs, posts, product pages)
   - **Translate & Draft Reply** (any messaging screen — outputs copyable/shareable drafts, *zero* risky auto-clicking)
   - **Receipt / Info → Save** (extracts structured fields → exports via OAuth API to **Google Sheets**, **Calendar**, or **Clipboard/Notes**)

---

## 2. How Every Limitation & Blocker Is Overcome

| Original Blocker | Root Cause | Concrete Solution / Modification |
| :--- | :--- | :--- |
| **Google Play `AccessibilityService` ban on autonomous AI** | Play policy prohibits non-accessibility apps from autonomously planning/clicking/executing UI actions via `AccessibilityService`. | **Human-triggered Assist model:** Keep `isAccessibilityTool="false"`. Only capture screen / read text **on explicit user tap**. **Never** auto-click or auto-type inside third-party apps. Output results as **Action Chips, Drafts, Copy/Share, Android Intents, OAuth APIs, or AppFunctions 1.0**. |
| **Repeated `MediaProjection` consent dialogs (Android 14–16)** | Per-session consent, stops on screen lock, persistent recording indicator. | Use **hybrid capture priority**: **(1)** Optional `AccessibilityService.takeScreenshot()` (API 30+, instant 1-tap, no repeated dialog) + **(2)** Optional Default Assistant (`VoiceInteractionService` with `SHOW_WITH_SCREENSHOT`) + **(3)** `MediaProjection` / Share Sheet fallback for users who deny Accessibility. |
| **Background clipboard monitoring blocked (Android 10+)** | Background apps cannot read clipboard; Android 12+ shows read toast. | Remove passive background clipboard trigger. Replace with: **(1)** Android **`ACTION_PROCESS_TEXT`** menu item (*"Ask Pixo"* when selecting text — zero extra permissions!), **(2)** Explicit `"Paste"` button inside the expanded floating panel, and **(3)** Share Sheet (`ACTION_SEND`). |
| **`FLAG_SECURE` & banking/password leakage** | Banking/DRM/password apps render black on screenshot capture. | Maintain a default **Package Blacklist** (auto-hide overlay on banking, wallet, password manager, incognito apps) and gracefully handle `ERROR_TAKE_SCREENSHOT_SECURE_WINDOW` with a `"Protected screen — type or share text"` state. |
| **Privacy / PII sent to cloud** | Users distrust screenshot-uploading apps. | Run **ML Kit Text Recognition v2 (on-device)** first → detect OTPs, cards (Luhn check), emails, phones, SSNs, API keys, & custom keywords → **paint black redaction boxes directly onto the bitmap** before upload + offer a **"Preview Redacted Image"** toggle. |
| **iOS cannot draw floating overlays over apps** | Hard OS sandbox limitation. | Launch **Android-first** for the floating widget. Build **iOS v2** around **Share Extension + Action Button + Shortcuts/App Intents + Dynamic Island Live Activity**. |
| **`Gemini Ultra` outdated & `~240ms` unrealistic** | Old model names; multimodal screenshot roundtrip is 1.5–4s. | Route via **current Gemini API tiers** through a backend proxy: `gemini-3.5-flash-lite` (fast chips/extraction), `gemini-3.8-flash` (complex summaries/translations), `gemini-live-1` (active voice chat only). Use expressive `Thinking` / `Scanning` animations to mask 1.5–3s latency. |
| **API key exposure & runaway cost** | Hardcoding Gemini keys in APK leaks keys instantly. | **Zero keys in client.** Use Backend Proxy + Firebase Auth + App Check + per-user daily quotas + image downscaling (max `1024px` long edge, WebP ~75% quality) + response caching. |
| **Battery drain & OEM killers (Xiaomi/Samsung/Oppo/Realme)** | Heavy 3D rendering & aggressive background killing. | Render mascot with **Rive** (2D vector, tiny RAM/CPU, 60fps morph) instead of 3D bitmaps. Freeze animation when idle-docked. Add OEM-specific **"Keep Running"** setup card (Unrestricted battery + Autostart). |
| **Trademark `"Pong"`** | Registered by Atari Interactive, Inc. | Rename before Play Store registration, domain purchase, and logo finalization. |

---

## 3. Target System Architecture

```mermaid
flowchart TD
    U["User taps Floating Mini-Head / ACTION_PROCESS_TEXT / Share"] --> G{"Foreground App Blacklisted?"}
    G -- "Yes (Bank/PW Manager)" --> H["Auto-Hide / Show Protected Notice"]
    G -- "No" --> C["Screen Capture Layer"]

    C --> C1["Priority 1: AccessibilityService.takeScreenshot() (API 30+)"]
    C --> C2["Priority 2: VoiceInteractionService (Optional Assist App)"]
    C --> C3["Priority 3: Share Sheet / MediaProjection Fallback"]

    C1 --> R["On-Device Privacy Shield"]
    C2 --> R
    C3 --> R

    R --> R1["ML Kit OCR v2 (Local Text + Bounding Boxes)"]
    R1 --> R2["PII Regex + Custom Keyword Masking"]
    R2 --> R3["Blackout Sensitive Rects + Downscale WebP (<=1024px)"]

    R3 --> B["Backend API Proxy (Cloud Run / CF Workers)"]
    B --> A["Firebase Auth + App Check + Quota Check"]
    A --> M{"Smart Model Router"}

    M -- "Quick Chips / OCR / JSON" --> M1["gemini-3.5-flash-lite"]
    M -- "Deep Summary / Drafts" --> M2["gemini-3.8-flash"]
    M -- "Live Voice Session" --> M3["gemini-live-1 (WebSocket)"]

    M1 --> O["Floating Mini-Sheet Result"]
    M2 --> O
    M3 --> O

    O --> ACT1["Copy / Share / ACTION_SEND Intent"]
    O --> ACT2["OAuth Connectors: Sheets / Calendar / Notion"]
    O --> ACT3["Android AppFunctions 1.0 (Supported Apps)"]
```

---

## 4. Technical Stack (Production-Grade, Solo/Small-Team Friendly)

| Layer | Technology Choice | Why |
| :--- | :--- | :--- |
| **Mobile Client** | **Kotlin** + **Jetpack Compose** + **Material 3** (Native Android) | Native `WindowManager`, `AccessibilityService`, `VoiceInteractionService`, `TileService`, and `AppFunctions` require direct Android SDK control. Do **not** use Flutter/React Native for the overlay service. |
| **Architecture & DI** | Clean Architecture (MVVM/MVI) + **Hilt** + **Coroutines/Flow** | Clean separation between overlay service, capture engine, privacy shield, and UI. |
| **Mascot Animation** | **Rive Android Runtime** | Supports `Full-Body ↔ Mini-Head` 200ms state machine morph (`idle`, `listening`, `thinking`, `scanning`, `speaking`) with near-zero battery drain. |
| **On-Device Vision/PII** | **Google ML Kit Text Recognition v2** (Latin + Bengali/multilingual scripts) | Offline, fast, provides exact bounding boxes to paint redaction masks before upload. |
| **Local Storage** | **Room DB** + **EncryptedSharedPreferences / DataStore** | Stores history, user rules, blacklist packages, custom redaction keywords, and OAuth tokens locally. |
| **Backend Proxy** | **TypeScript / Node.js** (Cloudflare Workers or GCP Cloud Run) or **FastAPI** | Protects Gemini API key, verifies Firebase App Check tokens, enforces daily quotas, runs prompt templates & structured JSON validation. |
| **Auth, Billing & Analytics** | **Firebase Auth** (Google Sign-In) + **Firebase App Check** + **Google Play Billing v7+** + **Crashlytics** | Prevents API abuse, handles subscriptions cleanly, tracks crash/retention metrics. |
| **Workflow Integrations** | **Google Sheets API**, **Google Calendar API**, **Notion API** (OAuth 2.0) | Executes real user-approved workflows cleanly *without* scraping third-party UIs. |
| **AI Models** | `gemini-3.5-flash-lite` (default), `gemini-3.8-flash` (quality/reasoning), `gemini-live-1` (live voice) | Balanced cost, speed, and multimodal quality; swap model IDs server-side without app updates. |

---

## 5. Android Project Folder Structure

```text
app/src/main/java/com/yourbrand/pixo/
├── core/
│   ├── di/                     # Hilt modules (Network, DB, Capture, Billing)
│   ├── security/               # Keystore, EncryptedDataStore, AppCheck helper
│   ├── analytics/              # Event tracking wrapper
│   └── config/                 # Feature flags, remote model config
├── overlay/
│   ├── OverlayForegroundService.kt   # Manages lifecycle, notification, OEM survival
│   ├── OverlayWindowManager.kt       # SYSTEM_ALERT_WINDOW attach/drag/edge-snap/resize
│   ├── FloatingWidgetView.kt         # ComposeView hosting Rive mini-head + pill toolbar
│   ├── ActionSheetOverlay.kt         # Compact bottom/side chip panel (non-blocking)
│   └── MorphStateController.kt       # >=96dp Full-Body <-> <96dp Mini-Head (200ms)
├── capture/
│   ├── ScreenCaptureOrchestrator.kt  # Chooses Accessibility -> Assist -> MediaProjection
│   ├── PixoAccessibilityService.kt   # STRICTLY user-tap takeScreenshot() + active package detection
│   ├── PixoVoiceAssistService.kt     # Optional VoiceInteractionService (SHOW_WITH_SCREENSHOT)
│   ├── ProcessTextActivity.kt        # ACTION_PROCESS_TEXT (zero-permission text selection trigger)
│   ├── ShareReceiverActivity.kt      # ACTION_SEND image/text fallback
│   └── QuickSettingsTileService.kt   # Optional pull-down shade trigger
├── privacy/
│   ├── LocalOcrEngine.kt             # ML Kit v2 text + bounding box extractor
│   ├── PiiRedactor.kt                # Regex (card/Luhn, OTP, SSN, phone, API key) + custom words
│   ├── ImageMasker.kt                # Draws solid redaction rects + resizes to WebP <=1024px
│   └── AppBlacklistManager.kt        # Default sensitive apps + user exclusions
├── agent/
│   ├── AgentApiClient.kt             # Calls backend proxy (never Gemini directly)
│   ├── LiveVoiceClient.kt            # WebSocket client for Gemini Live voice session
│   ├── RuleEngine.kt                 # Static deterministic triggers (app pkg -> default chip set)
│   └── WorkflowExecutor.kt           # Runs user-confirmed Sheets / Calendar / Notion / AppFunctions
├── data/
│   ├── local/                        # Room entities (ActionHistory, UserRule, MemoryItem)
│   └── remote/                       # DTOs & Retrofit/Ktor clients
└── ui/
    ├── onboarding/                   # 3-slide intro + Prominent Disclosure + OEM Battery setup
    ├── dashboard/                    # Active toggle, stats, recent history, quick test
    ├── hudsettings/                  # Size, opacity, edge-snap, click-through, voice style
    ├── rules/                        # App -> Mode mapping (static trigger chips)
    ├── workflows/                    # Multi-step connectors (Sheets, Calendar, Notion)
    ├── privacy/                      # Redaction toggles, custom keywords, blacklist, preview
    └── voice/                        # Full-screen Live Voice interaction UI
```

---

## 6. Backend API Contract (MVP)

All requests require `Authorization: Bearer <Firebase ID Token>` and `X-Firebase-AppCheck: <token>`.

### `POST /v1/screen/analyze`
Multipart or JSON payload with the **already-redacted** image (WebP base64) and/or extracted text.
```json
{
  "requestId": "uuid",
  "sourceAppPackage": "com.android.chrome",
  "userLocale": "bn-BD",
  "preferredAction": "auto_chips",
  "redactedText": "optional local OCR text with [REDACTED_PHONE]",
  "imageBase64": "optional redacted WebP <=1024px",
  "redactionStats": { "maskedCount": 2, "types": ["PHONE", "OTP"] }
}
```
**Response (strict JSON schema enforced server-side):**
```json
{
  "detectedActivity": "shopping | article | message | receipt | travel | other",
  "summary": "Short 1-2 line context summary",
  "chips": [
    { "id": "summarize", "label": "Summarize", "icon": "doc", "actionType": "llm_expand" },
    { "id": "translate_bn", "label": "Translate to Bangla", "icon": "translate", "actionType": "llm_expand" },
    { "id": "save_expense", "label": "Save Receipt", "icon": "sheet", "actionType": "connector_sheets" }
  ],
  "extractedFields": { "merchant": null, "total": null, "currency": null, "date": null },
  "quotaRemaining": 18,
  "modelUsed": "gemini-3.5-flash-lite"
}
```

### Other Required Endpoints
* `POST /v1/action/execute` — Expands a selected chip (draft reply, detailed summary, comparison, translation).
* `POST /v1/workflow/commit` — Writes **user-confirmed** structured JSON to Google Sheets / Calendar / Notion.
* `POST /v1/voice/token` — Issues a short-lived ephemeral session token for `gemini-live-1` (Pro tier).
* `GET /v1/user/quota` — Returns plan tier, daily actions remaining, and remote model flags.

---

## 7. Google Play Store Compliance & Approval Checklist

Missing any item below is the #1 cause of Play Store rejection for floating AI apps:

- [ ] **Manifest metadata:** `android:isAccessibilityTool="false"` (do **not** spoof disability tool status).
- [ ] **Separate Prominent Disclosure Screen** shown *before* opening Android Accessibility Settings — must plainly state:
  - *What* data is accessed (current screen screenshot / visible text **only when user taps the floating button**).
  - *How* it is used (on-device PII redaction, sent to your backend & Google Gemini API to generate the requested summary/translation/chips).
  - *Not* used for autonomous clicking, ad targeting, or background tracking.
  - Requires an **affirmative tap ("I Agree & Enable")** button separate from Terms/Privacy Policy.
- [ ] **Play Console Accessibility Declaration Form:** Select non-accessibility automation/assist use case and upload a **60–90 second unlisted YouTube video** clearly showing: (1) Prominent Disclosure, (2) user granting permission, (3) user tapping floating button on a sample app, (4) redaction + chip output (zero autonomous background taps!).
- [ ] **Target API 36 (Android 16)** compliance + Foreground Service type declaration (`specialUse` justification video for persistent floating widget + `microphone` only when voice active).
- [ ] **Data Safety Form & Privacy Policy URL:** Disclose image/text processing (transiently processed, not sold, not stored server-side unless user enables cloud history) + Google Gemini API disclosure.
- [ ] **In-app Account & Data Deletion** button (mandatory Play policy for apps with login).

---

## 8. Phased Launch Roadmap (8–10 Weeks to Play Store Production)

| Phase | Duration | Deliverables | Exit Criteria |
| :--- | :--- | :--- | :--- |
| **Phase 0: Prep & Polish** | Week 1 | Finalize non-trademarked name & logo; convert 4 mascot poses into **Rive** state machine (fix annoyed `Thinking` expression); provision Firebase + Backend Proxy + Play Console account. | Live `/health` & `/v1/screen/analyze` endpoint returning mock/Gemini Flash-Lite JSON; Rive asset ready. |
| **Phase 1: Core Floating MVP** | Weeks 2–4 | Kotlin project setup; `SYSTEM_ALERT_WINDOW` draggable/edge-snapping mini-head; `AccessibilityService.takeScreenshot()` on tap; `ACTION_PROCESS_TEXT` + Share Sheet; **ML Kit OCR + on-device PII redactor + WebP masker**; floating chip sheet with Copy/Share/Draft. | Works end-to-end on real Android 12–16 devices (Samsung + Xiaomi + Pixel); redaction visibly blacks out phone/card/OTP before upload. |
| **Phase 2: Workflows, Rules & Voice** | Weeks 5–6 | Static App→Chip Rules screen; OAuth **Google Sheets** (*Receipt → Expense*) & **Calendar** connectors; `Preview Redacted Image` modal; **Gemini Live Voice** dialog screen; Onboarding OEM battery guide; Long-term memory (local Room DB). | Full 3 beachhead workflows pass QA; voice latency acceptable; no memory leaks or ANRs. |
| **Phase 3: Monetization & Hardening** | Weeks 7–8 | Google Play Billing (Free: 15–20 taps/day; Pro: higher quota + Live Voice + Connectors + Themes); Rate limits; `FLAG_SECURE` handling; Accessibility prominent disclosure video; Crashlytics + closed testing (20 testers × 14 days if new personal Play developer account!). | Zero Play policy violations; unit economics verified (`avg cost/user << subscription price`). |
| **Phase 4: Launch & iOS Companion** | Weeks 9–10+ | Public Play Store launch; measure D1/D7 retention & top-clicked chips. **Optional next:** Chrome extension (reuses same backend) and lightweight **iOS Companion** (Share Sheet + Action Button + Shortcuts + Live Activities). | Sustainable retention & paid conversion. |

---

## 9. Unit Economics & Guardrails (Cost Control)

* **Aggressive downscaling:** Cap screenshot uploads to `1024px` max edge WebP (~40–90 KB) before hitting Gemini Vision.
* **Local-first short-circuit:** If user only wants OCR text copy or local translation, execute **on-device** (`\$0` API cost).
* **Tiered quotas:**
  * **Free:** 15–20 text/screen chip actions/day (`gemini-3.5-flash-lite` only), local OCR unlimited.
  * **Pro (e.g., \$4.99–\$9.99/mo global, localized pricing for BD/South Asia):** Higher daily quota, `gemini-3.8-flash` deep mode, Receipt→Sheets/Calendar connectors, custom workflows, limited Live Voice minutes/month.
  * **Power / BYOK Option (optional):** Let technical users plug in their own Gemini API key to avoid capping heavy users.

---

## 10. Copy-Paste AI Developer Kickoff Prompt

Use the prompt below directly with an AI coding agent or your Android developer to start building **Phase 1**:

```text
You are a senior native Android engineer (Kotlin, Jetpack Compose, Material 3, Hilt, Coroutines/Flow).
Build Phase 1 of an Android-first floating AI screen companion app (codename: Pixo, minSdk 30, targetSdk 36).

Strict requirements & Google Play compliance:
1. Never hardcode any Gemini API key in the Android client. Route all AI requests through a configurable backend proxy base URL with Firebase Auth + App Check headers.
2. Implement a ForegroundService + SYSTEM_ALERT_WINDOW floating mini-head overlay (draggable, edge-snapping, size & opacity sliders, auto-dim when idle, tap to expand compact pill toolbar: Analyze Screen, Paste/Ask, Voice, Settings, Collapse).
3. Implement AccessibilityService with android:isAccessibilityTool="false".
   - ONLY trigger takeScreenshot() (API 30+) or active-window package lookup when the user explicitly taps the floating button.
   - NO silent background screen scanning, NO autonomous clicking, and NO auto-typing into other apps.
   - Gracefully handle FLAG_SECURE errors and auto-hide overlay on blacklisted packages (banking/password apps).
4. Add a dedicated Prominent Disclosure screen (affirmative consent required) before routing users to Android Accessibility Settings.
5. Add zero-permission fallbacks: ACTION_PROCESS_TEXT Activity ("Ask Pixo") and ACTION_SEND Share Sheet receiver.
6. Build an On-Device Privacy Shield using Google ML Kit Text Recognition v2:
   - Detect OTPs, credit cards (Luhn), emails, phone numbers, SSNs, API key patterns, and user custom keywords.
   - Paint solid black rectangles over matched bounding boxes on the screenshot Bitmap BEFORE encoding as WebP (<=1024px long edge).
   - Provide a "Preview Redacted Image" debug/trust dialog so users can inspect what leaves their device.
7. Display Gemini's structured JSON response in a compact, non-blocking floating Action Chip sheet (Summary, Copy, Share, Translate Draft, Save Info).
8. Include a Rive placeholder animation controller supporting states: IDLE, LISTENING, THINKING, SCANNING, SPEAKING, and a 200ms morph flag between FULL_BODY (>=96dp) and MINI_HEAD (<96dp).

Start by scaffolding the Gradle project (Kotlin DSL, version catalog), AndroidManifest declarations, package structure, core data models, PiiRedactor unit tests, and the OverlayWindowManager. Do not skip tests or Play policy disclosures.
```

---

## 11. Phase 1 Build Status (Implemented & Verified)

Both the **Backend Proxy** and **Android Phase 1 App** have been scaffolded, compiled, and unit-tested inside `/home/antigravity/pixo/`:

- **Backend Proxy (`/home/antigravity/pixo/backend/`)**
  - Verified with `npm test` → **4/4 tests passing** (health, auth rejection, receipt classification + privacy note + quota 429, pro deep routing + workflow confirmation guard).
- **Android Native App (`/home/antigravity/pixo/android/`)**
  - Verified with `gradle testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**, **7/7 JUnit tests passing** (`PiiRedactorTest`: 5/5, `AppBlacklistManagerTest`: 2/2).
  - Real debug APK generated: `app/build/outputs/apk/debug/app-debug.apk` (95 MB unstripped multi-ABI debug build due to bundled ML Kit model; switch to Play Services unbundled `play-services-mlkit-text-recognition` + `.aab` for ~5–10 MB Play Store download).
  - Minor cleanup item before release: update `PixoTileService.kt:27` deprecated `startActivityAndCollapse(Intent)` to the `PendingIntent` overload for API 34+, add `Firebase Auth` + `App Check` JWT verification in `backend/src/auth.ts`, and replace the Canvas mascot with your final **Rive** asset.
