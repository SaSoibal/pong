# Pong — Floating AI Assistant (mobile)

A mobile-first floating AI companion powered by Gemini, centred on the **Pong** robot: white/cyan casing, glowing visor face, dual antennas, articulated limbs, and a chest heart/battery core.

## Screens (9)
1. **Welcome** — 3-slide tour (swipe or dots), Get Started / Skip Tour
2. **Dashboard** — Pong status, Floating HUD power switch, stats, quick controls, recent actions
3. **Floating HUD & Resize** — drag the box to move, drag corners to resize, Full-Body ↔ Mini-Head morph, HUD customization (size, transparency, dock-on-idle, click-through)
4. **Context Detection** — activity-aware agent chips (compare price, summarize reviews, coupons, specs) with a local redaction pass on typed questions
5. **Rule Builder** — map apps and triggers to Gemini agent modes
6. **Gemini Agent Engine** — model selector (Flash / Pro / Ultra), memory, reasoning depth, tool use, voice
7. **Privacy, Redaction & Permissions** — auto-redaction, custom keywords, permission status, app exclusions, local sandbox
8. **Workflow Automation** — multi-step workflows with triggers and toggles
9. **Voice Chat** — live conversation loop with listening / thinking / speaking states

## Pong rig states
`idle` (hover) · `listening` (antenna ripples) · `thinking` (chin pose, spinner) · `speaking` (equalizer) · `scanning` (scanline, scope) · `waving` · `success` · `blocked`

Full-Body at ≥ 96 dp; below 96 dp the torso and limbs tuck into a 200 ms squash-and-tuck morph and only the head remains (eyes, antennas and head motion stay active).

## Run
```bash
python3 -m http.server 8000
# open http://localhost:8000
```

## Floating over other apps (Android)
The APK runs `OverlayService`, a foreground service that draws Pong as a window on top of every app (`TYPE_APPLICATION_OVERLAY`).

Setup on the phone (once):
1. Open Pong and turn on **Floating HUD** (dashboard switch or *Launch Floating Widget*).
2. Android opens **Display over other apps**. Turn Pong on there, then go back and turn the switch on again.
3. Allow notifications when asked. The notification has a **Stop** action.

Overlay controls: drag Pong to move it (it snaps to the nearest side edge), drag the corner dot to resize (40–260 dp; below 96 dp it becomes Mini-Head), tap Pong to open the voice screen.

Not included yet: reading other apps' screens. That needs an Accessibility service, so the context chips are still demo data.

## Android APK
`android/` is a WebView wrapper. CI (`.github/workflows/build-apk.yml`) copies the web files into `android/app/src/main/assets/www`, builds a debug APK on every push to this branch, and publishes it to the `apk-latest` release.

## Prototype limits
- Gemini replies, screen reading, and the overlay service are simulated in this build. The redaction pass runs locally on text.
- The production target is an Android foreground service with a `SYSTEM_ALERT_WINDOW` overlay and a Rive/Lottie rig driven by the box size.
