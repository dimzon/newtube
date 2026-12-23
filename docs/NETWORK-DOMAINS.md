# NewTube phone — runtime domains and decoy-SNI audit

Audit of every external host the `stmobile` phone app talks to, how each request leaves
the app (which OkHttp profile / Glide / browser), and how the frontends behave when the
TLS ClientHello carries a decoy SNI instead of the real hostname (the YLight
`FakeSni`/DoH bypass mechanism).

Live TLS probes were run on 2026-12-23 from the dev host (no DPI blocking there); each
host was connected with its real SNI and with random `<label>.google.com` and
`<label>.io` SNI, checking whether the presented certificate matches the real host and
whether an HTTP request with the real `Host` gets an answer.

## 1. Runtime domain map

### OkHttp shared client (`OkHttpManager` → `Profile.SHARED`, Retrofit + direct calls)

| Host | Used for | Covered by YLight FakeSni list? |
|---|---|---|
| `www.youtube.com` | InnerTube (`/youtubei/v1/*`), `/tv`, stats, `/api/jnn/v1/*`, `/o/oauth2/*`, lounge, RSS, oembed, player JS `/s/player/*.js`, `/generate_204` preconnect/probes | yes (`youtube.com`) |
| `m.youtube.com` | `/youtubei/v1/browse` (MWEB-style client) | yes |
| `music.youtube.com` | Music base/referer | yes |
| `youtubei.googleapis.com` | `/youtubei/v1/reel/reel_item_watch` | yes (`googleapis.com`) |
| `clients1.google.com` | Search tags / suggestions (`/complete/search`) | yes (`google.com`) |
| `www.google.com` | Search fallback; BotGuard interpreter `www.google.com/js/th/<hash>.js` | yes (`google.com`) |
| `jnn-pa.googleapis.com` | `PoTokenApi` (WAA Create/GenerateIT; currently not on the default WebView path, but host is reachable through Retrofit code) | yes (`googleapis.com`) |
| `www.googleapis.com` | YouTube Data API v3 `/youtube/v3/channels` (called from `ActionsServiceWrapper.subscribe` → `ChannelGroupServiceImpl.subscribe` → `YouTubeDataServiceInt.getChannelMetadata`); Google Drive backup is dormant on phone | yes (`googleapis.com`) |
| `github.com` | `ConstantsApi` (`github.com/yuliskov/SmartTube/releases/download/latest/constants.json`, fetched lazily for the Data API key); APK downloads (302 to `release-assets.githubusercontent.com`/`objects.githubusercontent.com`); `yt-dlp/ejs` solver scripts as last fallback | yes (`github.com`) |
| `api.github.com` | Update check: `GET /repos/dimzon/newtube/releases/latest` (GitHub REST API, release tag/assets/notes) | yes (`github.com` suffix → random `<rand>.io` decoy) |
| `sponsor.ajay.app` | SponsorBlock `/api/skipSegments`, DeArrow `/api/branding` | **no** (third-party Cloudflare) |
| `api.sponsor.ajay.app` | SponsorBlock alternate server setting | **no** |
| `returnyoutubedislikeapi.com` | Return YouTube Dislike `/votes` (phone setting, default off) | **no** |
| `googlevideo.com` hosts | Media via `CastProxyServer` upstream and media probes (see MEDIA below) | yes (`googlevideo.com`) |

### OkHttp media client (`MediaHttpClient`, `Profile.MEDIA` fresh builder)

| Host | Used for | Notes |
|---|---|---|
| `rr*---sn-*.googlevideo.com`, `manifest.googlevideo.com`, `redirector.googlevideo.com`, etc. | DASH/HLS/progressive media, `https://<host>/generate_204` warm-up | `MediaHttpClient` uses `OkHttpFactory.newBuilder(Profile.MEDIA)`, copies pool/proxy from shared, but sets its own DNS (`MediaAddressPreference` over `Dns.SYSTEM`) and stock TLS — a hook on `Profile.SHARED` does not reach it |
| media host (same) | `MediaPathRouting.Ipv6Probe` uses `Profile.PROBE` with `.proxy(NO_PROXY)` and its own v6-only system `Dns` lambda | hook runs before the caller's `.dns(...)`, which overrides hook DNS |

### OkHttp other profiles / derived clients

