# send.vis.ee protocol (Send v3)

Researched on 2026-12-17: read the `https://send.vis.ee/` HTML and its `app.48aedce9.js`, then verified with real
uploads from this project's JVM test (`SendClientLiveTest`) and downloads in a web browser. Afterwards
cross-checked against the server source, https://github.com/timvisee/send.

## The server

- `GET /__version__` → `{"commit":"2866947","source":"https://gitlab.com/timvisee/send/","version":"v3.5.1"}`.
- A Send fork (formerly Mozilla Firefox Send) maintained by **Tim Visée**; send.vis.ee is one of his public instances.
  SendVis is an independent client: the server address is configurable (default `https://send.vis.ee`) and the app
  does not present itself as an official Send app.
- Official CLI client for the same protocol: `ffsend` (https://github.com/timvisee/ffsend, GPL-3.0).
- Page footer: Donate, CLI, DMCA (`send-dmca@vis.ee`), Source.

## Limits and defaults

`GET /config` (the same values are embedded in the HTML as `LIMITS` / `DEFAULTS`):

| Key | Value |
|---|---|
| `MAX_FILE_SIZE` | 2 684 354 560 B (2.5 GiB, plaintext of the whole upload) |
| `MAX_DOWNLOADS` | 20 |
| `MAX_EXPIRE_SECONDS` | 259 200 (3 days) |
| `MAX_FILES_PER_ARCHIVE` | 64 |
| `MAX_ARCHIVES_PER_USER` | 16 (only for logged-in users; accounts are not enabled) |
| `DOWNLOAD_COUNTS` | 1, 2, 3, 5, 10, 20 |
| `EXPIRE_TIMES_SECONDS` | 300, 3600, 86400, 259200 |
| defaults | 1 download, 86 400 s (1 day) |

Verified: an anonymous upload with `timeLimit=259200`, `dlimit=20` is accepted; with `timeLimit=259201` the server
answers `{"error":400}` and closes the socket. No authentication (Firefox Accounts) is used, `bearer` is not sent.

## Encryption (client side only)

1. `secret` — 16 random bytes. It goes into the link fragment `…/download/<id>/#<base64url(secret)>` and never
   reaches the server.
2. Keys derived with HKDF-SHA-256 (empty salt = 32 zero bytes):
   - `metaKey` = HKDF(secret, info `"metadata"`, 16 B) — AES-128-GCM;
   - `authKey` = HKDF(secret, info `"authentication"`, **64 B**) — HMAC-SHA-256 key (WebCrypto derives HMAC keys with
     the hash block length, hence 64 and not 32).
3. **Metadata**: AES-GCM(metaKey, IV = 12 zero bytes) of the JSON
   `{"name","size","type","manifest":{"files":[{"name","size","type"}…]}}`.
   Several files: `name = "Send-Archive.zip"`, `type = "send-archive"`, `size` = the sum, `manifest` lists every
   file's size. The web client drops empty (0 B) files.
4. **Content**: RFC 8188 `aes128gcm` (ECE), `ikm = secret`, random 16 B salt, record size `rs = 65536`:
   - 21 B header: `salt(16) | rs (uint32 BE) | idlen=0`;
   - `key = HKDF(ikm, salt, "Content-Encoding: aes128gcm\0", 16)`,
     `nonceBase = HKDF(ikm, salt, "Content-Encoding: nonce\0", 12)`, nonce = nonceBase XOR record number (last 4 B);
   - each record: 65 519 B of data + delimiter `0x01` (`0x02` in the last record, no padding) + 16 B GCM tag;
   - several files are encrypted as one stream — their bytes simply concatenated; the browser splits them using the
     manifest and offers a ZIP.
   - Ciphertext size: `21 + n + 17 * ceil(n / 65519)`.

Implemented in `send/SendCrypto.kt` (see [architecture.md](architecture.md)); tests in [testing.md](testing.md).

## Upload (WebSocket `wss://<server>/api/ws`)

1. Client → text JSON:
   `{"fileMetadata": b64url(encrypted metadata), "authorization": "send-v1 " + b64url(authKey), "timeLimit": s, "dlimit": n}`
   (`bearer` only for logged-in users).
2. Server → `{"url":"https://send.vis.ee/download/<id>/","ownerToken":"<20 hex>","id":"<16 hex>"}` or
   `{"error":<code>}` and closes.
3. Client → binary messages: the ECE header, then the records (the web client sends them one by one; framing does
   not matter to the server, it concatenates everything).
4. Client → a single-byte `0x00` message = end of file (so never send a 1-byte zero chunk for anything else).
5. Server → `{"ok":true}` (or `{"error":…}`, e.g. when the size limit is exceeded).

Resulting link = `url + "#" + b64url(secret)`.

## Owner API (with `owner_token`)

- `POST /api/delete/<id>` `{"owner_token"}` → 200. Verified.
- `POST /api/info/<id>` `{"owner_token"}` → `{"dlimit","dtotal","ttl"}` (ttl in ms); 404 when gone. Verified.
- `POST /api/params/<id>` `{"owner_token","dlimit"}` — change the download limit (not used by the app yet).
- `POST /api/password/<id>` `{"owner_token","auth"}` — set a password (PBKDF2 of password and URL; not implemented
  in the app yet).

## Download (for reference — the app does not download)

`GET /api/metadata/<id>` and `GET /api/download/<id>` require `Authorization: send-v1 <b64url(HMAC(authKey, nonce))>`;
the server returns the nonce in the `WWW-Authenticate: send-v1 <nonce>` header and rotates it after every request.

## Checks on 2026-12-17

Protocol-level checks with `SendClientLiveTest`; app tests are in [testing.md](testing.md).

| Test | Result |
|---|---|
| `hello.txt` (24 B), 5 min, 1 download | browser showed `hello.txt 24B`, "Download complete" |
| 2 files (146.5 KB + 24 B, 3 ECE records) | browser showed `Send-Archive.zip` with both files, "Download complete" |
| 3 days, 20 downloads + `info` + `delete` | `UploadInfo(20, 0, 259200000)`, deleted, then `info` → 404 |
| `timeLimit=259201` | rejected (`SendException`, error 400) |

## Sources, licenses and other implementations

Primary protocol reference: **https://github.com/timvisee/send** (MPL-2.0; original on GitLab
`gitlab.com/timvisee/send`); the live behaviour of send.vis.ee is verified against it.

