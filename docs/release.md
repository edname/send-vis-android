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
4. Build, sign and upload the APK to GitHub Releases ([below](#publishing-on-github)).
5. First release only: submit the F-Droid merge request (below). Later releases: the F-Droid bot picks up the new tag
   (`UpdateCheckMode: Tags`, `AutoUpdateMode: Version`) and builds it; it publishes our APK once its build matches.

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

## Signing

Decision: **our own release key, reproducible build.** The same signed APK is published on GitHub Releases and by
F-Droid, so users can switch between the two without reinstalling.

- Key: RSA 4096, alias `sendvis`, certificate `CN=SendVis`, valid until 2056.
  Certificate SHA-256: `6888fdfef730b2bf0b0e7f4ca135d72af8956e3326c2e2018a3a4e9062951c1c`
  (also `AllowedAPKSigningKeys` in the F-Droid metadata; users can compare it with
  `apksigner verify --print-certs sendvis-X.Y.Z.apk`).
- The keystore and its passwords live **outside the repository** in a properties file (format in
  `scripts/release.sh`). Keep an offline backup: if the key is lost, no update can ever be installed over existing
  copies. Never commit it — `.gitignore` blocks `*.jks`, `*.keystore`, `*-release.properties`, `signing.properties` and `dist/`.
- `scripts/release.sh` builds the unsigned release APK exactly as F-Droid does, checks alignment, signs a copy with
  `apksigner` (v2/v3 signature, as `minSdk` is 26) and writes `dist/sendvis-X.Y.Z.apk` plus `.sha256`.

## Publishing on GitHub

1. Release checklist steps 1–3 (version, changelog, commit, tag pushed).
2. `SENDVIS_SIGNING=<path to the signing properties file> scripts/release.sh` (needs a clean working tree).
3. On GitHub: **Releases → Draft a new release**, choose tag `vX.Y.Z`, title `SendVis X.Y.Z`, paste the changelog,
   attach `dist/sendvis-X.Y.Z.apk` (exact name — F-Droid's `Binaries:` URL and the in-app update check rely on it)
   and `sendvis-X.Y.Z.apk.sha256`, **Publish release**.
4. Installed copies that did not come from F-Droid see "SendVis X.Y.Z is available" on next start
   ([architecture.md](architecture.md#update-check)).

## First submission to F-Droid

1. Tag `v0.1.0` and push it (release checklist above).
2. Check locally with the F-Droid tools (recommended):
   ```bash
   git clone https://gitlab.com/fdroid/fdroiddata.git && cd fdroiddata
   cp <path-to-this-repo>/docs/fdroiddata/metadata/io.github.edname.sendvis.yml metadata/
   fdroid readmeta && fdroid lint io.github.edname.sendvis && fdroid rewritemeta io.github.edname.sendvis
   fdroid build -v -l --no-tarball io.github.edname.sendvis   # needs fdroidserver + Android SDK
   ```
   With fdroidserver from PyPI, `config.yml` needs `sdk_path`, `java_paths` (JDK 21) and `gradle:` pointing to a
   Gradle 9.9.4 binary: the PyPI package lacks `gradlew-fdroid`, and the scanner deletes `gradle-wrapper.jar`.
   Success ends with "compared built binary to supplied reference binary successfully".
3. Fork https://gitlab.com/fdroid/fdroiddata, create branch `io.github.edname.sendvis`, commit "New app: SendVis" adding
   `metadata/io.github.edname.sendvis.yml` (copy of
   [`fdroiddata/metadata/io.github.edname.sendvis.yml`](fdroiddata/metadata/io.github.edname.sendvis.yml); it is kept
   in the exact `fdroid rewritemeta` format, so no comments in it). `Binaries` + `AllowedAPKSigningKeys` make F-Droid
   build from source and ship the upstream-signed APK when they match byte for byte (same signature as GitHub).
4. Open the merge request with the "App inclusion" template and tick its checklist. In the description mention: client
   for the public timvisee/send server (MPL-2.0), the operator's consent (timvisee/send#247), configurable server,
   unit tests, reproducibility check.
5. The MR pipeline (`fdroid lint`, `fdroid build`) must pass; answer the reviewers. After the merge the app appears in
   the catalogue within a few days.

Notes from the fdroiddata MR template (checked 2026-12-17): `commit` must be the full hash (not a tag), `AuthorName`
is required, avoid wide categories (only "File Transfer"), title "New app: SendVis", and the inclusion policy asks
for **at least 6 months of public, active maintenance** unless an exception is declared. The repository went public on
2026-12-17. The operator's consent goes into the MR as the link to timvisee/send#247. The policy's exceptions:
"proven to have some users", the author maintains other F-Droid apps, or the app is for a single event.

**IzzyOnDroid** (requests at https://codeberg.org/IzzyOnDroid/repodata/issues) is not an option: its inclusion policy
rejects apps whose code was written by generative AI, and the request form asks for the level of AI assistance.
SendVis's code was written mostly with Claude (see the commit trailers), so it would not qualify. The F-Droid
Inclusion Policy has no such rule (checked 2026-12-17).

## Known risks

- **Recent toolchain**: compileSdk 37.2, AGP 9.5.3, Gradle 9.9.4, Kotlin 2.5.0 (OkHttp 5.5 and Compose BOM 2026.12
  need compileSdk ≥ 37.1). If F-Droid's build server lacks them, downgrade the dependencies or wait.
- **Name**: "Firefox Send" is a Mozilla trademark, so the app is called SendVis and its description says it is not
  affiliated with Mozilla or with the operator of send.vis.ee. Tim Visée, who runs send.vis.ee, agreed to the name
  and the default server in [timvisee/send#247](https://github.com/timvisee/send/issues/247) (2026-12-17).
- **Server availability**: send.vis.ee runs on a limited budget; if it closes, users need their own server (the
  server setting already allows that).
- No Send v3 client exists in the F-Droid catalogue (index-v2, 2026-12-17), so there is no duplicate.