| Client | Host | Notes |
|---|---|---|
| `LoungeSenderSession` (`Profile.LOUNGE`, fresh builder) | `www.youtube.com/api/lounge/bc/bind` | cast command + long-poll stream; does not inherit shared TLS/DNS |
| `DownloadManager` (`derive(getStreamingClient())`) | `api.github.com` (`/repos/dimzon/newtube/releases/latest`), then the APK's `browser_download_url` on `github.com` → 302 `release-assets.githubusercontent.com` / `objects.githubusercontent.com` | inherits the built shared client |
| `ErrorFixerController.probeYouTube` (`derive(shared)`) | `www.youtube.com/generate_204` | inherits shared client |
| `DialDiscovery` (`derive(shared)`) | LAN device URLs (`http://<lan-ip>:8008/...`, SSDP multicast) | local network only |
| `CastV2` / `CastProxyServer` | LAN Cast port 8009, local HTTP proxy (`http://<lan-ip>:<port>`), upstream `googlevideo.com` | local traffic has IP literal hosts; decoy-SNI matching by hostname must leave `*.googlevideo.com`/`youtube.com` on, everything else off |

### Glide (HttpURLConnection — NOT OkHttp)

Glide is configured with `HttpGlideUrlLoader.TIMEOUT` and there is no
`glide:okhttp3-integration` dependency. Image requests therefore use
`HttpURLConnection` with system DNS/TLS, not `OkHttpFactory`:

| Host | Used for |
|---|---|
| `i.ytimg.com`, `i9.ytimg.com` | feed thumbnails, hqdefault fallback, storyboards |
| `yt3.ggpht.com`, `yt4.ggpht.com` | channel avatars (`YouTubeHelper` rewrites yt3 → yt4) |
| `yt3.googleusercontent.com`, `lh3.googleusercontent.com` | avatars/comment author images/channel art from API responses |
| `dearrow-thumb.ajay.app` | DeArrow replacement thumbnails (third-party) |

### WebView / browser / system

- Default PoToken generator (`PoTokenWebView`): the WebView loads only local HTML
  (`loadDataWithBaseURL("https://www.youtube.com", ...)`); its network calls are
  `POST https://www.youtube.com/api/jnn/v1/Create` and `/GenerateIT` through
  `OkHttpManager` (shared client). No real WebView page navigation.
- Optional V4 generator (`debug.arc.pot_gen=v4`): homepage GET `https://www.youtube.com`
  (can redirect to `consent.youtube.com`), `/youtubei/v1/att/get`, and interpreter
  download `https://www.google.com/js/th/<hash>.js` — all through `OkHttpManager`
  (shared client). Confirmed the current `/att/get` interpreter URL is on
  `www.google.com`.
- Links / sign-in activation (`youtube.com/qr/activate/<code>`, `youtu.be`, About links)
  open the device browser / Custom Tab, not app HTTP clients. QR links
  (`api.qrserver.com`) are unwrapped by `MobileWebBrowserActivity` before opening, so
  the app never fetches `api.qrserver.com`.
- `flagcdn.com` (`Utils.getCountryFlagUrl`) has no caller. `suggestqueries-clients6.youtube.com`
  and `upload.youtube.com` are constants with no call site.
- DoH definitions live in `DohProviders` (`dns.google`, `dns.cloudflare.com`,
  `doh.cleanbrowsing.org`) and the endpoints themselves work as ordinary DoH with
  real SNI — `https://dns.cloudflare.com/.well-known/dns-query` answered 200 with a
  valid A record on 2026-12-23. They are not wired into the stock path:
  `OkHttpCommons.wrapDnsOverHttps` has no caller and `NetworkHelpers.getDohURLConnection`
  was removed in the phone-only cleanup. **Network settings simplified 2026-12-24:** the
  phone proxy toggle and DNS/IPv4-first picker were removed; only Fake-SNI on/off remains.
  OFF uses stock `Dns.SYSTEM` (Private DNS/VPN/system resolver); ON uses Fake-SNI's
  `DohClient` for bypass hosts with `Dns.SYSTEM` as fallback. For the YLight-style
  decoy-SNI resolver, `DohClient` uses the endpoints in the DoH subsection in §2.
- Google Drive (`oauth2.googleapis.com`, Drive endpoints under `www.googleapis.com`)
  is dormant on phone (local backup only; GDrive worker is not scheduled by default).
- PoToken cloud fallback (`service1.com`, `service2.com`) is placeholder/dormant and
  only used when WebView is unsupported/broken.

## 2. Decoy-SNI behaviour (live TLS probe)

