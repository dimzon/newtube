# Yandex VOT voice translation (phone port)

Ported from the MIT-licensed [Gannibal13/SmartTube-VOT](https://github.com/Gannibal13/SmartTube-VOT)
(mikhkz TV fork of the Yandex VOT integration) to NewTube's phone-only `stmobile` flavour and
Media3 1.10.1 stack in seven sprints (2026-12-24):

| Sprint | Commit | Scope |
|---|---|---|
| 1 | `4f87d2b9` | protocol client in `common/.../common/vot/` |
| 2 | `f5451296` | `VotData` prefs, `VotAudioTrackHelper`, `TranslationAudioPlayer`, `VotGainAudioProcessor` |
| 3 | `3a20da1b` | phone player integration: controller, overlay button, mix sheet, token dialog, settings |
| 4 | `1c57f739` | streaming original-audio source for `AUDIO_REQUESTED` (`sabr-media3` + `VotSabrAudioSource`) |
| 5 | `434df57b` | comment translation in `CommentsPanel` + settings row |
| 6 | `ba11531b` | live fixes from device verification, tests, docs |
| 7 | latest | in-app Yandex OAuth sign-in + account check (reverse-engineered from VTube) |

## What the user gets

- **Overlay translate button** (`action_voice_translate`, right of CC): off → pending (real ETA
  from Yandex, or "uploading original audio") → active (green); long-press opens the mix sheet.
  A gear-sheet row mirrors the same state.
- **Auto-translate** foreign-language videos when enabled (off by default). The controller decides
  from the active audio track's language metadata; videos whose original audio is Russian are
  skipped with a message.
- **Prefer YouTube Russian dub**: when the video has a Russian auto-dub track it is played
  instead of Yandex; the previous track is restored when leaving the mode.
- **Separate Media3 translation player** kept in sync with the main player: play/pause, seek,
  speed, position drift correction (threshold 800 ms, checked every 250 ms).
- **Mix controls** (long-press translate, or Settings → Playback → Voice translation): original
  volume 0–100% (default 5%), translation volume 0–150% (default 100%), adaptive ducking (lower
  the original only while translated speech is heard, 850 ms speech hold, 50 ms tick), plus
  auto-translate, prefer-dub, live voices and the OAuth token row.
- **Yandex OAuth token dialog**: optional token (stored on device only); "Live voices" is only
  sent with a token and falls back to the standard voice when the API refuses. The "Sign in with
  Yandex" button uses the theme's accent fill and contrast-safe on-accent ink
  (`newtubeColorAccent` / `newtubeColorOnAccent`), so it follows the HSV accent setting. The dialog opens
  the in-app **Yandex sign-in** WebView (or lets the user paste a token from another VOT client);
  the token is verified against `login.yandex.ru/info` for the account name.
- **Yandex ID entry on the You tab**: a separate row under the Google account header ("Voice
  translation (Yandex)" with "Sign in with Yandex" / "Signed in as …" / token preview); a tap
  starts the in-app Yandex sign-in directly when disconnected, or opens the token dialog when
  connected. Turning "Live voices" on in Settings without a token immediately opens the same
  token dialog instead of only referring to the row below.
- **Comment translation**: foreign-language comments in the phone comments panel are translated
  to Russian in the background (Google Translate, cached, 3 worker threads; toggle in the same
  settings page, on by default). Translated rows are plain text (original comment spans do not
  apply to translated offsets).
- **Streaming original audio upload**: for `AUDIO_REQUESTED` the original YouTube audio is read
  straight from the video metadata (SABR VOD audio track when eligible, else the best direct
  audio-only adaptive URL) and PUT in 5 MiB chunks to `/video-translation/audio`; nothing is
  written to disk. If the source or upload fails the client sends `fail-audio-js` + the empty
  audio file and lets Yandex serve the translation itself.

## Code map

| File | Role |
|---|---|
| `common/.../common/vot/VotClient.java` | Rx stream (`observeTranslation`) with session creation, translate polls, lively→standard fallback, `AUDIO_REQUESTED` upload/fallback, error taxonomy |
| `common/.../common/vot/VotHttp.java` | OkHttp transport derived from the shared streaming client; per-call timeouts; JSON/PROTOBUF content types |
| `common/.../common/vot/VotProtobuf.java` | hand-written protobuf encoder/decoder for the four VOT messages |
| `common/.../common/vot/VotHeaders.java`, `VotSignature.java`, `VotConfig.java`, `VotSession.java` | HMAC signatures, Sec-Vtrans headers, UA/component constants |
| `common/.../common/vot/VotAudioChunks.java` | chunked upload pump |
| `common/.../common/vot/VotAudioTrackHelper.java` | original/dub/DRC track classification for the main player |
| `common/.../common/vot/VotProgress.java`, `VotErrorKind.java`, `VotException.java` | event model (`waiting`/`ready`/`failed`) + typed errors |
| `common/.../common/vot/CommentTranslator.java` | bilingual detection, batched Google Translate requests, chunking, LRU cache, `withTranslatedMessage` |
| `common/.../common/vot/VotOauthService.java` | Yandex OAuth URL + callback token/error parsing + Yandex-host allowlist (mirrors VTube's `VotOauthService`) |
| `common/.../common/vot/VotAccountService.java` | `login.yandex.ru/info` profile/401 check for a token |
| `common/.../common/prefs/VotData.java` | `vot_data` prefs (`SharedPreferencesBase`, token + cached account id/name) |
| `smarttubetv/src/stmobile/.../vot/VotYandexLoginActivity.java` | in-app WebView Yandex ID sign-in (`oauth.yandex.ru/authorize`, callback interception) |
| `docs/mobile-port/VOT.md` | this document |
| `sabr-media3/.../SabrAudioDownload.java` | independent SABR VOD audio pump exposed as an `InputStream` (shared `SabrProtocol` framing, skips repeated init segments, ends at `end_segment_number`/duration) |
| `smarttubetv/src/stmobile/.../vot/VoiceTranslateController.java` | `BasePlayerController`: button state, auto-start, timers, sync, adaptive ducking, error → localized message |
| `smarttubetv/src/stmobile/.../vot/VotSabrAudioSource.java` | `VotClient.AudioSource`: format info → SABR / direct adaptive audio InputStream |
| `smarttubetv/src/stmobile/.../vot/TranslationAudioPlayer.java` | secondary Media3 `ExoPlayer` with its own gain processor |
| `smarttubetv/src/stmobile/.../vot/VotGainAudioProcessor.java` | PCM `AudioProcessor` applying volume + speech-RMS meter |
| `smarttubetv/src/stmobile/.../vot/VotMixSheet.java`, `VotTokenDialog.java` | phone bottom sheet and token dialog |
| `smarttubetv/src/stmobile/.../ui/playback/CommentsPanel.java`, `CommentsAdapter.java` | async per-entry comment translation, generation/released guards, row rebind |
| `smarttubetv/src/stmobile/.../ui/settings/PlayerPages.java` | Settings → Playback → Voice translation page |
| `Media3PlayerController.setVoiceOverMix(enabled, multiplier)` | ducking hook on the main player (separate multiplier, restored to 1.0) |

## Protocol behaviour worth knowing

- Every `translate` call is signed with the current session (`Sec-Vtrans-Sk/Token`) and starts
  with `session/create` when needed. Anonymous sessions work for standard translation.
- **Lively voices require a token.** Without a token the request is sent with `lively=false`; if
  `lively=true` fails (generic server failure, unavailable live voice, rate limit, session
  required) the client retries once with the standard voice. Auth/token refusals are terminal.
- `STATUS_AUDIO_REQUESTED` is handled once per run: the audio is streamed/uploaded, then the
  client polls again until ready. `fail-audio-js` must answer `{"status":1}`; anything else
  surfaces as a protocol error with the body in the debug log.
- VOT log lines go through `VotLog` to `NetPath` as `vot [D/W] ...` and `vot duck active=1/0`
  so a debug build's logcat shows the whole state machine.
- No Yandex hosts were added to the Fake-SNI list: they keep real SNI and fail gracefully.

## Getting the OAuth token (reverse-engineered from VTube)

No public source of VTube was found (search results were APK mirrors only), so the installed
`ru.videos.vtube` 32.80.264 APK was pulled read-only from `192.168.1.22:5555` and decompiled
with JADX. Its `common/vot/VotOauthService.java`, `VotAccountService.java`,
`YandexAccountSettingsPresenter.java` and `tv/ui/webbrowser/WebBrowserFragment.java` show the
exact flow, now mirrored in NewTube:

1. `VotOauthService.buildAuthorizeUrl()` opens the same URL as Yandex Auth SDK 3.x:
   `https://oauth.yandex.ru/authorize?response_type=token&client_id=b5c2bbbcfe6747b5873a93caf436f820&redirect_uri=<encoded https://yxb5c2bbbcfe6747b5873a93caf436f820.oauth.yandex.ru/auth/finish?platform=android>&state=<uuid>&force_confirm=true&origin=yandex_auth_sdk_android_v3`
   in a WebView with a mobile Chrome UA (JS/DOM storage, third-party cookies and Yandex hosts
   allowed inside the page). VTube forced a desktop UA for TV; on the phone a mobile UA gives
   the phone layout of Yandex ID. The client id is VTube's registered Yandex OAuth application;
   implicit flow, no client secret.
2. After the user signs in, Yandex redirects to the Android App Links callback
   `https://yxb5c2...oauth.yandex.ru/auth/finish?platform=android#access_token=…&expires_in=…&state=…`
   (the access token arrives in the fragment; Yandex's server-rendered HTML for that URL is the
   misleading "Авторизация в приложении VTube не удалась / Приложение не установлено" page when
   VTube itself is absent, so the URL must be intercepted before/at load rather than judged by the
   page body). `VotOauthService` also accepts the legacy
   `https://oauth.yandex.ru/verification_code` callback and `yx<client_id>:///auth/finish` custom
   scheme; NewTube checks the exact host/port/path, extracts the token (rejecting malformed or
   external URLs), stores it in `VotData` under `yandex_oauth_token` and closes the WebView.
3. `VotAccountService` calls `https://login.yandex.ru/info?format=json` with
   `Authorization: OAuth <token>`; `200` stores `yandex_account_name`/`yandex_account_id`
   (shown as "Signed in as …" in Settings → Playback → Voice translation and its token dialog),
   `401` clears the token. The token is attached only to lively `translate` requests.
4. Manual token paste remains in the same dialog for tokens obtained elsewhere (e.g. VTube's
   own `vot_settings.xml` on the `.22` test device).

Device notes: on the real phone `13809705AB002114` (Infinix X6855, Android 16) the complete
flow was verified: Settings → Playback → Voice translation → OAuth token → "Войти через Яндекс"
→ Yandex ID "Сервис ещё не верифицирован / Продолжить" → "Войти как Dmitry" → returned to the
Voice translation page with the token stored (`Token: y0__wg…qOCA`). On `192.168.1.24:5555`
only the page load/back flow was exercised (no credentials entered there); `/info` was probed
with the token already present on `.22` (HTTP 200, `id`/`display_name`/`login`/`real_name`).

## Native Yandex apps (reverse-engineered from the phone, 2026-12-24)

Read-only copies of the installed Yandex apps were pulled from `13809705AB002114`
(Infinix X6855, Android 16) and inspected with JADX/DEX string/reference scans:

| App | Version | Base APK | DEX |
|---|---|---|---|
| `ru.yandex.music` | `2026.09.5 #167gpr` (24026501) | 51.2 MB | 6 |
| `ru.yandex.yandexmaps` | `31.1.3` (739706910) | 182.4 MB | 17 |
| `ru.yandex.yandexnavi` | `30.7.3` (739638780) | 186.8 MB | 16 |

All three bundle **Yandex Passport SDK** (`com.yandex.passport.*`, Music build
`PassportSDK/7.54.1.754014992`): `PassportProcessGlobalComponent`, `AuthSdkActivity` /
`AuthSdkSlothActivity` / `AuthSdkSlothComposeActivity` (login UI), `Sloth` WebView login,
`LoginRouterActivity`, `com.yandex.passport.internal.core.sync.SyncProvider`, account
authenticator and SSO actions (`com.yandex.passport.ACTION_LOGIN_RESULT`,
`AUTHORIZATION_CODE`, `RESPONSE_TYPE`). They do not paste a raw token:

- **Native login** is Passport's own phone/QR/social/account flow (Compose UI + native
  crypto; master tokens live in the SDK's encrypted SQLite `tokens/accounts` tables).
- **WebView login** (passport sloth) loads the same `https://oauth.yandex.ru/authorize` and
  `https://passport.yandex.ru/auth` hosts, checks them in `WebViewClient.onPageFinished`,
  and uses the **WebView default mobile UA plus** ` PassportSDK/7.54.1.754014992 <app>/<ver>`.
  JS/DOM storage and third-party cookies are on; file/content access is off.
- Passport's OAuth URL code also contains PKCE fields (`code_challenge`,
  `code_challenge_method`, `code_verifier`, `response_type=code`, `redirect_uri`,
  `grant_type`) for social/bind flows, and deep links for `passport.yandex.ru` hosts.
- Maps/Navi include Yandex Browser engine (`quark` assets) but login still goes through the
  embedded Passport SDK, not the browser's token store.

For NewTube we cannot embed Passport's native login (it needs Yandex app credentials, package
signatures and master-token crypto), so the portable part is the mobile WebView presentation:
default-like mobile UA + viewport, same `oauth.yandex.ru/authorize` redirect chain as VTube.
That is what `VotYandexLoginActivity` now uses.

## Verification

- **Unit tests**: `common` VOT suite (`VotClientTest`, `VotHttpTest`, `VotProtobufTest`,
  `VotAudioChunksTest`, `CommentTranslatorTest`, `VotAudioTrackHelperTest`, `VotOauthServiceTest`
  (6), `VotAccountServiceTest` (3)), `sabr-media3`
  (`SabrAudioDownloadTest`, `SabrProtocolTest`, SABR media3 suite), `smarttubetv`
  `com.newtube.mobile.vot.*` (`VotGainAudioProcessorTest`). Details in the commit messages;
  `python tools/check_translations.py` is green in all nine locales.
- **Device (`192.168.1.24:5555`, X3 / Android 9)**: translation button tap → `/session/create`
  and `/video-translation/translate` → translation player ready → `dumpsys audio` shows two
  started AudioTracks (main + speech) → icon green + toast; pause/play, seek, stop restoring the
  original track and `vot duck active=0`; lively generic failure falls back to standard and
  plays; mix sheet expands; Settings → Playback → Voice translation page and token dialog work;
  comments panel translates English comments to Russian on screen.
- **Live API probes**: `session/create` 200/85 B; standard translation ready MP3 URL; lively
  without token → `SESSION_REQUIRED`; with a Yandex token lively can be refused with a generic
  message and then standard succeeds.
- **`AUDIO_REQUESTED` end-to-end (non-anonymous, OAuth token)**: fresh video `iG9CE55wbtY`
  with `lively=true` + `Authorization: OAuth …` → status 6 `AUDIO_REQUESTED` → SABR audio pump
  streamed the original track as 3 chunks (~15.9 MB total; PUT acks 1, 1, 2) → translate polls
  reported waiting status with ETA 67→47→27 s → status 1 ready lively-voice MP3 → second
  `AudioTrack` (`CONTENT_TYPE_SPEECH`) started and ducking became active ~62 s after the tap.
  The same fresh videos also answered anonymous standard requests with `AUDIO_REQUESTED`; the
  earlier generic-failure spell was a transient/rate-limit-like server answer, and the
  token-authenticated lively request succeeded throughout. In code the `Authorization` header
  is attached only when `lively=true` and a token exists (same as the upstream fork); the
  standard-voice fallback stays anonymous.
- **Not covered**: network-loss tests (airplane mode etc.) were intentionally deferred. Live
  voices need a Yandex OAuth token; without one the standard voice is used.
