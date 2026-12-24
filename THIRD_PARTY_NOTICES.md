# Third-party notices & attributions

NewTube bundles or depends on third-party software and data. This file collects
the required attributions and license notices. NewTube itself is MIT-licensed
(see [`LICENSE`](LICENSE)).

## Community data services

NewTube can query the following community services. Their **data** is licensed
separately from their code, and NewTube uses it under those terms:

- **SponsorBlock** — sponsor-segment data © SponsorBlock and its contributors,
  licensed under **CC BY-NC-SA 4.0**
  (https://creativecommons.org/licenses/by-nc-sa/4.0/).
  API: https://sponsor.ajay.app · Project: https://github.com/ajayyy/SponsorBlock
  NewTube uses this data unmodified to skip segments; it does not redistribute
  the database. NewTube is a non-commercial, free, open-source project.
- **DeArrow** — title/thumbnail branding data © DeArrow and its contributors,
  licensed under **CC BY-NC-SA 4.0**.
  API: https://sponsor.ajay.app/api/branding · Project: https://dearrow.ajay.app
  Used unmodified and non-commercially.
- **Return YouTube Dislike** — dislike-count data via
  https://returnyoutubedislikeapi.com (https://returnyoutubedislike.com).
  Used read-only, per the project's public API.

> These services are operated by their respective projects and are **not**
> affiliated with NewTube. NewTube's non-commercial status is a condition of
> using the SponsorBlock/DeArrow data (the NC term); do not add advertising,
> paid tiers, or other commercial monetization without re-evaluating these
> licenses.

## Bundled / vendored code

- **Yandex VOT client** (`common/src/main/java/com/liskovsoft/smartyoutubetv2/common/vot/`,
  phone integration under `smarttubetv/src/stmobile/java/com/newtube/mobile/vot/`) —
  protocol reference and adaptation from the MIT-licensed SmartTube VOT integration
  (mikhkz/SmartTube-Russian-VoiceOver-and-Comments), voice-over-translation
  (© sodapng, ilyhalight, **MIT**) and vot.js (FOSWLY, **MIT**). Uses the unofficial
  Yandex browser video-translation API; not affiliated with or endorsed by Yandex.
- **DoubleTapPlayerView** (`doubletapplayerview-media3/`) — © Vincent Kammerer,
  **MIT** (https://github.com/vkay94/DoubleTapPlayerView). NewTube vendors a
  media3-rebased fork. See [`doubletapplayerview-media3/LICENSE`](doubletapplayerview-media3/LICENSE).
- **Slidr / SlidableActivity** (`slidableactivity/`) — © r0adkll, **Apache-2.0**.
  See [`slidableactivity/LICENSE.md`](slidableactivity/LICENSE.md).
- **filepicker-lib** (`filepicker-lib/`) — **Apache-2.0**.
  See [`filepicker-lib/LICENSE`](filepicker-lib/LICENSE).

## Fonts (SIL Open Font License 1.1)

The optional UI fonts selectable in Settings > General > Font are bundled from the
sibling yLight project under the **SIL Open Font License 1.1**:

- **Play** — © 2011 Jonas Hecksher, Playtypes, e-types AS. Full license:
  [`licenses/OFL-Play.txt`](licenses/OFL-Play.txt).
- **PT Sans Narrow** — © 2010 ParaType Ltd. Full license:
  [`licenses/OFL-PT-Sans-Narrow.txt`](licenses/OFL-PT-Sans-Narrow.txt).

## Submodules

- **MediaServiceCore** and **SharedModules** — © yuliskov, **MIT** (same license
  as SmartTube). NewTube uses its own forks of these repositories. SharedModules
  bundles **Apache Commons IO** (**Apache-2.0**); its notice is preserved inside
  that directory.

## Upstream

NewTube is an independent, unofficial fork of **SmartTube** (© yuliskov, MIT —
https://github.com/yuliskov/SmartTube). Not affiliated with or endorsed by
SmartTube's developer, Google, or YouTube. "YouTube" and "Android" are
trademarks of Google LLC.
