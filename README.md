# SendVis

Share photos and files from your Android phone through [Send](https://github.com/timvisee/send) — by default the
public instance **https://send.vis.ee**. Files are encrypted on the phone, uploaded, and you get a link that expires
on its own. The recipient only needs a web browser.

## Screenshots

Follows the system setting. The dark theme is **true black** for OLED screens: black background, dark grey cards,
dimmed buttons and an inverted QR code (a button switches it back to black on white for old scanner apps).

| | Light | Dark (OLED) |
|---|:---:|:---:|
| **Start** | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="240" alt="Main screen, light theme"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="240" alt="Main screen, true-black dark theme"> |
| **Uploaded** | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="240" alt="Link and QR code after an upload, light theme"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="240" alt="Link and inverted QR code after an upload, dark theme"> |

## Features

- **Share target**: select one or several photos or files in any app → **Share** → **Upload to Send**.
- Pick photos or files inside the app.
- **End-to-end encryption** compatible with the Send web client (AES-128-GCM). The key is only in the part of the
  link after `#`, which never reaches the server — it cannot see file contents or names.
- Expiry (5 minutes – 3 days) and download limit (1–20), as offered by the server; the server's size limit is shown
  (send.vis.ee: 2.5 GB and 64 files per upload).
- Progress and cancel; copy, share or show the link as a **QR code**.
- Upload history on the phone; delete an upload from the server at any time.
- Works with any Send v3 server (settings).
- Light theme and a true-black dark theme for OLED screens.
- One-handed use: the main buttons sit in the middle of the screen.
- No ads, no tracking, no Google services. Free software (GPL-3.0).

SendVis is an independent project, not affiliated with Mozilla or with the operator of send.vis.ee. The server
software is [timvisee/send](https://github.com/timvisee/send) (MPL-2.0); see also its CLI client
[ffsend](https://github.com/timvisee/ffsend). The operator of send.vis.ee agreed to the name and to send.vis.ee as the
default server ([timvisee/send#247](https://github.com/timvisee/send/issues/247)). send.vis.ee is run on a limited
budget and may not stay online forever; for heavy use, consider running your own Send server and setting it in
SendVis's settings.

## Install

- **GitHub**: download `sendvis-X.Y.Z.apk` from [Releases](https://github.com/edname/send-vis-android/releases).
  The app tells you when a newer release is out (can be switched off in the settings).
- **F-Droid**: submission in preparation. It will ship the same signed APK, so you can switch between both.

Signing certificate SHA-256 (check with `apksigner verify --print-certs`):
`68:88:FD:FE:F7:30:B2:BF:0B:0E:7F:4C:A1:35:D7:2A:F8:95:6E:33:26:C2:E2:01:8A:3A:4E:90:62:95:1C:1C`

## Build

Requirements: JDK 17 or newer, Android SDK (platform 37.2 is installed automatically when the SDK licences are
accepted).

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # unsigned release APK, as F-Droid builds it
./gradlew testDebugUnitTest lintDebug
```

## Documentation

| Document | Contents |
|---|---|
| [AGENTS.md](AGENTS.md) | Start here when contributing: repository map, rules, commands |
| [docs/architecture.md](docs/architecture.md) | How the app is built: code map, flows, state, privacy |
| [docs/protocol.md](docs/protocol.md) | The Send v3 protocol and send.vis.ee limits |
| [docs/testing.md](docs/testing.md) | Unit, live and emulator tests, results |
| [docs/release.md](docs/release.md) | Versioning, releases, F-Droid |
| [docs/status.md](docs/status.md) | Current state, next steps, backlog |

## Contributing

Issues and pull requests are welcome. Please keep everything in English, use only FOSS dependencies, and run
`./gradlew testDebugUnitTest lintDebug assembleDebug` before submitting. Details in [AGENTS.md](AGENTS.md).

## License

[GPL-3.0-only](LICENSE).

The app icon uses the "cloud" and "cloud-upload" shapes from [Lucide](https://lucide.dev) (ISC License,
[notice](docs/licenses/lucide.txt)).
