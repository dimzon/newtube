# Translating NewTube

Translations are maintained directly in this repository. Open a pull request with your changes;
there is no external translation service dependency for this fork.

## What to translate

The project has two parts:

| Part | What it covers | Where it lives | Status |
|:--|:--|:--|:--|
| **App** | Everything built for the phone: the home feed, the player, comments, downloads, casting, sign-in, updates | `smarttubetv/src/stmobile/res/values-*/strings_mobile.xml` | Complete for the retained locales |
| **Settings and shared UI** | Settings screens, player menus and messages inherited from [SmartTube](https://github.com/yuliskov/SmartTube) | `common/src/main/res/values-*/strings.xml` and `smarttubetv/src/stmobile/res/values-*/strings_settings*.xml` | Kept in sync for the retained locales |

Retained locales: `en` (default `values/`), `ru`, `uk`, `be`, `ar`, `es`, `fr`, `zh-rCN`, `zh-rTW`
(the generic `values-zh` files cover Simplified Chinese where present).

## Style

- Match the tone of YouTube's own app in your language. If YouTube calls it "Watch later", use its
  translation of "Watch later". People recognise those words.
- Keep it short. Most strings are buttons, menu items and one-line messages on a phone screen.
- Keep **NewTube**, **SmartTube**, **YouTube**, **SponsorBlock**, **DeArrow** and **Return YouTube
  Dislike** as they are.
- Keep placeholders such as `%1$s`, `%2$d` and `%d` exactly as written. You can move them within the
  sentence, but every placeholder must remain.
- `%%` is a literal percent sign. Keep both characters.
- Use `<plurals>` for counts and fill every required plural category for your language:
  - `ru`, `uk`, `be`: `one`, `few`, `many`, `other`
  - `ar`: `zero`, `one`, `two`, `few`, `many`, `other`
  - `es`, `fr`: `one`, `other`
  - `zh-rCN`, `zh-rTW`: `other`
- Avoid unescaped apostrophes/quotes in Android string text; use `\'` and `\"` as the existing files do.

## Checking translations

Run the repository audit before opening a PR:

```bash
python3 tools/check_translations.py
```

It checks missing strings, missing plurals/categories, and format-specifier mismatches for all
retained locales. You can limit it to one or more locales:

```bash
python3 tools/check_translations.py --locales ru,be --verbose
python3 tools/check_translations.py --locales es --untranslated
```

For Android resource compilation checks:

```bash
./gradlew :smarttubetv:lintStmobileDebug -PtranslationLint
./gradlew :smarttubetv:assembleStmobileDebug
```

## For developers

- Add new user-visible English text to the corresponding base file (`values/strings*.xml`), then add
  translations to the retained locale files.
- Anything the user should not translate (formats such as `0:00`, brand names, glyph paths, URLs)
  gets `translatable="false"`.
- Use `<plurals>` and `getQuantityString` for counts, and one format string with numbered
  placeholders rather than joining pieces of a sentence in code.
- `.github/workflows/translations.yml` runs `tools/check_translations.py` plus the Android
  translation lint and debug build on every PR that changes string resources.
