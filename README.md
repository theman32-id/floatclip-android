# FloatClip

FloatClip is an open-source Android floating clipboard and quick-prompt manager.
A draggable bubble stays above other apps; tapping it opens a compact panel with:

- **Clipboard history** captured when the panel opens, with search, pinning,
  deletion, URL opening, and one-tap OTP/code copying.
- **Snippets & prompts** you can create, edit, and delete. Snippets may contain
  `{{variable_name}}` placeholders; FloatClip asks for each value and copies the
  finished text.
- **Scratchpad notes** that auto-save locally while another app remains visible.

Everything is stored locally with Room and Android preferences. FloatClip has no
account, analytics, ads, or mandatory cloud backend.

## Requirements

- Android 8.0 (API 26) or newer
- JDK 17 for building
- Android SDK platform 34

## Build locally

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Build with GitHub Actions

Push this repository to GitHub. The included workflow at
`.github/workflows/build-apk.yml` builds a debug APK on every push or pull
request to `main`, and can also be started manually from the Actions tab.
Download the `FloatClip-APK` artifact from the completed run.

## First use

1. Install and open FloatClip.
2. Allow **Display over other apps** when Android asks.
3. On Android 13+, allow notifications if you want the running-service
   notification and its Stop action to be visible.
4. Tap **Start floating bubble**.
5. Switch to another app. Drag the bubble to move it, tap it to open the panel,
   tap outside the panel to collapse it, or drag the bubble to **✕ Close** to
   stop the service.

Bubble size (44/52/60dp), opacity (60–100%), and edge snapping can be changed
from the main screen while the bubble is running.

## Android clipboard limitation

Android 10 and newer restrict clipboard reads by background apps: only the
focused app or the default keyboard may read the clipboard. When the bubble
is tapped, FloatClip briefly opens an invisible capture activity to take
window focus, saves the current text clip, then shows the floating panel.
The main screen also provides **Capture clipboard now**.

## Tech stack

- Kotlin
- Jetpack Compose + Material 3
- WindowManager `TYPE_APPLICATION_OVERLAY`
- Foreground service (`specialUse`)
- Room database for clipboard history and snippets
- GitHub Actions CI

## Project layout

```text
app/src/main/java/com/floatclip/app/
├── MainActivity.kt
├── data/       Room entities, DAO, database, repository
├── service/    Floating bubble/panel foreground service
├── ui/         Compose theme, bubble, and popup panel
└── util/       Text detection and local settings
```

## License

MIT. See [LICENSE](LICENSE).
