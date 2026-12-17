# Architecture

SendVis is a single-module, single-screen Android app (Kotlin, Jetpack Compose). It is a thin client: it encrypts
files on the phone and streams them to a Send v3 server; the server and the web page do everything else.
The wire protocol itself is described in [protocol.md](protocol.md).

```
 Gallery / file manager ──share intent──▶ MainActivity ──▶ MainViewModel ──▶ SendClient ──WebSocket──▶ Send server
 In-app pickers ─────────────────────────────────┘             │                │
                                                               │                └─ SendCrypto (keys, ECE records)
                                                      Store (settings + history, SharedPreferences)
```

## Code map

All code lives in `app/src/main/java/io/github/edname/sendvis/`.

| File | Responsibility |
|---|---|
| `send/SendCrypto.kt` | Pure-JVM crypto of the Send v3 protocol: `SendCrypto` (HKDF, base64url, sizes), `Keychain` (secret → metadata key, auth key; metadata encryption), `Ece` (RFC 8188 `aes128gcm` records). No Android imports, unit-tested. |
| `send/SendClient.kt` | Server API: `fetchConfig()` (`/config`), `upload()` (WebSocket `/api/ws`, streams encrypted records with back-pressure), `info()`, `delete()`. Blocking; called from `Dispatchers.IO`. |
| `send/SendModels.kt` | Protocol data types: `UploadSource` (what to upload), `UploadResult`, `ServerConfig` (+ fallback values for send.vis.ee), `UploadInfo`, `SendException`. |
| `data/UriSource.kt` | `UploadSource` implementations: `UriSource` (a `content://` URI; reads name/size/type, copies to cache when the size is unknown) and `TextSource` (shared text → `.txt`). |
| `data/Store.kt` | `Store`: settings (server, expiry, download limit, auto-upload) and history in SharedPreferences; `HistoryEntry` (one finished upload, JSON-serialised). |
| `update/UpdateChecker.kt` | Asks GitHub Releases for a newer version (see [Update check](#update-check)); version comparison, F-Droid installer detection. |
| `ui/MainActivity.kt` | Entry point and share target: turns `ACTION_SEND` / `ACTION_SEND_MULTIPLE` (streams or text) into ViewModel calls. |
| `ui/MainViewModel.kt` | All app state and logic: selected files, `Phase` state machine, limits from the server, upload/cancel, history refresh and delete, error messages. |
| `ui/MainScreen.kt` | Compose UI (large collapsing header so the main actions sit mid-screen, in thumb reach; collapsed while a result is shown): file card, expiry/download pickers, progress, result card with QR, history list, QR and settings dialogs, copy/share helpers. |
| `ui/Theme.kt` | Material 3 colour schemes: blue light theme and true-black OLED dark theme; dimmed button/switch colours for dark. No wallpaper colours. |
| `ui/Qr.kt` | `QrCode` composable (ZXing core): black on white in light, inverted in dark; the QR dialog can switch back to black on white. |
| `ui/Format.kt` | `formatSize()` ("2.5 GB") and `formatDateTime()` (ISO "2026-12-17 14:45", phone time zone), the same in every locale. |

Other parts of the repository:

| Path | Content |
|---|---|
| `app/src/main/AndroidManifest.xml` | One activity: launcher + share target (`*/*`), INTERNET permission, backup disabled. |
| `app/src/main/res/values/strings.xml` | All UI text (English only) and plurals. |
| `app/src/main/res/values*/themes.xml`, `colors.xml` | Window theme and start-up background for light and dark (match `ui/Theme.kt`). |
| `app/src/main/res/xml/` | `data_extraction_rules.xml` (Android 12+) and `backup_rules.xml` (older): exclude everything from backups. |
| `app/src/main/res/drawable/`, `mipmap-anydpi/` | Adaptive launcher icon (vector). |
| `app/src/test/…/SendCryptoTest.kt` | Offline crypto tests (RFC vectors, sizes, round trips). |
| `app/src/test/…/SendClientLiveTest.kt` | Optional upload to a real server (see [testing.md](testing.md)). |
| `gradle/libs.versions.toml` | Every dependency and plugin version. |
| `scripts/release.sh` | Builds the release APK and signs it with the key kept outside the repo ([release.md](release.md#signing)). |
| `fastlane/metadata/android/en-US/` | F-Droid store listing: texts, changelogs, icon, screenshots. |
| `docs/` | Documentation (see the table in `AGENTS.md`), `icon.svg` (source of the 512 px store icon), `fdroiddata/` (draft F-Droid metadata). |

## Main flows

**Share from another app**
1. `MainActivity.handleShare()` reads the URIs (or text) from the intent.
2. `MainViewModel.addUris()` resolves them on `Dispatchers.IO` with `UriSource.from()`; empty or unreadable files are
   skipped and reported in a snackbar.
3. If "upload immediately" is on (default), `upload()` starts right away with the saved expiry and download limit.

**Upload** (`MainViewModel.upload()` → `SendClient.upload()`)
1. Checks the file count and total size against `ServerConfig`.
2. `SendClient` creates a `Keychain`, encrypts the metadata, opens the WebSocket, sends the JSON header and receives
   `{url, id, ownerToken}`.
3. Files are read one after another (`SequenceInputStream`, one open file at a time), cut into 65 519-byte chunks,
   encrypted as ECE records and sent; the sender waits while more than 1 MiB is queued in OkHttp.
4. A single `0x00` byte ends the file; the server confirms with `{"ok":true}`.
5. The link (`url#secret`) is stored as a `HistoryEntry`, cached copies are deleted, the screen shows the result.

**History**
- On start, entries past their expiry are dropped. Each time the app comes to the foreground (`onResume`),
  `/api/info` is asked for every entry and those the server no longer has (download limit reached, deleted) are
  removed, so an upload downloaded on another device disappears when you return to the app.
- Delete removes the entry locally and calls `/api/delete` with the owner token.

## State

`Phase` (in `MainViewModel.kt`) drives the screen:

```
Idle ──add files──▶ Preparing ──▶ Idle ──upload──▶ Uploading ──▶ Done
  ▲                                  ▲                 │   └────▶ Failed ──retry──▶ Uploading
  └────────────── new upload / dismiss ────────────────┴── cancel ──▶ Idle
```

Compose state lives in the ViewModel (`mutableStateOf`, `mutableStateListOf`); the UI only reads it and calls
ViewModel functions.

## Persistence and privacy

- SharedPreferences file `sendvis`: `server`, `expire`, `downloads`, `autoUpload`, `checkUpdates`, `skippedVersion`,
  `history` (JSON array, max 50).
- History entries contain the full link with the secret and the owner token, so backups and device transfer are
  disabled (`allowBackup="false"` and the backup rule files).
- Files with unknown size are copied to `cacheDir/shared/` and deleted after a successful upload.
- Network traffic: the configured Send server, and — unless installed from F-Droid or switched off — one request to
  `api.github.com` per app start for the update check. No analytics, no other hosts.

## Update check

- At start, `MainViewModel` calls `UpdateChecker.newerThan(VERSION_NAME)`: `GET
  https://api.github.com/repos/edname/send-vis-android/releases/latest`, ignoring drafts and pre-releases.
- A newer version shows a card: **Download** opens the `sendvis-X.Y.Z.apk` asset in the browser, Android's installer
  then updates the app (same signature required); **What's new** opens the release page; **Later** skips that version.
- The app never installs anything itself and has no install permission.
- Skipped entirely when the installer is an F-Droid client (`org.fdroid.fdroid`, Droid-ify, Neo Store, …); the
  settings then say updates come through F-Droid. Otherwise a settings switch turns it off.

## Threading and errors

- Network and file I/O run on `Dispatchers.IO`; `SendClient` is blocking and polls a cancel flag between records.
- The screen stays on while uploading (`View.keepScreenOn`). There is no foreground service yet, so an upload stops if
  the app is closed (see [status.md](status.md)).
- `SendException.code` 400 → "server refused the settings", 413 → "too large"; other `IOException`s → network error.

## Dependencies

| Library | Why |
|---|---|
| AndroidX Activity Compose, Core KTX, Compose BOM (Material 3, icons-core) | UI |
| OkHttp 5 | WebSocket client (Android has none built in) and HTTP calls |
| ZXing core | QR code generation |
| JUnit 4, org.json (tests only) | Unit tests on the JVM |

All are FOSS — app dependencies Apache-2.0; test-only JUnit (EPL-1.0) and org.json (public domain) — and come from
`google()` or `mavenCentral()`, as F-Droid requires. Versions: `gradle/libs.versions.toml`.

## Icons

- Launcher icon: adaptive icon (`res/mipmap-anydpi/ic_launcher.xml`): white background
  (`drawable/ic_launcher_background.xml`), a filled cloud with a blue diagonal gradient (#2E9BFF → #0052CC) and a
  white upload arrow (`drawable/ic_launcher_foreground.xml`), shapes from Lucide "cloud" / "cloud-upload".
  The themed icon on Android 13+ uses the outline `drawable/ic_launcher_monochrome.xml`.
- Store icon: `docs/icon.svg` (same design) rendered to `fastlane/metadata/android/en-US/images/icon.png`, 512 px
  (macOS: `qlmanage -t -s 512 -o /tmp docs/icon.svg`, or `rsvg-convert -w 512 -h 512`). Keep both in sync.
- Lucide is ISC-licensed; its notice is in `docs/licenses/lucide.txt` and must stay with the icon.
