# FocusGuard 🛡️

A small, fully-offline Android app to fight phone addiction and look after
your health. Kotlin + Jetpack Compose, minSdk 29 (Android 10+).

## In-app update

On launch and from Setup → App update, FocusGuard checks GitHub Releases
(siraanabin/FocusGuard), downloads the universal APK with progress,
verifies size/SHA-256, and opens the installer (allow "Install unknown
apps" when asked). Releases are published by the GitHub Actions workflow.
For updates to install over the old version, set the keystore secrets
(ANDROID_KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD) so
every release has the same signature.

## Features

- **App blocker** — pick distracting apps, start a focus session
  (15m / 30m / 1h / 2h), or set a daily blocking schedule
  (overnight windows like 22:00–07:00 work). Optional **Strict mode**:
  stopping a session early — or editing the blocked list during one —
  requires your PIN.
- **Phone lock** — ruler picker / preset / custom duration (1–1440
  minutes; **hard-capped at 24 hours in code**), plus Instant lock and
  a daily phone-lock schedule. Turning the screen on shows the
  remaining time for 2–5s (default 3s), then turns it back off
  (`GLOBAL_ACTION_LOCK_SCREEN`). There is **no PIN exit**; the only
  early exit is **1 emergency exit per week**, press-and-hold on the
  lock screen itself. A clear warning shows duration and end time
  before starting. The end time is persisted, so the lock survives
  reboot/process death, and it **always expires by itself** at the end
  time (a notification announces the end). Incoming/active calls are
  never locked over (call UI packages + audio call/ringing mode are
  exempt).
- **Eye reminder** — 20-20-20 rule: every 20 minutes a notification asks
  you to look ~20 feet away for 20 seconds. Only while the screen is on.
- **Water reminder** — configurable interval (30–120 min), log glasses
  from the notification ("I drank a glass") or in the app, daily goal.
- **Step counter** — hardware `TYPE_STEP_COUNTER` sensor, daily goal,
  progress bar. Counts only on the phone; no account, no cloud.

- **Home dashboard + Stats** — water/steps/today's lock time, streak,
  next scheduled lock, emergency-exit status; Stats shows real stored
  lock history (7-day bars, month calendar) and, only with Usage
  Access permission, approximate real screen time. No fake numbers.

Everything is stored locally in SharedPreferences. No analytics, no ads.
Internet is used only for the GitHub update check.

## How blocking works (and its limits)

Blocking uses an **AccessibilityService** that listens only for
`TYPE_WINDOW_STATE_CHANGED` events — i.e. *which app* came to the front.
Its configuration sets `canRetrieveWindowContent="false"`, so it cannot
read screen content, messages or passwords. When a blocked app opens
during an active session/schedule, FocusGuard shows its block screen.

Honest limits: the app blocker is a self-control aid — a determined
user can turn the Accessibility service off in Settings or uninstall
the app. The phone lock is stricter (no PIN exit, screen re-locks on
wake) but it is still bounded: never more than 24 hours, calls always
get through, and it always ends by itself. FocusGuard never tries to
prevent uninstall.

## Permissions

| Permission | Why |
|---|---|
| Accessibility service | Detect a blocked app opening (front-window package only); turn the screen back off during a phone lock |
| Display over other apps | Block screen appears reliably, esp. on MIUI/HyperOS |
| Notifications | Eye + water reminders |
| Physical activity | Read the step-counter sensor |
| Battery exemption | Reminders are not delayed by battery optimisation |
| Boot completed | Reschedule reminders after restart |

Reminders use inexact alarms (`setAndAllowWhileIdle`), so no exact-alarm
permission is needed; a reminder may arrive a few minutes late.

## MIUI / HyperOS notes (Xiaomi, Redmi, POCO)

MIUI aggressively kills background apps. For the blocker and reminders to
work reliably:

1. Settings → Apps → FocusGuard → **Autostart: ON**
2. **Battery saver: No restrictions**
3. Other permissions → **Display pop-up windows while running in
   background: Allow**
4. Lock FocusGuard in the Recents screen.

## Build

```sh
./gradlew assembleDebug     # installable debug APK
./gradlew assembleRelease   # signed only if keystore env vars are set
```

Release signing (optional): put `focusguard-release.jks` in `app/` and set
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` environment variables.
Never commit the keystore.

GitHub Actions (`.github/workflows/build.yml`) builds the debug APK on
every push to `main` and uploads it as an artifact. If the repository
secrets `ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and
`KEY_PASSWORD` are set, it also builds and uploads a signed release APK.

<!-- v0.4.0 -->
