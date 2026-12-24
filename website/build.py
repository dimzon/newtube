#!/usr/bin/env python3
"""Builds the Russian ТрубаДурь site for GitHub Pages (dimzon.github.io/newtube). Standard library only, so it runs anywhere Python 3.9+ does.

    python3 website/build.py              # writes website/_site/
    python3 website/build.py --out DIR    # writes DIR instead
    python3 website/build.py --serve      # builds, then serves _site/ on http://localhost:8000/
    python3 website/build.py --offline    # no GitHub API call: release links fall back to releases/latest

The latest release (version, date, a direct link and size for the APK) and the star count are read
from the GitHub API at build time and written into the pages, so the download buttons fetch the APK
itself and the site makes no third-party requests. Set GITHUB_TOKEN to avoid the API's rate limit.
CI passes --require-release, so a failed API call stops the deploy instead of shipping fallback links.

Sources (all under website/src/):
  pages/ru/<name>.html     page bodies. Each starts with a <!--meta {...}--> JSON block
                           (title, description; optional og_title, and the flags "jsonld" for the
                           app's SoftwareApplication data and "faqld" for FAQPage data built from
                           the page's <details> questions) followed by the <main> content.
  layout.html              the shared document: head, header and footer, with {{placeholders}}.
  strings.json             Russian strings the layout and the build use.
  static/                  copied as-is: CSS, JS, assets, robots.txt, fonts.

Russian lives at /, with /download/, /trust/ and /faq/. The build fails on a missing page, an
unknown {{placeholder}} or a page without its meta block.
"""
import argparse
import html
import json
import os
import re
import shutil
import sys
import urllib.request
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "src"
SITE = "https://dimzon.github.io/newtube"
BASE_PATH = "/newtube"
PAGES = ("index", "download", "trust", "faq")
REPO = "dimzon/newtube"
RELEASES_URL = "https://github.com/%s/releases/latest" % REPO
MONTHS = (
    "января", "февраля", "марта", "апреля", "мая", "июня",
    "июля", "августа", "сентября", "октября", "ноября", "декабря",
)
META_RE = re.compile(r"\A\s*<!--meta\s+(\{.*?\})\s*-->\s*", re.S)
SLOT_RE = re.compile(r"\{\{\s*([a-zA-Z0-9_.]+)\s*\}\}")


def github(path):
    req = urllib.request.Request("https://api.github.com/repos/%s%s" % (REPO, path),
                                 headers={"Accept": "application/vnd.github+json", "User-Agent": "newtube-site-build"})
    token = os.environ.get("GITHUB_TOKEN")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=20) as res:
        return json.load(res)


def fetch_release():
    """The newest published release (GitHub's "latest": not a draft, not a prerelease) and the stars."""
    rel = next((r for r in github("/releases?per_page=10") if not r["draft"] and not r["prerelease"]), None)
    if rel is None:
        raise RuntimeError("no published release")
    version = rel["tag_name"].lstrip("v")
    assets = {a["name"]: a for a in rel["assets"]
              if a["browser_download_url"].startswith("https://github.com/%s/releases/download/" % REPO)}
    apk = assets.get("NewTube_%s.apk" % version)
    if apk is None:
        raise RuntimeError("release %s has no NewTube_%s.apk" % (rel["tag_name"], version))
    return {"tag": rel["tag_name"], "date": rel["published_at"],
            "apk": {"url": apk["browser_download_url"], "name": apk["name"], "size": apk["size"]},
            "stars": github("")["stargazers_count"]}


def release_ctx(rel):
    """Placeholders for the download buttons. Without release data every link is releases/latest
    and the version, size and star lines are left empty (the CSS hides empty ones)."""
    ctx = {"release_version": "", "release_date": "", "release_line": "", "stars": "",
           "apk_url": RELEASES_URL, "apk_size": "",
           "apk_name": "NewTube_&lt;version&gt;.apk"}
    if not rel:
        return ctx
    d = datetime.strptime(rel["date"][:10], "%Y-%m-%d")
    ctx["release_version"] = rel["tag"] if rel["tag"].startswith("v") else "v" + rel["tag"]
    ctx["release_date"] = "%d %s %d" % (d.day, MONTHS[d.month - 1], d.year)
    ctx["release_line"] = "%s · %s" % (ctx["release_version"], ctx["release_date"])
    ctx["stars"] = "{:,}".format(rel["stars"]).replace(",", " ")
    apk = rel["apk"]
    ctx["apk_url"] = html.escape(apk["url"])
    ctx["apk_size"] = "%d МБ" % round(apk["size"] / 1e6)
    ctx["apk_name"] = html.escape(apk["name"])
    return ctx


