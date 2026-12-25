# Building NewTube

Requirements: JDK 17 and Android SDK 37 (the app runs on Android 7 / API 24 and later).
Point `local.properties` at your SDK (`sdk.dir=...`), and clone with submodules:

```bash
git clone --recurse-submodules https://github.com/dimzon/newtube.git
```

`MediaServiceCore` and `SharedModules` are NewTube's forks of SmartTube's modules
(`upstream` = yuliskov/<name>).

```bash
# Debug APK (use this for testing on a device)
./gradlew :smarttubetv:assembleStmobileDebug

# Signed distribution build (needs the private keystore.properties)
./gradlew :smarttubetv:assembleStmobileRelease

# Output (one architecture-independent APK):
#   smarttubetv/build/outputs/renamed_apks/stmobileDebug/NewTube_<version>.apk
#   smarttubetv/build/outputs/renamed_apks/stmobileRelease/NewTube_<version>.apk
```

Install on a connected device, always naming the device:

```bash
adb -s DEVICE_SERIAL install -r smarttubetv/build/outputs/renamed_apks/stmobileDebug/NewTube_<version>.apk
```

No native JS/media libraries are bundled, so there are no per-ABI splits and emulators do not
need a special build flag.

Without the private signing key, debug builds use a separate `.debug` application ID, so
they install next to a release build. Never uninstall a daily-driver install to work
around a signature mismatch: you would lose its data.

Release procedure (tag, CI signing, draft release, site update): see [RELEASE.md](RELEASE.md).

## Where things are

- `smarttubetv/src/stmobile/`: the phone interface (Android Views + Material Components)
  and the Media3 player.
- `common/`: SmartTube's presenters, settings and account plumbing, shared with the phone UI.
- `docs/mobile-port/STATUS.md` and `HANDOFF.md`: current state and the deep context behind
  the player and network stack. Read HANDOFF before touching either.
- `docs/releases/`: what each release shipped and how it was checked.

Translation completeness is checked with `python3 tools/check_translations.py`.

The TV flavors were removed in the phone-only port. The pre-port source is kept at the
`tv-legacy` tag and in the `upstream` remote (yuliskov/SmartTube).