### Google / YouTube

> **Update 2026-12-24 (MTS mobile):** on MTS LTE/5G the DPI on Google edge IPs now
> drops TLS for random `.google.com` / `.io` decoy SNIs (and for the real YouTube SNI)
> while `accounts.google.com` still completes the handshake to every Google frontend IP
> (youtube, ytimg, ggpht, googleapis, googleusercontent, googlevideo). Production
> `FakeSni` therefore uses the fixed `accounts.google.com` decoy for all Google/YouTube
> hosts (GitHub keeps the random `.google.com` decoy; GitHub IPs accept it) and
> `FakeSniHostnameVerifier` accepts a certificate valid for `accounts.google.com` on
> those hosts. The observations below remain the host-network baseline for the audit.

- `www.youtube.com`, `m.youtube.com`, `music.youtube.com`, `youtube.com`, `youtu.be`,
  `yt.be`, `i.ytimg.com`, `i9.ytimg.com`, `clients1.google.com`,
  `suggestqueries-clients6.youtube.com`, `www.google.com`, `gdata.youtube.com`:
  with a random `<label>.google.com` (or `.io`) decoy SNI Google serves the generic
  `*.google.com` certificate (67 SANs). Its SANs include `*.youtube.com`,
  `*.music.youtube.com`, `*.youtube-nocookie.com`, `*.ytimg.com`, `*.gstatic.com`,
  `*.google.com`, `youtu.be`, `yt.be`, `gdata.youtube.com`, so it verifies for the real
  hostname with the stock `OkHostnameVerifier`. HTTP request with the real `Host` header
  answers (204).
- `youtubei.googleapis.com`, `www.googleapis.com`, `jnn-pa.googleapis.com`:
  `<label>.google.com` decoy gets the generic `*.google.com` cert → **not** valid for
  the real host. `<label>.io` decoy gets the `*.googleapis.com` cert → valid for the
  real host. This is the exact reason YLight uses `.io` for `googleapis.com`.
- `yt3.googleusercontent.com`, `lh3.googleusercontent.com`, `yt3.ggpht.com`,
  `yt4.ggpht.com`: `<label>.io` decoy gets the `*.googleusercontent.com` cert
  (154 SANs, includes `*.ggpht.com`, `*.googleusercontent.com`, `ggpht.com`,
  `googleusercontent.com`) → valid for all four hosts directly.
  `<label>.google.com` gets generic `*.google.com` → not valid for them; YLight sends
  `ggpht.com` under random.google.com and relies on its relaxed verifier for
  `googlevideo.com`/`ggpht.com` (accepts cert matching `www.google.com` or
  `lh3.googleusercontent.com`). Putting `ggpht.com` in the `.io` group instead yields a
  directly valid cert; keep the relaxed verifier for `googlevideo.com`.
- `redirector.googlevideo.com`, `manifest.googlevideo.com`: real SNI serves
  `*.googlevideo.com`; any decoy returns generic `*.google.com` (not valid for real
  host) → YLight's `googlevideo.com` verifier relaxation is still needed for these.
- Typical media edge hosts (probed `rr1---sn-4g5e6nsz.googlevideo.com`,
  `rr5---sn-25glenes.googlevideo.com`): under any SNI (real or decoy) the edge serves
  the 25-SAN `*.c.docs.google.com` certificate whose SANs include `*.googlevideo.com`,
  `*.c.googlevideo.com`, `*.a1.googlevideo.com`, `*.dai.googlevideo.com` → valid for
  the real host even with a decoy. Still keep the `*.googlevideo.com` relaxation because
  `redirector`/`manifest` do not behave this way.
- `upload.youtube.com` (unused): `upload.video.google.com` cert includes
  `upload.youtube.com` under both decoy types; irrelevant.

### GitHub (update + constants)

- `github.com`: any SNI decoy still gets the `github.com` certificate
  (SAN `github.com`, `www.github.com`) — frontend routes by `Host`. `cert_valid_for_real = true`.
- `release-assets.githubusercontent.com` / `objects.githubusercontent.com`: any SNI
  gets GitHub's `*.github.com`, `*.github.io`, `*.githubusercontent.com` certificate —
  valid for the real host.
- Actual release download path: `github.com/.../releases/download/...` → 302 to
  `release-assets.githubusercontent.com`; update flow uses the same redirect hosts.
  Both are covered by `github.com` + `githubusercontent.com` in the YLight list.