def page_path(page):
    return "/" if page == "index" else "/%s/" % page


def fill(template, ctx, where):
    def sub(m):
        key = m.group(1)
        if key not in ctx:
            sys.exit("build.py: %s uses {{%s}}, which nothing defines" % (where, key))
        return str(ctx[key])
    return SLOT_RE.sub(sub, template)


def read_page(name):
    src = SRC / "pages" / "ru" / (name + ".html")
    if not src.exists():
        sys.exit("build.py: missing %s" % src.relative_to(ROOT))
    text = src.read_text(encoding="utf-8")
    m = META_RE.match(text)
    if not m:
        sys.exit("build.py: %s must start with a <!--meta {...}--> block" % src.relative_to(ROOT))
    return json.loads(m.group(1)), text[m.end():]


def json_ld(strings):
    data = {
        "@context": "https://schema.org",
        "@type": "SoftwareApplication",
        "name": "ТрубаДурь",
        "alternateName": "ТрубаДурь для Android",
        "description": strings["ld_description"],
        "inLanguage": "ru",
        "applicationCategory": "MultimediaApplication",
        "applicationSubCategory": "Клиент YouTube",
        "operatingSystem": "Android 7.0 или новее",
        "softwareRequirements": "Android 7.0 или новее и системный Android System WebView; Google Play Services не нужны",
        "url": SITE + "/",
        "downloadUrl": "https://github.com/dimzon/newtube/releases/latest",
        "codeRepository": "https://github.com/dimzon/newtube",
        "image": SITE + "/assets/icon-512.png",
        "screenshot": [SITE + "/assets/screens/watch-720.webp", SITE + "/assets/screens/downloads-720.webp"],
        "license": "https://opensource.org/licenses/MIT",
        "isAccessibleForFree": True,
        "offers": {"@type": "Offer", "price": "0", "priceCurrency": "USD"},
        "author": {"@type": "Person", "name": "dimzon", "url": "https://github.com/dimzon"},
        "isBasedOn": [
            {
                "@type": "SoftwareApplication",
                "name": "NewTube",
                "url": "https://github.com/aleixrodriala/newtube",
                "author": {"@type": "Person", "name": "aleixrodriala", "url": "https://github.com/aleixrodriala"},
            },
            {
                "@type": "SoftwareApplication",
                "name": "SmartTube",
                "url": "https://github.com/yuliskov/SmartTube",
                "author": {"@type": "Person", "name": "yuliskov", "url": "https://github.com/yuliskov"},
            },
        ],
        "featureList": strings["ld_features"],
    }
    body = json.dumps(data, ensure_ascii=False, indent=2).replace("</", "<\\/")
    return '<script type="application/ld+json">\n%s\n  </script>' % body


FAQ_RE = re.compile(r"<details[^>]*>\s*<summary>(.*?)</summary>\s*<div>(.*?)</div>\s*</details>", re.S)
BLOCK_TAG_RE = re.compile(r"</?(?:p|div|ol|ul|li|br)\b[^>]*>", re.I)


def plain(fragment):
    text = re.sub(r"<[^>]+>", "", BLOCK_TAG_RE.sub(" ", fragment))
    return re.sub(r"\s+", " ", html.unescape(text)).strip()


def faq_ld(body, where):
    """FAQPage data made from the page's own <details> questions, so it can't drift from them.
    Google stopped showing FAQ rich results in May 2026; other readers of schema.org still use it."""
    items = [
        {"@type": "Question", "name": plain(q), "acceptedAnswer": {"@type": "Answer", "text": plain(a)}}
        for q, a in FAQ_RE.findall(body)
    ]
    if not items:
        sys.exit("build.py: %s asks for faqld but has no <details><summary>…</summary><div>…</div></details>" % where)
    data = {"@context": "https://schema.org", "@type": "FAQPage", "inLanguage": "ru", "mainEntity": items}
    body = json.dumps(data, ensure_ascii=False, indent=2).replace("</", "<\\/")
    return '<script type="application/ld+json">\n%s\n  </script>' % body


