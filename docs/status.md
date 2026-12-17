# Status

Updated 2026-12-17. Version **0.1.2** (`versionCode` 3); published on [GitHub Releases](https://github.com/edname/send-vis-android/releases/tag/v0.1.2) (`v0.1.0` is only a tag).

## Decisions

| Topic | Decision |
|---|---|
| Name / ID | **SendVis**, `applicationId` `io.github.edname.sendvis` (never change) |
| License | GPL-3.0-only |
| Server | Default `https://send.vis.ee` (public timvisee/send instance), configurable to any Send v3 server |
| Scope | Thin upload client; the server and its web page do everything else |
| Distribution | GitHub Releases (APK signed with our key) and the official F-Droid repository, reproducible: F-Droid publishes the same signed APK |
| Signing | Own release key kept outside the repo (certificate SHA-256 in [release.md](release.md#signing)); must be backed up |
| Updates | GitHub installs: the app checks GitHub Releases and offers the APK via the browser; F-Droid installs: F-Droid updates |
| Source | https://github.com/edname/send-vis-android, branch `main` |
| Reachability | Main actions in the middle of the screen (tall collapsing header, like One UI); settings stay in the top bar |
| Name | "SendVis", with send.vis.ee as the default server: agreed by the operator (Tim Visée) in https://github.com/timvisee/send/issues/247 on 2026-12-17. He noted the service runs on a limited budget and could close if usage grows a lot (no such plans now) |
| Icon | Filled blue-gradient cloud with a white arrow on white (Lucide shapes); outline version for themed icons |
| Look | Material 3, one fixed blue palette; light theme and a true-black OLED dark theme (grey cards, dimmed buttons, inverted QR code), following the system setting |
| Language | Everything in the repository is English, including the app UI (no translations) |
| Protocol reference | timvisee/send (MPL-2.0); ideas from ffsend |

## Current state

- Upload works end to end: share from a gallery or pick in the app → encrypted upload → link, copy/share/QR,
  history with delete. Files downloaded in a browser match the originals byte for byte ([testing.md](testing.md)).
- Protocol researched and cross-checked with the server source ([protocol.md](protocol.md)).
- Code structure: [architecture.md](architecture.md).
- Release build is reproducible locally; F-Droid metadata draft and submission steps are ready ([release.md](release.md)).
- Checks: unit tests pass, lint 0 errors (1 intentional warning: `targetSdk = 36`).

## Next steps

1. Open the fdroiddata merge request once the 6-month rule is met (public since 2026-12-17, so about 2027-06) or the app has users. Everything is ready: `fdroid lint` and a local `fdroid build` with the reproducibility check pass ([release.md](release.md#first-submission-to-f-droid)). Meanwhile, releases go out on GitHub.
2. Test with large files (hundreds of MB) on a real phone; gallery sharing on a real phone already works (v0.1.1).

## Backlog

- Foreground service with a notification, so long uploads survive leaving the app (today the screen is kept on and the
  upload stops if the app is closed).
- Password-protected links (`/api/password`, PBKDF2 — see [protocol.md](protocol.md#sources-licenses-and-other-implementations)).
- Change the download limit after uploading (`/api/params`).
- Show remaining downloads / time in the history from `/api/info` (today only used to drop gone entries).
- Open Send links in the app and download with decryption (`/api/metadata`, `/api/download`).
- Choose another public server from the `timvisee/send-instances` list in the settings.
- More store screenshots (now: start and result screens in light and dark).
- Check the inverted QR code with several real scanner apps.
- `targetSdk` 37 once tested.
