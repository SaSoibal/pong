# PONG — Dynamic Multi-Agent Floating AI App

A **mobile-first** floating AI companion powered by Gemini, centered on the **Pong** robot avatar: compact white/cyan casing, glowing digital visor face, dual antennas, articulated limbs, and a chest heart/battery core.

## Highlights
- **Fully animated rig** — every body part expresses state: idle float, listening twitch, thinking spin, speaking equalizer, scanning squint, success fist-pump, blocked shake.
- **Full-Body ↔ Mini-Head morphing** — Pong auto-adapts to its bounding box. ≥ 96 dp = full articulated avatar; < 96 dp (or docked) = torso/arms/legs tuck away and only the head acts as the orb (200 ms squash-and-tuck).
- **9 screens** — Welcome, Dashboard, Floating HUD, Context AI, Rule Builder, Agent Engine, Privacy, Workflows, Voice Chat.
- **Mobile shell** — phone frame, status bar, bottom navigation + "More" sheet, installable PWA (`manifest.json` + `icon.svg`).
- **On-device privacy** — live regex + NLP sanitizer redacts cards / SSNs / OTPs / passwords / emails before anything reaches Gemini.

## Run
```bash
python3 -m http.server 8000
# open http://localhost:8000
```
Best viewed in a mobile viewport (or device toolbar in DevTools). Tap **＋ Install Pong** when prompted to add to home screen.

## Architecture
- `index.html` — mobile app shell + all 9 screens
- `styles.css` — mobile-first CSS, Pong SVG rig & LOD animations
- `app.js` — rig state machine (`pongSVG(state,mini)`), navigation, HUD resize/drag, rules, workflows, voice, sanitizer
- `manifest.json` / `icon.svg` — PWA install assets

> Concept/prototype build (web). The production target maps the overlay to an Android foreground service using `SYSTEM_ALERT_WINDOW` with a Rive/Lottie state machine driven by a `scaleFactor` / `isMiniHead` input from `WindowManager` layout size.