def build(out, rel):
    layout = (SRC / "layout.html").read_text(encoding="utf-8")
    t = json.loads((SRC / "strings.json").read_text(encoding="utf-8"))["ru"]

    if out.exists():
        shutil.rmtree(out)
    shutil.copytree(SRC / "static", out)

    sitemap = []
    for name in PAGES + ("404",):
        meta, body = read_page(name)
        path = "/404.html" if name == "404" else page_path(name)
        ctx = {"t." + k: v for k, v in t.items() if isinstance(v, str)}
        ctx.update({
            "lang": "ru",
            "title": html.escape(meta["title"]),
            "description": html.escape(meta["description"]),
            "canonical": SITE + path,
            "robots": "noindex" if name == "404" else "index, follow, max-image-preview:large",
            "og_locale": t["og_locale"],
            "og_title": html.escape(meta.get("og_title", meta["title"])),
            "og_image_alt": html.escape(t["og_image_alt"]),
            "home_href": page_path("index"),
            "download_href": page_path("download"),
            "trust_href": page_path("trust"),
            "faq_href": page_path("faq"),
            "page": name,
        })
        ctx.update(release_ctx(rel))
        for nav in ("download", "trust", "faq"):
            ctx["cur_" + nav] = ' aria-current="page"' if nav == name else ""
        where = "pages/ru/%s.html" % name
        ctx["body"] = fill(body, ctx, where)
        ld = [json_ld(t)] if meta.get("jsonld") else []
        if meta.get("faqld"):
            ld.append(faq_ld(ctx["body"], where))
        ctx["jsonld"] = "\n  ".join(ld)
        doc = fill(layout, ctx, "layout.html")
        target = out / ("404.html" if name == "404" else "index.html" if name == "index" else "%s/index.html" % name)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(doc, encoding="utf-8")
        if name != "404":
            sitemap.append(name)

    urls = [
        "  <url>\n    <loc>%s</loc>\n  </url>" % (SITE + page_path(name))
        for name in PAGES
    ]
    (out / "sitemap.xml").write_text(
        '<?xml version="1.0" encoding="UTF-8"?>\n'
        '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
        + "\n".join(urls) + "\n</urlset>\n",
        encoding="utf-8",
    )
    prefix = BASE_PATH.rstrip("/")
    for f in out.rglob("*"):
        if not f.is_file() or f.suffix.lower() not in (".html", ".css", ".js"):
            continue
        text = f.read_text(encoding="utf-8")
        if f.suffix.lower() == ".html":
            text = text.replace('href="/', 'href="' + prefix + '/')
            text = text.replace('src="/', 'src="' + prefix + '/')
            text = text.replace('poster="/', 'poster="' + prefix + '/')
            text = text.replace('srcset="/', 'srcset="' + prefix + '/')
            text = text.replace(', /assets/', ', ' + prefix + '/assets/')
        elif f.suffix.lower() == ".css":
            text = text.replace('url("/', 'url("' + prefix + '/')
            text = text.replace("url('/", "url('" + prefix + '/')
        else:
            text = re.sub(r'(["\'])/(?=[A-Za-z#])', r'\1' + prefix + '/', text)
        f.write_text(text, encoding="utf-8", newline="")
    print("built %d pages into %s" % (len(sitemap) + 1, out))


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--out", type=Path, default=ROOT / "_site")
    ap.add_argument("--serve", action="store_true", help="serve the result on http://localhost:8000/")
    ap.add_argument("--offline", action="store_true", help="skip the GitHub API; link releases/latest")
    ap.add_argument("--require-release", action="store_true", help="fail if the GitHub API call fails (CI)")
    args = ap.parse_args()
    rel = None
    if not args.offline:
        try:
            rel = fetch_release()
            print("release %s, %s, %s stars" % (rel["tag"], rel["apk"]["name"], rel["stars"]))
        except Exception as e:  # network, rate limit, no release yet
            if args.require_release:
                sys.exit("build.py: could not read the latest release from GitHub: %s" % e)
            print("build.py: no release data (%s); links fall back to releases/latest" % e, file=sys.stderr)
    build(args.out.resolve(), rel)
    if args.serve:
        import http.server
        import functools

        class SiteHandler(http.server.SimpleHTTPRequestHandler):
            def do_GET(self):
                if self.path in ("/", ""):
                    self.send_response(302)
                    self.send_header("Location", BASE_PATH + "/")
                    self.end_headers()
                    return
                if self.path == BASE_PATH:
                    self.send_response(302)
                    self.send_header("Location", BASE_PATH + "/")
                    self.end_headers()
                    return
                if self.path.startswith(BASE_PATH + "/"):
                    self.path = self.path[len(BASE_PATH):]
                return super().do_GET()

        handler = functools.partial(SiteHandler, directory=str(args.out.resolve()))
        print("serving on http://localhost:8000/newtube/ (Ctrl+C to stop)")
        http.server.ThreadingHTTPServer(("127.0.0.1", 8000), handler).serve_forever()


if __name__ == "__main__":
    main()
