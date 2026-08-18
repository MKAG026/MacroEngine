# MacroEngine — Phase 1

A personal, sideload-only automation app for Android: define **Triggers →
Constraints → Actions**, the same core idea as MacroDroid, built from
scratch and fully owned by you.

Since this is for your own phone only (not the Play Store), there's no app
review process to worry about — you just install the APK directly.

## What Phase 1 covers

**Triggers**
- Time of day (with day-of-week repeat)
- Device boots
- Screen turns on / off
- Battery level crosses above/below a percent (fires once per crossing, not repeatedly)
- Wi-Fi connects / disconnects

**Constraints** (all must pass for a macro to run)
- Time range
- Day of week
- Battery above / below a percent
- Wi-Fi connected / not connected

**Actions**
- Show a notification
- Vibrate
- Speak text out loud (TTS)
- Launch an app
- Toggle the flashlight
- Set media volume

## How the pieces fit together (quick recap)

- `data/Macro.kt` — the shape of a macro: one trigger, a list of constraints, a list of actions.
- `data/MacroStore.kt` — saves/loads your macros as JSON in the app's private storage.
- `engine/MacroDispatcher.kt` — the hub. Every trigger source calls into this; it finds matching macros, checks constraints, runs actions.
- `engine/ConstraintEvaluator.kt` / `engine/ActionExecutor.kt` — the actual "IF" and "DO" logic.
- `engine/MacroForegroundService.kt` — a persistent background service (shows a low-priority "MacroEngine is watching" notification) that keeps screen/battery/Wi-Fi listeners alive.
- `triggers/` — boot receiver and the time-based alarm scheduler.
- `ui/` — the macro list screen and the macro builder screen.

## Building the APK (no local dev environment needed)

1. Create a new **empty** repository on GitHub (don't initialize with a README, since this project already includes one).
2. On the repo page, use **Add file → Upload files**, then drag the entire extracted `MacroEngine` folder in. Modern GitHub's uploader preserves the folder structure, so `app/src/main/...` etc. will land in the right place. Commit directly to `main`.
3. Go to the **Actions** tab of your repo. You should see a "Build APK" workflow either already running (it triggers on push to `main`) or available to run manually via **Run workflow**.
4. Once it finishes (a few minutes), open the completed run and download the **MacroEngine-debug-apk** artifact — it's a zip containing `app-debug.apk`.

## Installing on your phone

1. Transfer `app-debug.apk` to your phone (e.g. via a cloud drive link, or email it to yourself).
2. Tap the file. Android will prompt you to allow installs from that source (Settings → this one-time toggle) — approve it, then install.
3. On first launch:
   - Approve the notification permission prompt.
   - Go to **Settings → Apps → MacroEngine → Battery** and set it to **Unrestricted**, so the background listener isn't killed by battery optimization.
   - If time-based macros seem unreliable, check **Settings → Apps → MacroEngine → Alarms & reminders** is allowed.

## Using it

- Tap **+** to build a macro: name it, pick a trigger (fill in its details, e.g. the time), optionally add constraints, then add one or more actions.
- Tap **Save Macro**.
- Toggle macros on/off from the list, or tap one to edit it, or the trash icon to delete it.

## Known Phase 1 limitations (by design, not oversights)

- No Accessibility-Service-based triggers yet (app-opened, notification-content-match) — that's Phase 2, since it needs a manual permission grant flow.
- No HTTP webhook trigger/action yet — Phase 3, this is the piece that could eventually talk to your Supabase HRMS.
- No variables or if/else branching within a macro yet — Phase 4.
- Constraints are AND-only (no OR groups) for now.

Bring this back whenever you're ready to build the next phase, or if a
specific trigger/action from this list needs adjusting after you've tried
it on your actual phone.