Cross-checked with `master` (last push 2026-12-13); send.vis.ee runs `v3.5.1`, commit `2866947`:

| File | Confirms |
|---|---|
| `app/keychain.js` | 16 B secret; HKDF `metadata` (AES-GCM 128), `authentication` (HMAC SHA-256, no length → 64 B); metadata AES-GCM with 12 zero-byte IV; password: PBKDF2-SHA-256, 100 iterations, salt = full link including `#secret`, result is the new HMAC key |
| `app/ece.js` | `NONCE_LENGTH 12`, `TAG_LENGTH 16`, `KEY_LENGTH 16`, `ECE_RECORD_SIZE 64 KiB`, `chunkSize = rs - 17`, `pad()` with 0x01 / 0x02 |
| `app/archive.js` | several files → `Send-Archive.zip`, type `send-archive`, stream = `concatStream` (concatenated bytes) |
| `app/api.js` | `/api/ws`, `fileMetadata` + `authorization: send-v1 …` + `timeLimit` + `dlimit`; waits while `bufferedAmount > 2 × rs`; EOF = `Uint8Array([0])` |
| `app/utils.js` | `encryptedSize = 21 + n + 17 * ceil(n / (rs - 17))` |
| `server/routes/ws.js` | accepts **one** JSON message (`ws.once`); errors `401` (fxa_required), `400` (missing metadata/auth, `timeLimit ≤ 0`, above `max_expire_seconds` or `max_downloads`), `413` (size exceeded), `500`; replies `{url, ownerToken, id}`, finally `{ok:true}`; if the socket closes before EOF the upload is discarded |
| `server/config.js` | the built-in defaults differ (7 days, 100 downloads, `EXPIRE_TIMES` 300/3600/86400/604800) — send.vis.ee overrides them via env (3 days, 20, see above). That is why the app reads the limits from `/config` instead of hard-coding them |
| `server/routes/index.js` | `/api/download`, `/api/download/blob`, `/api/exists`, `/api/metadata` (HMAC), `/api/delete`, `/api/password`, `/api/params`, `/api/info` (owner token), `/api/filelist` (FxA only) |
| `docs/encryption.md` | the same scheme in prose |

Other implementations:

- **timvisee/ffsend** (Rust CLI, GPL-3.0) and its library **timvisee/ffsend-api** (MIT) — a complete client for the
  same protocol (upload, download, password, `info`, `delete`, `params`). Good source of ideas.
- **`android/` in timvisee/send** — an old, never released Mozilla-era Android project (WebView wrapper,
  `android.js`); not suitable (not native).
- **avn3r90/ffsend-android** (GitHub, Kotlin + Compose, 0 stars, **no license**) — its code cannot be reused.
- **yldst-dev/send.vis.ee-api** (Go, MIT) — unofficial API client.
- **EETagent/Send** (macOS GUI + share extension, MIT) — the same idea on another platform.
- **timvisee/send-instances** — list of public Send instances; it lists send.vis.ee with 2.5 GiB, 3 days,
  10 downloads (the live `/config` allows 20, so the list is outdated).
- The F-Droid catalogue (index-v2, 2026-12-17) has **no** Send v3 client.

**License note**: SendVis was written independently from the protocol description and live testing; **no code** was
copied from timvisee/send (MPL-2.0) or ffsend (GPL-3.0). Only protocol facts (constants, message order, JSON field
names) and the names `Send-Archive.zip` / `send-archive`, needed for compatibility, were taken from timvisee/send.
If MPL-2.0 files are ever copied, they must stay under MPL-2.0 with their headers (MPL-2.0 can be combined with a
GPL-3.0 project); code from ffsend-api (MIT) must keep its MIT notice.
