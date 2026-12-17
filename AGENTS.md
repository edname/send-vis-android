# AGENTS.md

Guide for AI assistants and contributors. Read this first; it says where everything is and which document owns which
topic. `CLAUDE.md` only includes this file.

## What this is

SendVis: an Android app (Kotlin, Jetpack Compose, single module `app`) that uploads photos and files to a
[Send](https://github.com/timvisee/send) v3 server — default https://send.vis.ee — with client-side encryption, and
returns an expiring link. Distributed via the official F-Droid repository.

## Where things are

```
app/src/main/java/io/github/edname/sendvis/
  send/        protocol: crypto (SendCrypto.kt), server client (SendClient.kt), data types (SendModels.kt)
  data/        settings + history (Store.kt), file/text sources (UriSource.kt)
  ui/          activity + share target, ViewModel (all state/logic), Compose screen, theme, QR, formatting
  update/      GitHub release check (notify only)
app/src/main/res/   strings.xml (all UI text), launcher icon, backup exclusion rules
app/src/test/       SendCryptoTest (offline), SendClientLiveTest (opt-in, real server)
gradle/libs.versions.toml   every dependency/plugin version
scripts/release.sh   build + sign the release APK (key stays outside the repo)
fastlane/metadata/android/en-US/   F-Droid store listing
docs/               documentation (below), icon.svg, fdroiddata/ (F-Droid metadata draft)
```

File-by-file map and flows: [docs/architecture.md](docs/architecture.md).

## Documentation — one topic, one place

| Document | Owns | Update when |
|---|---|---|
| [README.md](README.md) | What the app is, features, build basics | features or build steps change |
| [docs/status.md](docs/status.md) | Decisions, current state, next steps, backlog | after every change |
| [docs/architecture.md](docs/architecture.md) | Code map, flows, state, persistence, dependencies | code structure changes |
| [docs/protocol.md](docs/protocol.md) | Send v3 wire protocol, server limits, sources, licenses | protocol knowledge changes |
| [docs/testing.md](docs/testing.md) | How to test (unit, live, emulator) and test results | tests or results change |
| [docs/release.md](docs/release.md) | Versioning, release checklist, F-Droid, reproducibility | release process changes |

Do not repeat content across documents; link to the owner instead.

## Commands

JDK 17+ in `JAVA_HOME`; Android SDK with platform 37.2 (AGP installs it when licences are accepted).

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease   # must pass before every commit
./gradlew testDebugUnitTest --rerun --tests '*SendClientLiveTest*' -Psendvis.liveTest=https://send.vis.ee
```

## Rules

- **English only** in the whole repository: docs, code comments, commit messages, UI strings, store text.
- **Public repository**: never commit keys, passwords, tokens, keystores, `local.properties`, real upload links or
  personal data. `.gitignore` blocks the usual secret files.
- **F-Droid**: FOSS dependencies only, from `google()` / `mavenCentral()`; no Google Play Services, Firebase, analytics
  or ads. Add new versions to `gradle/libs.versions.toml`.
- **Never change** `applicationId` `io.github.edname.sendvis` or the signing key; never put the key or its passwords
  in the repository.
- **Protocol compatibility**: the browser must be able to open every link. Any change to `send/` needs
  `SendCryptoTest` to pass and a live upload opened in a browser ([testing.md](docs/testing.md)).
- **Do not copy code** from timvisee/send (MPL-2.0) or ffsend (GPL-3.0) without following the license note in
  [protocol.md](docs/protocol.md#sources-licenses-and-other-implementations).
- UI text goes into `res/values/strings.xml` (use plurals for counts), never hard-coded.
- Releases follow [release.md](docs/release.md): bump version, add changelog, tag `vX.Y.Z`.

## Definition of done

1. Build, unit tests and lint pass (command above).
2. Behaviour checked where it matters (live test / emulator, see [testing.md](docs/testing.md)).
3. The owning documents are updated, always including [docs/status.md](docs/status.md).
