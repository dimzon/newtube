# NewTube — Claude Code context

NewTube is a **phone-only fork of SmartTube** ("SmartTube for phones"): package
`io.github.dimzon.arc` (brand-neutral so a rename never touches the
package; "arc" = the arch-"n" launcher mark), single product flavor `stmobile`,
touch UI in
`smarttubetv/src/stmobile/`, playback on **androidx.media3 1.10.1** (Cronet media
path). The TV flavors and the vendored ExoPlayer fork were deleted in the
phone-only port; pre-port history lives at the `tv-legacy` tag and the
`upstream/master` remote (that's where the original `LiveDashManifestParser`,
vendored ExoPlayer, and TV UI can still be read with `git show`).

Current state, open backlog, and deep context: **`docs/mobile-port/STATUS.md`**
and **`docs/mobile-port/HANDOFF.md`** (read HANDOFF before touching the player
or network stack). `docs/mobile-port/{ARCHITECTURE,ROADMAP}.md` predate the
phone-only slice — treat as historical. Settings (issue #2) have their own phone
screen in `ui/settings/`: a new setting is a row there (design and per-row audits:
`docs/settings/`), never a row in the TV `*SettingsPresenter`s, which Settings no longer opens. GTM: `docs/gtm/` is the archived July plan (its copy breaks the current rules); the live launch plan lives outside the repo.

## Repos & commit order
- Single repo: `origin` = github.com/dimzon/newtube, branch `main`. One working tree,
  one `git add -A` / `git commit` — normal editing of `MediaServiceCore/` and
  `SharedModules/` works just like `common/` or `smarttubetv/`.
- **No git submodules anymore**: `MediaServiceCore/` and `SharedModules/` are
  ordinary directories inside this repository (`settings.gradle` hard-points to
  `./MediaServiceCore` and `./SharedModules`, never to `../...`). Never re-add them
  as submodules and never run `git submodule` workflows here. `dimzon/MediaServiceCore`
  and `dimzon/SharedModules` on GitHub are legacy standalone repos — do not push
  or merge them into this project.
- Upstream (yuliskov) changes to `MediaServiceCore`/`SharedModules` can be applied
  as ordinary file patches into those directories; the main repo never merges
  upstream (TV code is gone). Several upstream build files are CRLF — keep existing
  line endings.

## Build
```
ANDROID_HOME=<sdk> ./gradlew :smarttubetv:assembleStmobileDebug   # verification builds
ANDROID_HOME=<sdk> ./gradlew :smarttubetv:assembleStmobileRelease # distribution
# -> smarttubetv/build/outputs/renamed_apks/stmobileDebug/NewTube_<ver>.apk
# -> smarttubetv/build/outputs/renamed_apks/stmobileRelease/NewTube_<ver>.apk
```
Single architecture-independent APK: no native libs, no ABI splits, no `-PemulatorAbi` flag
(emulators run the same APK).
Use DEBUG builds for on-device verification — the NetPath per-chunk/cronet/
request logging is debug-gated. Release builds run **R8** (`minifyEnabled true`,
`shrinkResources` still off): JSON/DTO model packages are kept whole by rules
in `smarttubetv/proguard-rules.pro`, and `LiveDashManifestParser` / `Helpers.setField`
reflection targets (Media3 DASH classes), `HapticSwipeRefreshLayout`,
`FilePickerActivity`, `@JavascriptInterface` bridges and the Brotli stream have
explicit keep rules. R8 failures are runtime failures — do not remove rules or
add `-dontobfuscate`; run `:smarttubetv:assembleStmobileRelease` and smoke-test
the APK after touching serialization, reflection or the rules.

## Hard-won rules (violating these has already cost debugging days)
- **R8 / serialization (new code):** every new JSON/DTO model mapped by Gson/Retrofit or the custom JsonPath/RegExp adapters must stay in a package covered by the keep rules in `smarttubetv/proguard-rules.pro` (`...models.**`, `...gen.**`, `...data.**`, `...result.**`, `googlecommon.common.models.**`, or an explicit rule) **and** be annotated: `@Keep` on the class, `@SerializedName("json_name")` on every JSON-mapped field (for the custom adapters: `@JsonPath`/`@RegExp` on fields and a public no-arg constructor). Never rely on unannotated field names alone. Add an explicit keep rule for every new reflective access (`Class.forName`, `getDeclaredField`/`getMethod`, `Helpers.setField/getField`), WebView bridge (`@JavascriptInterface`), or library field read by name, and for any enum with constant-specific `toString()`/reflective use (R8 enum unboxing folded the overridden `toString()` to enum names and broke URL query parsing — see `UrlEncodedQueryStringBase$Separator`). Verify with `:smarttubetv:assembleStmobileRelease` and a device smoke test. Never restore `-dontobfuscate` or blanket `-ignorewarnings`.
- **Backward compatibility / migrations: ASK FIRST — NEVER add on your own.** If you are tempted to add any backward-compatibility path, fallback for "older versions/releases", legacy format/asset reader/writer, or data migration, STOP and explicitly ask the user first. Never add it without discussing it with the user and getting explicit approval, even if it looks harmless or small. Check whether the app has actually been released; while nothing is released, old storage formats and schemas can be changed or dropped freely. Do not invent "old releases" or legacy assets from docs/history.
- **Every OkHttp client starts at `OkHttpFactory`** (`SharedModules/sharedutils/.../okhttp/OkHttpFactory.java`):
  roots via `newBuilder(Profile)` (`SHARED` runs `OkHttpCommons.setupBuilder`; `MEDIA`, `PROBE`,
  `LOUNGE`, `TEST` stay stock-TLS/stock-timeout so their isolation is preserved),
  derivatives via `derive(base)` (copies pool/proxy/TLS/interceptors). Register global
  hooks/interceptors via `addHook`/`addInterceptor`/`addNetworkInterceptor`; never call
  `new OkHttpClient.Builder()` outside the factory or move profile-isolation config onto `SHARED`.
- **logcat dumps contain NUL bytes** — plain grep silently returns nothing;
  ALWAYS `grep -a`.
- **Always pin the adb serial** (`adb -s <serial>`) — an unpinned install once
  replaced the app on the wrong device mid-test.
- Emulator seekbar: reveal controls with a center tap; only SLOW ~800–1200 ms
  `input swipe` drags register as seeks; fast swipes do nothing; sub-300 ms
  swipes on cards register as clicks.
- **Never edit `VIDEO_INFO_TYPE_LIST`** (MediaServiceCore VideoInfoService) —
  upstream churns it constantly, and only the TV path reads it now. The phone's
  `/player` order, signed in and out, comes from `PhoneSourcePlanner`
  (`videoinfo/V2/sources/`; design and evidence: `docs/player-sources/LANES.md`),
  and its switches are static setters called from `MobileMainApplication`.
- The second `/player` call on playable videos is the **deferred WEB
  subtitle-enrichment fetch** (auto-translate lists), fires post-playback —
  it is NOT redundant; do not dedupe it.
- `GOOGLEVIDEO_RANGE_QUERY` (Media3SourceFactory) **stays false** — see
  HANDOFF for the 416/cache-poisoning post-mortem before ever revisiting.
- Edge-to-edge is **already enforced** (targetSdk 37): the
  `windowOptOutEdgeToEdgeEnforcement` attr in `styles_mobile.xml` still works on
  Android ≤15 and is ignored from Android 16 — verified by the `pfl=` window flags
  of one build on API 35 vs API 37 (`dumpsys window windows`, look for
  `EDGE_TO_EDGE_ENFORCED`). So on modern devices `setDecorFitsSystemWindows` /
  `setStatusBarColor` / `setNavigationBarColor` are **no-ops**, and what keeps
  content off the bars is `MobileActivity.installContentInsets()` plus the
  `shouldInsetContentFor*` overrides. A new screen either inherits that or
  applies the insets itself — **an overlay that paints its own scrim must opt
  out** (`MobileAppDialogActivity`), or the dim stops at the status bar.
- Single-slot caches self-evict: two shipped bugs came from a newer write
  evicting the entry the feature depended on (negative format-info cache;
  MediaSource stash cleared by its own open's reset). When adding "remember
  one thing" logic, walk the eviction timeline first.
- **A bottom sheet's surface is a THEME setting, not a `setBackground` call.**
  Material re-applies its own `MaterialShapeDrawable` to `design_bottom_sheet` on
  every layout, so code that paints that frame is silently overwritten (four files
  carried a workaround that never worked). Style `bottomSheetDialogTheme` ->
  `bottomSheetStyle` instead, and keep `elevationOverlayEnabled=false` on the theme
  overlay — the 16dp sheet elevation blends 14.75% white into `colorSurface`, which
  turned #1E1E1E into #3F3F3F.
- **Fake-SNI bypass is ON by default** (`fake_sni_enabled`, Settings → Playback → Advanced →
  Network). It lives in `SharedModules/sharedutils/.../okhttp/fakesni/` (`FakeSni`,
  `FakeSniSocketFactory`, `FakeSniHostnameVerifier`, `DohClient`, `FakeSniDns`,
  `FakeSniIntegration`, `LocalClientHelloProxy`). Only Google/YouTube/GitHub hosts get the
  decoy SNI and DoH; all of
  them use the fixed `accounts.google.com` decoy SNI (allowed by MTS mobile for both the SNI
  and the 16 KB per-connection freeze; Google/YouTube accept the accounts certificate via the
  relaxed verifier, GitHub still verifies its own certificate). DoH runs over HTTP/2 POST
  (`DohBootstrapDns`/`DohSocketFactory`) with Cloudflare + Google + Yandex providers; never
  add auxiliary third-party hosts (SponsorBlock/DeArrow/RYD/`qrserver`/DoH) — they must keep
  real SNI and fail gracefully. Every Fake-SNI OkHttp client (DoH included) also rides the
  process-wide loopback HTTP CONNECT proxy `LocalClientHelloProxy`: it splits the first TLS
  ClientHello record at SNI-end minus 5 bytes into two valid records and sends one TCP urgent
  byte (Vela Mirel `-o1 -r-5+se`), resolving targets IPv4-preferred (`FakeSniDns`; DoH
  bootstrap hosts use `DohBootstrapDns` directly to avoid recursion). That toggle is the app's
  only network mode: OFF means the stock
  Android path (`Dns.SYSTEM`, system VPN/Private DNS, no app-level proxy/DNS/IPv4 overrides).
  Call `FakeSniIntegration.installProxy` + `installTls` (or `apply` for DNS+TLS+proxy) on
  every fresh client not derived from the shared one (`MediaHttpClient` MEDIA,
  `LoungeSenderSession` LOUNGE — `newBuilder(Profile)` alone does not inherit; `MediaPathRouting.Ipv6Probe` PROBE
  is the deliberate IPv6-only diagnostic and keeps `Proxy.NO_PROXY` / `installTls` only) and
  keep Glide on `OkHttpGlideUrlLoader` (its stock
  `HttpURLConnection` path would bypass the transport); verify `fake-sni enabled=...` in
  NetPath after touching startup/profiles.
- **Any googlevideo fetch outside the player must copy the player's two habits**
  (downloads learned both the hard way, 2026-09-11): use `MediaHttpClient` (the
  shared OkHttp client's InnerTube interceptors get a 403), and treat a media 403
  as routine — the first /player client's links are often refused; recover like
  `ErrorFixerController` (`markCurrentPlaybackRouteForbidden` + `applyNoPlaybackFix`
  + re-resolve the same itags), never by retrying the same link.
- **InnerTube must run over HTTP/2** (`protocol=h2` on every `api-http`/`player-http` NetPath
  line). The shared OkHttp client freezes its protocols when first built, so anything that builds
  it early (a `VideoInfoService.instance()` or Retrofit call at startup) used to pin HTTP/1.1
  silently; that cost a day of measurements and a 7 s `/player` stall on LTE (a NAT-dropped idle
  socket; HTTP/2's 10 s ping prevents it). The flag is now set in `MobileMainApplication`'s static
  initializer and a late call logs `prefer-http2=true IGNORED` — check that line after touching
  app startup.
- **Density is the system's, times UI scale** (since 1.10.4, issue #3). Until then
  `MotherActivity.initDpi()` swapped in one process-wide DisplayMetrics with a TV-derived
  density (2.525 on a Pixel 9, not 2.625) and `scaledDensity` equal to it, so the phone's
  font and display size were ignored in some screens and not others. Now nothing touches
  the metrics; UI scale other than 1.0x is a `densityDpi` configuration override
  (`MotherActivity.applyUiScale`). So an activity's `densityDpi`/`density` carry that
  override while `screen*Dp` stay system values: to turn a window's dp into real pixels
  use the application context's `densityDpi` (`VideoViewportCap.windowPixels`).
