#!/usr/bin/env python3
"""Audit Android string/plural resources against the fork's retained locales.

Checks, for every source-set `res/values/*.xml` containing strings or plurals:
  - missing translations for the configured locales;
  - missing plural quantities required by the locale;
  - format-specifier mismatches (`%s`, `%1$d`, ...);
  - untranslated values identical to English (reported, not fatal).

Usage:
  python tools/check_translations.py              # summary + errors, exit 1 on real gaps
  python tools/check_translations.py --verbose    # list every missing key/category
  python tools/check_translations.py --untranslated  # also list equal-to-English values
"""
from __future__ import annotations

import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# Keep in sync with smarttubetv/build.gradle androidResources.localeFilters.
LOCALES = ["ru", "uk", "be", "ar", "es", "fr", "zh-rCN", "zh-rTW"]

# Android/CLDR plural quantities expected for each locale in our resource files.
PLURAL_CATEGORIES = {
    "ru": ["one", "few", "many", "other"],
    "uk": ["one", "few", "many", "other"],
    "be": ["one", "few", "many", "other"],
    "ar": ["zero", "one", "two", "few", "many", "other"],
    "es": ["one", "other"],
    "fr": ["one", "other"],
    "zh-rCN": ["other"],
    "zh-rTW": ["other"],
}

FORMAT_RE = re.compile(
    r"%(?:\d+\$)?[-#+0-9.,(]*\d*(?:\.\d+)?[sdiufegxXocb%]"
)


def format_specs(text: str) -> Counter:
    return Counter(FORMAT_RE.findall(text or ""))


def parse_xml(path: Path):
    root = ET.parse(path).getroot()
    strings = {}
    plurals = {}
    for el in root:
        if el.tag == "string":
            name = el.get("name")
            if name is not None:
                strings[name] = ("".join(el.itertext()), el.get("translatable") != "false")
        elif el.tag == "plurals":
            name = el.get("name")
            if name is not None:
                items = {}
                for item in el.findall("item"):
                    q = item.get("quantity")
                    if q:
                        items[q] = "".join(item.itertext())
                plurals[name] = items
    return strings, plurals


def locale_candidates(locale: str):
    if locale == "zh-rCN":
        return ["values-zh-rCN", "values-zh"]
    if locale == "zh-rTW":
        return ["values-zh-rTW", "values-zh"]
    return ["values-" + locale]


def find_locale_value(values_dir: Path, base_xml: Path, locale: str):
    """Return (value_dir/name used, strings, plurals) for a locale in this res dir."""
    rel_name = base_xml.name
    # Prefer the exact matching locale directory; fall back to generic Chinese.
    found = []
    for candidate in locale_candidates(locale):
        xml = values_dir.parent / candidate / rel_name
        if xml.is_file():
            strings, plurals = parse_xml(xml)
            found.append((candidate, strings, plurals))
    if not found:
        return None, {}, {}
    # Merge exact + fallback (exact first; fallback fills missing keys only).
    merged_strings = {}
    merged_plurals = {}
    used = []
    for candidate, strings, plurals in found:
        used.append(candidate)
        for k, v in strings.items():
            merged_strings.setdefault(k, (v[0], candidate))
        for k, v in plurals.items():
            if k not in merged_plurals:
                merged_plurals[k] = (v, candidate)
            else:
                for q, text in v.items():
                    merged_plurals[k][0].setdefault(q, text)
    return "/".join(dict.fromkeys(used)), merged_strings, merged_plurals