### DoH endpoints (for `FakeSniDns` / YLight `DohClient` style)

DoH is fetched over TLS, so under DPI filtering the DoH request itself also needs a
decoy SNI. Behaviour differs by resolver hostname (probed by POSTing a real
`application/dns-message` query for `example.com` and checking the A answer):

| Endpoint | Real SNI | Decoy SNI | Usable with decoy? |
|---|---|---|---|
| `https://cloudflare-dns.com/dns-query` (YLight `DohClient` host, dialled via `1.1.1.1` / `1.0.0.1` / `104.16.248.249` …) | 200 + A | 200 + A; certificate `cloudflare-dns.com` (SAN `cloudflare-dns.com`, `*.cloudflare-dns.com`, `one.one.one.one`) served even for `<rand>.io` / `<rand>.google.com`, valid for the real resolver name | **yes** — verified against `1.1.1.1` with random decoy |
| `https://dns.google/dns-query` (dialled via `8.8.8.8` / `8.8.4.4`) | 200 + A | 200 + A; certificate `dns.google` (SAN `dns.google`, `dns.google.com`, `*.dns.google.com`, `8888.google`) served for random decoy, valid for the real name | **yes** |
| `https://dns.cloudflare.com/.well-known/dns-query` (NewTube `DohProviders.buildCloudflarePost`) | 200 + A, certificate `dns.cloudflare.com` | handshake failure (`SSLV3_ALERT_HANDSHAKE_FAILURE`) | **no** — Cloudflare rejects unknown SNI on this hostname; usable only with real SNI (non-tricks mode) |

