# Releases and F-Droid

SendVis is distributed through the **official F-Droid repository** (a merge request to
https://gitlab.com/fdroid/fdroiddata), built by F-Droid from this repository's git tags.

## Versioning

- `versionCode` (integer, +1 every release) and `versionName` (`MAJOR.MINOR.PATCH`) in `app/build.gradle.kts`.
- Every release has a git tag `v<versionName>` (e.g. `v0.1.0`) on the commit that sets those values.
- Every release has a store changelog `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (≤ 500 chars).

## Release checklist

1. `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` passes ([testing.md](testing.md)).
2. Bump `versionCode` / `versionName`; add `changelogs/<versionCode>.txt`; update [status.md](status.md).
3. Commit, then tag and push: `git tag -a vX.Y.Z -m "SendVis X.Y.Z" && git push origin main vX.Y.Z`.
4. First release only: submit the F-Droid merge request (below). Later releases: the F-Droid bot picks up the new tag
   (`UpdateCheckMode: Tags`, `AutoUpdateMode: Version`) — nothing else to do.

## F-Droid inclusion policy

| Requirement | How SendVis meets it |
|---|---|
| FOSS with a clear license | GPL-3.0-only (`LICENSE`) |
| Only FOSS dependencies; no Google Play Services / Firebase / analytics / ads | See [architecture.md](architecture.md#dependencies) |
| Built from source on F-Droid's server | `./gradlew assembleRelease`; only `google()` + `mavenCentral()`; no prebuilt binaries except the standard `gradle-wrapper.jar`; the Gradle distribution is pinned with `distributionSha256Sum` |
| No Google-encrypted dependency metadata blob | `dependenciesInfo { includeInApk = false; includeInBundle = false }` |
| Store listing in the source repo | `fastlane/metadata/android/en-US/`: `title.txt`, `short_description.txt` (≤ 80 chars), `full_description.txt`, `changelogs/`, `images/icon.png` (512×512), `images/phoneScreenshots/` |
| Anti-features | None. `NonFreeNet` does not apply: the server software is free (timvisee/send, MPL-2.0) — stated in the description — and the server address is configurable. No tracking. |

## Reproducible build

Checked on 2026-12-17:

- Two `clean assembleRelease` builds in the same directory → identical APK.
- A build from a copy in another directory differed only in `META-INF/version-control-info.textproto` (AGP embeds the
  git state). Disabled for release with `vcsInfo.include = false`; after that both APKs were identical, including
  `assets/dexopt/baseline.prof`.
- Not checked yet: another OS / JDK (F-Droid builds on Debian with JDK 17/21).

Signing options — decide before the first F-Droid release, because the signing key cannot change later:

1. **F-Droid signs** (simplest): nothing else needed.
2. **Our signature, reproducible**: sign the release APK with our own key (kept outside the repository, backed up,
   never committed — `.gitignore` already blocks `*.jks`, `*.keystore`, `keystore.properties`), attach it to the
   GitHub release as `sendvis-X.Y.Z.apk`, and enable `Binaries:` and `AllowedAPKSigningKeys:` (certificate SHA-256
   from `apksigner verify --print-certs`) in the F-Droid metadata. F-Droid then publishes our APK when its own build
   matches byte for byte, so users can switch between GitHub and F-Droid builds.

## First submission to F-Droid

1. Tag `v0.1.0` and push it (release checklist above).
2. Check locally with the F-Droid tools (recommended):
   ```bash
   git clone https://gitlab.com/fdroid/fdroiddata.git && cd fdroiddata
   cp <path-to-this-repo>/docs/fdroiddata/metadata/io.github.edname.sendvis.yml metadata/
   fdroid readmeta && fdroid lint io.github.edname.sendvis && fdroid rewritemeta io.github.edname.sendvis
   fdroid build -v -l io.github.edname.sendvis   # needs fdroidserver + Android SDK, or the fdroidserver docker image
   ```
3. Fork https://gitlab.com/fdroid/fdroiddata, create branch `io.github.edname.sendvis`, commit "New app: SendVis" adding
   `metadata/io.github.edname.sendvis.yml` (draft:
   [`fdroiddata/metadata/io.github.edname.sendvis.yml`](fdroiddata/metadata/io.github.edname.sendvis.yml)).
4. Open the merge request with the "App inclusion" template and tick its checklist. In the description mention: client
   for the public timvisee/send server (MPL-2.0), configurable server, unit tests, reproducibility check.
5. The MR pipeline (`fdroid lint`, `fdroid build`) must pass; answer the reviewers. After the merge the app appears in
   the catalogue within a few days.

## Known risks

- **Recent toolchain**: compileSdk 37.2, AGP 9.5.3, Gradle 9.9.4, Kotlin 2.5.0 (OkHttp 5.5 and Compose BOM 2026.12
  need compileSdk ≥ 37.1). If F-Droid's build server lacks them, downgrade the dependencies or wait.
- **Name**: "Firefox Send" is a Mozilla trademark, so the app is called SendVis and its description says it is not
  affiliated with Mozilla or with the operator of send.vis.ee. It would be polite to tell Tim Visée (issue on
  `timvisee/send`) before the MR that the client uses his server by default.
- No Send v3 client exists in the F-Droid catalogue (index-v2, 2026-12-17), so there is no duplicate.