def discover_base_dirs():
    results = []
    for dirpath, dirnames, _ in os.walk(ROOT):
        rel = Path(dirpath).relative_to(ROOT)
        parts = rel.parts
        if any(p in (".git", "build", "docs", "website", "tools", "third_party") for p in parts):
            dirnames[:] = []
            continue
        if parts and parts[-1] == "values" and len(parts) >= 2 and parts[-2] == "res":
            names = {p for p in parts}
            if "test" in names or "androidTest" in names or "testFixtures" in names or "sharedtests" in names:
                continue
            results.append(Path(dirpath))
            dirnames[:] = []
    return sorted(results)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--verbose", action="store_true", help="list missing keys/categories")
    ap.add_argument("--untranslated", action="store_true",
                    help="list translations identical to English (review warnings)")
    ap.add_argument("--locales", default=",".join(LOCALES),
                    help="comma-separated locales to audit (default: all configured locales)")
    args = ap.parse_args()
    locales = [x.strip() for x in args.locales.split(",") if x.strip()]
    for loc in locales:
        if loc not in LOCALES:
            ap.error(f"unknown locale {loc!r}; supported: {', '.join(LOCALES)}")

    base_dirs = discover_base_dirs()
    errors = 0
    warnings = 0
    missing_strings = defaultdict(list)
    missing_plurals = defaultdict(list)
    missing_quantities = defaultdict(list)
    format_mismatches = []
    untranslated = []
    scanned_files = 0

    for values_dir in base_dirs:
        for base_xml in sorted(values_dir.glob("*.xml")):
            try:
                strings, plurals = parse_xml(base_xml)
            except ET.ParseError as e:
                print(f"XML ERROR {base_xml.relative_to(ROOT)}: {e}")
                errors += 1
                continue
            if not strings and not plurals:
                continue
            scanned_files += 1
            rel_base = base_xml.relative_to(ROOT)
            res_dir = values_dir.parent

            for locale in locales:
                used, tr_strings, tr_plurals = find_locale_value(values_dir, base_xml, locale)
                for name, (en_text, translatable) in strings.items():
                    if not translatable:
                        continue
                    if name not in tr_strings:
                        missing_strings[locale].append(f"{rel_base}: {name}")
                        continue
                    tr_text, _src = tr_strings[name]
                    en_specs = format_specs(en_text)
                    tr_specs = format_specs(tr_text)
                    if en_specs != tr_specs:
                        format_mismatches.append(
                            f"{locale}: {rel_base}: {name} en={dict(en_specs)} tr={dict(tr_specs)}")
                    if (en_text.strip() == tr_text.strip() and
                            any(ch.isalpha() for ch in en_text) and
                            not en_specs):
                        untranslated.append(f"{locale}: {rel_base}: {name} = {tr_text!r}")

                for name, en_items in plurals.items():
                    if name not in tr_plurals:
                        missing_plurals[locale].append(f"{rel_base}: {name}")
                        continue
                    tr_items, _src = tr_plurals[name]
                    needed = PLURAL_CATEGORIES[locale]
                    for q in needed:
                        if q not in tr_items or not tr_items[q].strip():
                            missing_quantities[locale].append(f"{rel_base}: {name}[{q}]")
                    base_specs = Counter()
                    for text in en_items.values():
                        base_specs |= format_specs(text)
                    for q, text in tr_items.items():
                        if format_specs(text) != base_specs:
                            format_mismatches.append(
                                f"{locale}: {rel_base}: {name}[{q}] en={dict(base_specs)} "
                                f"tr={dict(format_specs(text))}")

    def count(d):
        return sum(len(v) for v in d.values())

    print(f"Scanned {scanned_files} base resource files in {len(base_dirs)} res/values dirs")
    print(f"Locales: {', '.join(locales)}")
    print("Summary:")
    for locale in locales:
        ms = len(missing_strings[locale])
        mp = len(missing_plurals[locale])
        mq = len(missing_quantities[locale])
        fm = sum(1 for x in format_mismatches if x.startswith(locale + ":"))
        ut = sum(1 for x in untranslated if x.startswith(locale + ":"))
        if ms or mp or mq or fm:
            errors += ms + mp + mq + fm
        print(f"  {locale:6} missing_strings={ms:4} missing_plurals={mp:2} "
              f"missing_quantities={mq:3} format_mismatch={fm:2} equal_to_english={ut:4}")

    total_errors = count(missing_strings) + count(missing_plurals) + count(missing_quantities) + len(format_mismatches)
    if format_mismatches:
        print("\nFormat mismatches:")
        for line in format_mismatches:
            print("  " + line)

    if args.verbose:
        for locale in locales:
            for label, mapping in (
                ("missing strings", missing_strings),
                ("missing plurals", missing_plurals),
                ("missing plural quantities", missing_quantities),
            ):
                if mapping[locale]:
                    print(f"\n[{locale}] {label}:")
                    for line in mapping[locale]:
                        print("  " + line)

    if args.untranslated and untranslated:
        print("\nValues identical to English (review, not necessarily wrong):")
        for line in untranslated:
            print("  " + line)

    if total_errors:
        print(f"\nFAILED: {total_errors} translation gap(s)/mismatch(es).")
        return 1
    print("\nOK: no missing translations, plural categories, or format mismatches.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