So the earlier probe row was about decoy SNI only: `dns.cloudflare.com` does work as a
DoH endpoint (real SNI), but a tricks-mode resolver must use `cloudflare-dns.com`
(YLight's host, which accepts arbitrary SNI and serves the `cloudflare-dns.com` cert)
and `dns.google` instead.

### Third-party (do NOT spoof SNI; decoy breaks the handshake)

| Host | Result with random `.google.com` / `.io` SNI |
|---|---|
| `sponsor.ajay.app` | TLS handshake failure (`SSLV3_ALERT_HANDSHAKE_FAILURE`) |
| `dearrow-thumb.ajay.app` | TLS handshake failure |
| `returnyoutubedislikeapi.com` | TLS handshake failure |
| `flagcdn.com` | TLS handshake failure |
| `api.sponsor.ajay.app` | timeout with `.google.com`, self-signed cert with `.io` |
| `api.qrserver.com` | serves `api.qrserver.com` cert even under `.io` decoy (Host routing), but app never fetches it |

Conclusion: the decoy mechanism only works for Google's and GitHub's frontends (plus
the DoH anycast hosts above, which verify against their own real names).
Third-party hosts must keep their real SNI (and real DNS); if they are blocked in a
given network, only proxy/VPN helps them — do not add them to `BYPASS_HOSTS`/`SPOOFED`.
They are auxiliary features only: if unreachable they must degrade silently, never fail
playback or crash.

### Failure containment for auxiliary hosts (existing NewTube paths)

- `RetrofitHelper.getResponse` rethrows non-`ConnectException` `IOException` (including
  `SSLHandshakeException`/timeout) as `IllegalStateException`, so every auxiliary caller
  must consume the Rx error (or try/catch). Current call sites all do:
  - SponsorBlock (`sponsor.ajay.app`, `api.sponsor.ajay.app`): `SponsorBlockController`
    subscribes with an error handler that only logs `"It's ok. Nothing to block..."`.
  - DeArrow branding (`sponsor.ajay.app/api/branding`): `DeArrowProcessor` consumes the
    error and logs `"DeArrow cannot process the video"`; batch fetch stops, cards stay
    with the original titles/thumbnails.
  - Return YouTube Dislike (`returnyoutubedislikeapi.com`): `SuggestionsController`
    consumes the error and logs `"Dislike not working..."`.
  - DeArrow/Bing thumbnails (`dearrow-thumb.ajay.app`) are ordinary Glide URLs — a
    failed load does not throw in the app.
  - `flagcdn.com` has no caller.
  - DoH: `FakeSniDns` must catch resolver failures and fall back to the system resolver
    (as YLight does); `dns.cloudflare.com`/`cloudflare-dns.com`/`dns.google` errors are
    retried/across resolvers and end in `Dns.SYSTEM`.
- Keep these hosts out of `BYPASS_HOSTS`/`SPOOFED` so tricks mode does not itself cause
  handshake failures for them; real SNI is used and whatever the network allows works.
  Any new auxiliary network call should follow the same rule: catch/consume errors and
  treat a missing result as "feature absent".

## 3. Implementation status (2026-12-23)

The Fake-SNI transport is implemented and **on by default** (`fake_sni_enabled` in
`GlobalPreferences`, absent key = true; Settings → Playback → Advanced → Network →
“SNI bypass (Fake SNI)”, restart required). **It is the only network mode.** The old
app-level Web Proxy and DNS/IPv4-first settings were removed on 2026-12-24; with the
toggle off `OkHttpCommons.setupBuilder` leaves stock OkHttp (`Dns.SYSTEM`, system VPN /
Private DNS / dual-stack, no proxy override). When on, it wraps `Dns.SYSTEM` with
`FakeSniDns` (DoH first for bypass hosts, system fallback).

- Core (`SharedModules/sharedutils/.../okhttp/fakesni/`): `FakeSni`, `FakeSniSocketFactory`,
  `FakeSniHostnameVerifier`, `DohClient`, `FakeSniDns`, `FakeSniIntegration`.
  `FakeSni` sends the fixed `accounts.google.com` decoy SNI for Google/YouTube hosts
  (required on MTS mobile, where random SNIs to Google edge IPs are dropped), a
  random `<label>.io` decoy for `github.com` (GitHub serves its own cert), and
  `accounts.google.com` for `githubusercontent.com` asset hosts (only passing SNI on
  MTS for their Fastly IPs; GitHub still serves its own `*.githubusercontent.com`
  cert); other hosts keep real SNI.
  `DohClient` uses `cloudflare-dns.com` via 1.1.1.1/1.0.0.1/104.16.x with decoy
  `<rand>.io`, then `dns.google` via 8.8.8.8/8.8.4.4 with decoy `<rand>.google.com`;
  2 min positive cache, 30 s failure cooldown, fallback to `Dns.SYSTEM`.
- Installed on every client that does not derive from the shared one:
  - `SHARED` (`OkHttpCommons.setupBuilder`): wraps `Dns.SYSTEM`, installs TLS/verifier;
    all derived clients (Retrofit, update download, ErrorFixer probe, DialDiscovery,
    CastProxyServer, streaming) inherit it. With Fake-SNI off no DNS is set at all
    (`Dns.SYSTEM` default, stock system proxy/VPN path).
  - `MEDIA` (`MediaHttpClient.build`): TLS/verifier + `FakeSniDns` as the upstream of
    `MediaAddressPreference` (so DoH happens before IPv4/IPv6 ordering).
  - `PROBE` (`MediaPathRouting.Ipv6Probe`): resolves through FakeSni DNS, then filters v6,
    and installs TLS/verifier.
  - `LOUNGE` (`LoungeSenderSession`): command/stream clients get FakeSni DNS + TLS/verifier.
  - Glide: `OkHttpGlideUrlLoader` registered in `NewTubeGlideModule` routes all
    `GlideUrl` loads (thumbnails, avatars, DeArrow thumbs) through a derived OkHttp
    client (15 s connect/read) instead of `HttpURLConnection`.
  - LAN Cast/DIAL hosts stay untouched.
- Verified 2026-12-24: sharedutils/appupdatechecker2/smarttubetv unit tests, debug and
  release builds. Phone `13809705AB002114` (MTS LTE): `NetPath fake-sni enabled=true
  applied=true`; launch has no update request; manual Check for updates →
  `GET https://api.github.com/repos/dimzon/newtube/releases/latest` 404 (no published
  release yet) via decoy SNI in ~0.8 s; a local mock release JSON showed “Update
  available”, notes from the body and asset size; advanced Network page has only the
  Fake-SNI toggle. TV box `192.168.1.24:5555`: `fake-sni enabled=true applied=true`
  `/browse` 200; with preference `fake_sni_enabled=false` restarted to
  `enabled=false applied=false` and `/browse` still 200 over stock path (restored ON).
- Minor: the phone's subscribe action pulls `github.com/yuliskov/SmartTube/.../constants.json`
  (via `ConstantsService`, to get the YouTube Data API key) and then
  `www.googleapis.com/youtube/v3/channels`; both are covered by the bypass list, but
  this is an unexpected network dependency of the local subscribe path worth
  remembering when testing offline/blocked networks.
