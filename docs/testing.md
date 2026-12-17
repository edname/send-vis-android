# Testing

## Automated checks (run before every commit)

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Expected: all tests pass, lint reports 0 errors (the only warning is the intentional `targetSdk = 36`), both APKs
build. Lint report: `app/build/reports/lint-results-debug.html`.

### Unit tests (`app/src/test/java/io/github/edname/sendvis/send/`)

| Test | Checks |
|---|---|
| `SendCryptoTest.rfc8188Example` | ECE against the RFC 8188 §3.1 example ("I am the walrus", rs = 4096) |
| `SendCryptoTest.hkdfVector` | HKDF against RFC 5869 test case 1 |
| `SendCryptoTest.encryptedSizeMatchesSendFormula` | Ciphertext size = Send's `encryptedSize()` |
| `SendCryptoTest.multiRecordRoundTrip` | 3 records encrypt → decrypt, full-size non-final records |
| `SendCryptoTest.metadataRoundTrip` | Metadata encryption and 64-byte auth key |
| `UpdateCheckerTest` | Version comparison, parsing GitHub's latest-release JSON, pre-releases ignored |
| `FormatTest` | Size and ISO date formatting |
| `SendClientLiveTest.upload` | Real upload; skipped unless a server is given (below) |

### Live test against a real server

Uploads a small file, prints the link, owner token and `/api/info`:

```bash
./gradlew testDebugUnitTest --rerun --tests '*SendClientLiveTest*' -Psendvis.liveTest=https://send.vis.ee
```

| Property | Effect |
|---|---|
| `-Psendvis.liveMulti=1` | Two files (146.5 KB + 24 B) → archive with 3 ECE records |
| `-Psendvis.liveExpire=<seconds>` | Expiry (default 300) |
| `-Psendvis.liveDownloads=<n>` | Download limit (default 1) |
| `-Psendvis.liveDelete=1` | Delete afterwards and check that `/api/info` returns 404 |

Open the printed link in a browser: the file name and size must show, and "Download" must end with
"Download complete" (the browser checks every GCM tag while decrypting).

## Manual test on an emulator

Any emulator image with a gallery app works; the AOSP image `system-images;android-29;default;arm64-v8a` has
"Gallery" (`com.android.gallery3d`).

```bash
avdmanager create avd -n sendvis_test -k "system-images;android-29;default;arm64-v8a" -d pixel_4
emulator -avd sendvis_test -no-snapshot-save -no-audio &
adb push photo1.jpg photo2.png /sdcard/Pictures/
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo1.jpg
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo2.png
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Checklist:

1. Gallery → long-press one photo, tap another → Share → **Upload to Send** → upload starts, link + QR appear.
2. Gallery → open one photo → share (SendVis may appear as the quick-share button) → one file uploaded.
3. In the app: **Photos** / **Files** pickers, change expiry and downloads, **Upload**.
4. Result card: Copy, Share (SendVis itself is excluded from the chooser), QR code.
5. History: delete → confirm → the server's `/api/info/<id>` returns 404.
6. Restart the app after a link was downloaded → the entry disappears from the history.

The debug build lets you read the stored links: `adb shell run-as io.github.edname.sendvis cat shared_prefs/sendvis.xml`.

### Verify downloaded bytes in the browser

On the Send download page, run this in the developer console **before** clicking Download, then compare the
printed SHA-256 with `shasum -a 256 <original>`:

```js
const orig = URL.createObjectURL;
URL.createObjectURL = b => { b.arrayBuffer().then(a => crypto.subtle.digest('SHA-256', a)).then(h =>
  console.log(b.size, b.type, [...new Uint8Array(h)].map(x => x.toString(16).padStart(2, '0')).join(''))); return orig(b); };
```

For a multi-file upload the blob is a stored (uncompressed) ZIP; each file's bytes follow its local header.

## Results

| Date | What | Result |
|---|---|---|
| 2026-12-17 | Unit tests, lint, debug + release build | pass, lint 0 errors |
| 2026-12-17 | Live test: 1 file, 2 files, 3 days / 20 downloads + delete, 259 201 s | all as expected (see [protocol.md](protocol.md#checks-on-2026-12-17)) |
| 2026-12-17 | Emulator (Android 10, AOSP Gallery): share 2 photos | browser showed `Send-Archive.zip` with `photo1.jpg` (298.6 KB) and `photo2.png` (592 B); SHA-256 of both matched the originals |
| 2026-12-17 | Emulator: share 1 photo (quick-share button) | SHA-256 of the download matched |
| 2026-12-17 | Emulator: in-app picker, 5-minute expiry, delete from history | upload OK, server returned 404 after delete |
| 2026-12-17 | Emulator: light and OLED dark theme (main screen, result, settings, QR dialog) | all text and button outlines readable in both |
| 2026-12-17 | Inverted QR code (dark theme), decoded from a screenshot with ZXing | correct link after inverting back; plain ZXing without its inverted mode does not read it, hence the "Invert colours" button |
| 2026-12-17 | Emulator: server limits line under Upload, ISO expiry date | "Up to 2.5 GB and 64 files per upload"; "until 2026-12-18 14:47" |
| 2026-12-17 | Emulator: header layout | start: Photos/Files and Upload at about 45–65 % of screen height; result: header collapses, Copy/Share at about 53 % |
| 2026-12-17 | GitHub release v0.1.1 | downloaded APK has the same SHA-256 as the local build (db69da18…d1d2) |
| 2026-12-17 | Emulator: update notice (temporary build 0.0.9) | card "SendVis 0.1.1 is available"; Download opens the APK URL in the browser; Later hides it after restart |
| 2026-12-17 | Real phone, release v0.1.1 from GitHub | installed from the release; sharing photos from the gallery uploads and gives a link |
| 2026-12-17 | Emulator: history refresh on return (0.1.2) | upload removed on the server from another machine while the app was in the background; returning to the app removed it from "Your uploads" without a restart |
| 2026-12-17 | `fdroid lint` (fdroidserver 2.4.6, current fdroiddata) | no findings; `rewritemeta` only drops comments |
| 2026-12-17 | `fdroid build -l io.github.edname.sendvis:3` (local, macOS) | built from tag `v0.1.2`, "compared built binary to supplied reference binary successfully", allowed signer 6888fdfe…1c1c |
| 2026-12-17 | Release reproducibility | identical APK from two clean builds and from another directory (see [release.md](release.md#reproducible-build)) |

Not tested yet: a real phone, files of hundreds of MB, Android 12+ (photo picker).
