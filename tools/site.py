#!/usr/bin/env python3
"""Builds the download site into build/site.

  python3 tools/site.py                 then: python3 -m http.server -d build/site

Sources: site/content.py (texts), site/assets (style and scripts), site/i18n (texts of the scripts),
site/news.json (news), site/screens/<app id>/ (screenshots), apps/<id> (names and logos).
The data of GitHub (releases, commits) is added by .github/workflows/deploy-site.yml.
"""
import html
import json
import shutil
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "site"
OUT = ROOT / "build" / "site"
sys.path.insert(0, str(SITE))
sys.dont_write_bytecode = True

import content as C  # noqa: E402

IMAGES = (".png", ".jpg", ".jpeg", ".webp")
GITHUB = f"https://github.com/{C.REPO}"
TEXTS = {"fr": {}, "en": {}}
# the ten languages of the apps; content.py holds French and English, site/i18n the others
LANGUAGES = ("fr", "en", "de", "es", "it", "pt", "ru", "ja", "zh", "ar")


def esc(text):
    return html.escape(text, quote=True)


def tr(key, pair, tag="span", cls="", attrs="", raw=False):
    """An element with its French text, translated by i18n.js through its key."""
    TEXTS["fr"][key], TEXTS["en"][key] = pair
    mode = "data-i18n-html" if raw else "data-i18n"
    class_attr = f' class="{cls}"' if cls else ""
    return f'<{tag}{class_attr}{attrs} {mode}="{key}">{pair[0] if raw else esc(pair[0])}</{tag}>'


def icon(name, size=None):
    style = f' style="font-size:{size}px"' if size else ""
    return f'<span class="ms"{style} aria-hidden="true">{name}</span>'


def property_of(app_id, key):
    props = ROOT / "apps" / app_id / "app.properties"
    if props.exists():
        for line in props.read_text(encoding="utf-8").splitlines():
            if line.startswith(key + "="):
                return line.split("=", 1)[1].strip()
    return None


def add_unwritten_apps():
    """An app of the repository that content.py does not describe yet is listed all the same."""
    known = {a["id"] for a in [C.HUB, *C.APPS]}
    for props in sorted((ROOT / "apps").glob("*/app.properties")):
        app_id = props.parent.name
        if app_id not in known:
            name, text = property_of(app_id, "name"), property_of(app_id, "description")
            C.APPS.append({"id": app_id, "name": (name, name), "short": (text, text), "about": (text, text), "features": []})


def app_name(app):
    """Name of the release files (from app.properties), None while the app is not in the repository."""
    return property_of(app["id"], "name")


def logo(app):
    return f"assets/logos/{app['id']}.svg" if (ROOT / "apps" / app["id"] / "icon.svg").exists() else None


def screens(app):
    folder = SITE / "screens" / app["id"]
    return sorted(p for p in folder.glob("*") if p.suffix.lower() in IMAGES)


def image_size(path):
    with path.open("rb") as f:
        head = f.read(24)
    if head[:8] == b"\x89PNG\r\n\x1a\n":
        return struct.unpack(">II", head[16:24])
    return None


def title_of(app):
    fr, en = app["name"]
    real = app_name(app)
    # the file names have no accents: keep the written name unless the app was renamed
    plain = fr.replace("é", "e")
    return (real, real) if real and real != plain else (fr, en)


# ---------------------------------------------------------------------------- shared parts

TABS = [
    ("index.html", "home", "common.home", ("Accueil", "Home")),
    ("releases.html", "deployed_code", "releases.nav", ("Versions", "Versions")),
    ("news.html", "newspaper", "news.nav", ("Actus", "News")),
    ("help.html", "help", "common.help", ("Aide", "Help")),
]

FOOTER = [
    ("releases.html", "releases.nav", ("Versions", "Versions")),
    ("commits.html", "commits.nav", ("Pushs", "Pushes")),
    ("help.html", "common.help", ("Aide", "Help")),
    (GITHUB, "footer.github", ("GitHub", "GitHub")),
    ("legal.html", "common.legal_notice", ("Mentions légales", "Legal notice")),
    ("about.html", "common.project_description", ("Description du projet", "About the project")),
]


def nav(current):
    # an app page belongs to the first tab
    current = "index.html" if current.startswith("app-") else current
    tabs = []
    for href, symbol, key, label in TABS:
        TEXTS["fr"][key], TEXTS["en"][key] = label
        active = href == current
        here = ' aria-current="page"' if active else ""
        tabs.append(
            f'<a href="{href}" class="tab md-ripple{" is-active" if active else ""}"{here} aria-label="{label[0]}" '
            f'data-i18n-aria="{key}">{icon(symbol)}<span class="tab-label" data-i18n="{key}">{label[0]}</span></a>'
        )
    return f"""  <div class="cursor-glow" id="cursor-glow" aria-hidden="true"></div>
  <nav class="tabbar" aria-label="Librairy">{''.join(tabs)}</nav>
  <div class="nav">
    <div class="nav-toggles">
      <button type="button" class="lang-toggle md-ripple" aria-label="Langue">FR</button>
      <button id="theme-toggle" class="theme-toggle md-ripple" aria-label="Changer de thème"><span class="dot"></span></button>
    </div>
  </div>
"""


def footer():
    links = []
    for href, key, label in FOOTER:
        ext = ' target="_blank" rel="noopener"' if href.startswith("http") else ""
        links.append(tr(key, label, "a", "md-ripple", f' href="{href}"{ext}'))
    return f"""  <footer class="footer">
    <p>© 2026 {C.AUTHOR} · GPL-3.0</p>
    <div class="footer-links footer-buttons">{''.join(links)}</div>
  </footer>
"""


LIGHTBOX = """  <div class="lightbox" id="lightbox" role="dialog" aria-modal="true" aria-hidden="true">
    <div class="lightbox-bar" id="lightbox-bar">
      <button type="button" class="lightbox-btn md-ripple" id="lightbox-zoom" aria-label="Zoomer" data-i18n-aria="lightboxZoomInLabel" aria-pressed="false"><span class="ms" aria-hidden="true">add</span></button>
      <a class="lightbox-btn md-ripple" id="lightbox-open" href="#" target="_blank" rel="noopener" aria-label="Ouvrir l'original" data-i18n-aria="lightboxOpen"><span class="ms" aria-hidden="true">open_in_new</span></a>
      <button type="button" class="lightbox-btn is-close md-ripple" id="lightbox-close" aria-label="Fermer" data-i18n-aria="lightboxClose"><span class="ms" aria-hidden="true">close</span></button>
    </div>
    <div class="lightbox-stage" id="lightbox-stage"><img decoding="async" id="lightbox-img" src="" alt=""></div>
    <span class="lightbox-hint" id="lightbox-hint" data-i18n="lightboxZoomIn">Cliquez pour zoomer</span>
  </div>
"""


def page(filename, title, body, css=(), scripts=(), description=None, kind=""):
    styles = "".join(
        f'<link rel="stylesheet" href="assets/css/{name}.css">\n'
        for name in ("style", "project", "news", *css, "expressive", "app", "home", "site")
    )
    tags = "".join(
        f'  <script src="{s}"></script>\n' if s.startswith("http") else f'  <script src="assets/js/{s}"></script>\n'
        for s in ("theme.js", "i18n-load.js", "i18n.js", "main.js", "cursor.js", "ripple.js", "expressive.js",
                  *scripts, "nav-autohide.js", "page-ready.js")
    )
    text = f"""<!DOCTYPE html>
<html lang="fr">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>{esc(title)}</title>
<meta name="description" content="{esc(description or C.TAGLINE[0])}">
<meta name="theme-color" content="#10617D">
<script src="assets/js/page-transition.js"></script>
<script src="assets/js/palette-data.js"></script>
<script src="assets/js/palette.js"></script>
<link rel="preload" href="assets/fonts/material-symbols-rounded.woff2" as="font" type="font/woff2" crossorigin>
<link rel="preload" href="assets/fonts/GoogleSansFlex-Regular.woff2" as="font" type="font/woff2" crossorigin>
<link rel="preload" href="assets/fonts/GoogleSansFlex-Headline.woff2" as="font" type="font/woff2" crossorigin>
<link rel="icon" href="assets/logos/suite.svg" type="image/svg+xml">
{styles}</head>
<body{f' class="{kind}"' if kind else ""}>
{nav(filename)}
{body}
{footer()}
{tags}  <span id="page-end"></span>
</body>
</html>
"""
    (OUT / filename).write_text(text, encoding="utf-8")


def header(key, title, desc):
    return f"""  <section class="project-page-header help-header">
    <div class="project-hero-bg" aria-hidden="true"></div>
    <div class="project-hero-grid" aria-hidden="true"></div>
    {tr(key + '.title', title, 'h1', 'project-page-title reveal')}
    {tr(key + '.desc', desc, 'p', 'project-page-desc reveal')}
  </section>
"""


def download_button(app_id=None, label=("Télécharger", "Download"), key="common.download", cls=""):
    target = f' data-download="{app_id or ""}"'
    return (
        f'<button type="button" class="md-ripple {cls}"{target}>{icon("download", 18)}'
        f"{tr(key, label)}</button>"
    )


def shot_url(app, shot):
    return f"assets/screens/{app['id']}/{esc(shot.name)}"


def shot_img(app, shot, cls="", lazy=True):
    size = image_size(shot)
    dims = f' width="{size[0]}" height="{size[1]}"' if size else ""
    class_attr = f' class="{cls}"' if cls else ""
    wait = ' loading="lazy"' if lazy else ""
    return f'<img{class_attr} src="{shot_url(app, shot)}" alt="{esc(title_of(app)[0])}"{wait} decoding="async" draggable="false"{dims}>'


def carousel(pictures):
    """The Material 3 carousel of LastStats, endless."""
    if not pictures:
        return ""
    items = "".join(f'<figure class="m3-carousel-item lightbox-trigger">{shot_img(a, s)}</figure>' for a, s in pictures)
    arrows = [
        f'<button type="button" class="m3-carousel-btn" data-carousel="{way}" aria-label="{label}" '
        f'data-i18n-aria="index.gallery_{way}">{icon(symbol, 24)}</button>'
        for way, symbol, label in (("prev", "chevron_left", "Image précédente"), ("next", "chevron_right", "Image suivante"))
    ]
    TEXTS["fr"]["index.gallery_prev"], TEXTS["en"]["index.gallery_prev"] = "Image précédente", "Previous picture"
    TEXTS["fr"]["index.gallery_next"], TEXTS["en"]["index.gallery_next"] = "Image suivante", "Next picture"
    return f"""{tr('index.gallery', ('Galerie', 'Gallery'), 'h2', 'gallery-section-title reveal')}
    <div class="m3-carousel reveal" id="m3-carousel" role="region" aria-roledescription="carousel">
      <div class="m3-carousel-track" id="m3-carousel-track" tabindex="0">{items}</div>
      <div class="m3-carousel-controls">{arrows[0]}<div class="m3-carousel-dots" id="m3-carousel-dots"></div>{arrows[1]}</div>
    </div>"""


# ---------------------------------------------------------------------------- pages

def app_visual(app, size):
    image = logo(app)
    return f'<img src="{image}" alt="" width="{size}" height="{size}">' if image else icon("apps", size // 2)


def block(app, tone):
    """An app on the home page: a block of the "in detail" grid of LastStats, its screen rising from below."""
    soon = app_name(app) is None
    badge = tr("app.soon", ("bientôt", "soon"), "span", "soon") if soon else ""
    get = "" if soon else download_button(app["id"], cls="block-get")
    more = tr("home.more", ("Découvrir", "Discover"), "a", "block-more md-ripple", f' href="app-{app["id"]}.html"')
    shots = screens(app)
    media = f'<a class="showcase-media" href="app-{app["id"]}.html" tabindex="-1" aria-hidden="true">{shot_img(app, shots[0])}</a>' if shots else ""
    return f"""<article class="showcase-row {tone} reveal">
        <div class="showcase-text">
          <h3><a class="block-name" href="app-{app['id']}.html"><span class="app-icon">{app_visual(app, 44)}</span>{tr(f"{app['id']}.name", title_of(app))}</a>{badge}</h3>
          {tr(f"{app['id']}.short", app['short'], 'p')}
          <div class="block-actions">{get}{more}</div>
        </div>
        {media}
      </article>"""


GITHUB_MARK = ('<svg width="18" height="18" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true"><path d="M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27.68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.013 8.013 0 0 0 16 8c0-4.42-3.58-8-8-8z"/></svg>')


def home():
    hub = C.HUB
    everything = [hub, *C.APPS]
    main_button = download_button(hub["id"], ("Télécharger Librairy", "Get Librairy"), "home.get")
    other = download_button(None, ("Une seule appli", "A single app"), "home.one", "tonal")
    chips = "".join(tr(f"chip.{i}", c) for i, c in enumerate(C.CHIPS))
    phones = []
    for app_id, side in (("clock", "is-left"), ("library", "is-center"), ("weather", "is-right")):
        app = next((a for a in everything if a["id"] == app_id), None)
        if app and screens(app):
            phones.append(shot_img(app, screens(app)[0], f"hero-phone {side}", lazy=False))
    tones = ("tone-b", "tone-a", "tone-c", "tone-c", "tone-a", "tone-c", "tone-c", "tone-b", "tone-c")
    blocks = "".join(block(a, tones[i % len(tones)]) for i, a in enumerate(everything))
    colors = f"""<article class="showcase-row tone-c is-colors reveal" id="colors-live">
        <div class="showcase-text">
          {tr('colors.title', ('Vos couleurs, en direct', 'Your colours, live'), 'h3')}
          {tr('colors.text', ('Les mêmes couleurs et les mêmes styles que dans les applis. Touchez-en une : tout le site change avec.', 'The same colours and styles as in the apps. Touch one: the whole site follows.'), 'p')}
        </div>
        <div class="colors-pick"><div class="color-swatches"></div><div class="color-modes" role="radiogroup" aria-label="Style"></div></div>
      </article>"""
    pictures = [(a, s) for a in everything for s in screens(a)[1:]]
    body = f"""  <section class="project-page-header">
    <div class="project-hero-bg" aria-hidden="true"></div>
    <div class="project-hero-grid" aria-hidden="true"></div>
    <div class="hero-split">
      <div class="hero-copy">
        <span class="project-logo suite-logo reveal"><img src="assets/logos/suite.svg" alt="" width="104" height="104"></span>
        <h1 class="project-page-title reveal brand-title">Librairy</h1>
        {tr('tagline', C.TAGLINE, 'p', 'project-page-desc reveal')}
        <div class="project-actions reveal">{main_button}{other}
          <a href="{GITHUB}" target="_blank" rel="noopener" class="md-ripple tonal">{GITHUB_MARK}{tr('index.view_on_github', ('Voir sur GitHub', 'View on GitHub'))}</a>
        </div>
        <div class="gh-stats reveal" id="gh-stats" aria-hidden="true"></div>
        <div class="feature-chips reveal">{chips}</div>
      </div>
      <div class="hero-phones" aria-hidden="true">{''.join(phones)}</div>
    </div>
  </section>

  <section>
    <div class="about-app reveal">
      {tr('headline', C.HEADLINE, 'p')}
      {tr('hub.about', hub['about'], 'p')}
    </div>
    {tr('home.apps', ('Les applications', 'The apps'), 'h2', 'gallery-section-title reveal', ' id="apps"')}
    <div class="showcase" id="showcase">{blocks}{colors}</div>
    {carousel(pictures)}
  </section>
{LIGHTBOX}"""
    page("index.html", "Librairy", body, kind="home",
         scripts=("home.js", "lightbox.js", "carousel.js", "gh-data.js", "apps.js", "download-modal.js", f"github-stats.js"))
    target = OUT / "index.html"
    target.write_text(target.read_text(encoding="utf-8").replace(
        'assets/js/github-stats.js"', f'assets/js/github-stats.js" data-repo="{C.REPO}"'), encoding="utf-8")


def app_page(app):
    title = title_of(app)
    name = app_name(app)
    state = "" if name else tr("app.soon.text", (
        "Pas encore prête. Le bouton de téléchargement apparaîtra ici.",
        "Not ready yet. The download button will show up here.",
    ), "p", "note")
    tones = ("tone-a", "tone-c", "tone-c", "tone-c", "tone-b", "tone-c")
    features = "".join(
        f'<article class="showcase-row {tones[i % len(tones)]} is-text reveal"><div class="showcase-text">'
        f'{tr(f"{app["id"]}.f{i}.title", head, "h3")}{tr(f"{app["id"]}.f{i}.text", text, "p")}</div></article>'
        for i, (head, text) in enumerate(app["features"])
    )
    code = f"{GITHUB}/tree/main/apps/{app['id']}" if name else GITHUB
    body = f"""  <section class="project-page-header app-header">
    <div class="project-hero-bg" aria-hidden="true"></div>
    <div class="project-hero-grid" aria-hidden="true"></div>
    <span class="project-logo suite-logo reveal">{app_visual(app, 104)}</span>
    {tr(f"{app['id']}.name", title, 'h1', 'project-page-title reveal brand-title')}
    {tr(f"{app['id']}.about", app['about'], 'p', 'project-page-desc reveal')}
    <div class="project-actions reveal">{download_button(app["id"]) if name else ""}
      <a href="{code}" target="_blank" rel="noopener" class="md-ripple tonal">{GITHUB_MARK}{tr('app.code', ('Code source', 'Source code'))}</a>
    </div>
    <p class="latest" data-latest="{app['id']}" hidden></p>
    {state}
  </section>

  <section class="app-page">
    <div class="showcase">{features}</div>
    {carousel([(app, s) for s in screens(app)])}
    {tr('versions.title', ('Toutes les versions', 'All versions'), 'h2', 'gallery-section-title reveal')}
    <div id="versions" class="versions" data-app="{app['id']}"></div>
  </section>
{LIGHTBOX}"""
    page(f"app-{app['id']}.html", f"{title[0]} · Librairy", body, kind="home app",
         scripts=("lightbox.js", "carousel.js", "gh-data.js", "apps.js", "download-modal.js", "versions.js", "latest.js"),
         description=app["short"][0])


def releases():
    buttons = "".join(
        tr(key, label, "button", "rel-filter-btn md-ripple" + (" is-active" if value == "all" else ""),
           f' type="button" data-filter="{value}"')
        for key, value, label in (
            ("releases.filter_all", "all", ("Toutes", "All")),
            ("releases.filter_stable", "stable", ("Stables", "Stable")),
            ("releases.filter_beta", "beta", ("Bêta", "Beta")),
        )
    )
    body = header("page.releases", ("Versions", "Versions"), (
        "Toutes les versions de Librairy : nouveautés, notes et fichiers à télécharger.",
        "Every version of Librairy: what is new, notes and files to download.",
    )) + f"""  <section class="help-section releases-section">
    <div class="rel-toolbar reveal">
      <div class="rel-filter" id="rel-filter" role="group">{buttons}</div>
      <a class="rel-gh md-ripple" href="{GITHUB}/releases" target="_blank" rel="noopener">{tr('releases.all_on_github', ('Voir sur GitHub', 'View on GitHub'))}{icon('open_in_new', 14)}</a>
    </div>
    <div class="rel-layout">
      <aside class="rel-rail" id="rel-rail" aria-label="Versions" hidden>
        {tr('releases.toc', ('Sommaire', 'Contents'), 'h2', 'rel-rail-title')}
        <input type="search" class="rel-search" id="rel-search" autocomplete="off" spellcheck="false" placeholder="Rechercher…" aria-label="Rechercher">
        <div class="rel-rail-scroll" id="rel-rail-scroll"><div class="rel-rail-inner" id="rel-rail-inner"><div class="rel-rail-fill" id="rel-rail-fill"></div></div></div>
        {tr('releases.no_match', ('Aucun résultat', 'No result'), 'p', 'rel-rail-empty', ' id="rel-rail-empty" hidden')}
      </aside>
      <div class="rel-main">
        {tr('releases.loading', ('Chargement des versions…', 'Loading versions…'), 'p', 'rel-status', ' id="rel-status"')}
        <div id="rel-list"></div>
        <div class="rel-sentinel" id="rel-sentinel" hidden aria-hidden="true"><span class="rel-spinner"></span></div>
      </div>
    </div>
  </section>
"""
    page("releases.html", "Versions · Librairy", body, css=("help", "releases"), scripts=("gh-data.js", "releases.js"))


def filters(ident, items):
    return f'<div class="rel-filter" id="{ident}" role="group">' + "".join(
        tr(key, label, "button", "rel-filter-btn md-ripple" + (" is-active" if value == "all" else ""),
           f' type="button" data-filter="{value}"')
        for key, value, label in items
    ) + "</div>"


def commits():
    body = header("page.commits", ("Pushs", "Pushes"), (
        "Tous les changements du code de Librairy, avec une archive ZIP de chaque état.",
        "Every change to the code of Librairy, with a ZIP archive of each state.",
    )) + f"""  <section class="help-section releases-section">
    <div class="rel-toolbar reveal">
      {filters('cm-filter', (
          ('commits.filter_all', 'all', ('Tous', 'All')),
          ('commits.filter_feat', 'feat', ('Nouveautés', 'Features')),
          ('commits.filter_fix', 'fix', ('Correctifs', 'Fixes')),
          ('commits.filter_tag', 'tag', ('Versions', 'Versions')),
      ))}
      <input type="search" class="rel-search cm-search" id="cm-search" autocomplete="off" spellcheck="false" aria-label="Rechercher">
    </div>
    <div id="cm-latest"></div>
    {tr('commits.loading', ('Chargement des pushs…', 'Loading pushes…'), 'p', 'rel-status', ' id="cm-status"')}
    <div id="cm-list"></div>
    {tr('releases.show_more', ('Afficher plus', 'Show more'), 'button', 'rel-more md-ripple', ' type="button" id="cm-more" hidden')}
  </section>
"""
    page("commits.html", "Pushs · Librairy", body, css=("help", "releases", "commits"), scripts=("commits.js",))


def news():
    body = header("page.news", ("Actualités", "News"), (
        "Les annonces de Librairy.", "What is new around Librairy.",
    )) + f"""  <section class="help-section releases-section">
    <div class="rel-toolbar reveal">
      {filters('nw-filter', (
          ('news.filter_all', 'all', ('Toutes', 'All')),
          ('news.filter_feature', 'feature', ('Nouveautés', 'Features')),
          ('news.filter_fix', 'fix', ('Correctifs', 'Fixes')),
          ('news.filter_update', 'update', ('Mises à jour', 'Updates')),
          ('news.filter_info', 'info', ('Infos', 'Info')),
      ))}
      <input type="search" class="rel-search cm-search" id="nw-search" autocomplete="off" spellcheck="false" placeholder="Rechercher…" aria-label="Rechercher">
    </div>
    <p class="rel-status" id="nw-status"></p>
    <div id="nw-list"></div>
    {tr('releases.show_more', ('Afficher plus', 'Show more'), 'button', 'rel-more md-ripple', ' type="button" id="nw-more" hidden')}
  </section>
"""
    page("news.html", "Actus · Librairy", body, css=("help", "releases", "commits"), scripts=("news.js",))


def toc_page(filename, title, key, head, blocks):
    body = head + f"""  <div class="help-section toc-page">
    <div class="rel-layout">
      <aside class="rel-rail" id="toc-rail" aria-label="Sommaire" hidden>
        {tr('releases.toc', ('Sommaire', 'Contents'), 'h2', 'rel-rail-title')}
        <input type="search" class="rel-search" id="toc-search" autocomplete="off" spellcheck="false" aria-label="Rechercher">
        <div class="rel-rail-scroll"><div class="rel-rail-inner" id="toc-inner"><div class="rel-rail-fill" id="toc-fill"></div></div></div>
      </aside>
      <div class="rel-main toc-main" id="toc-main">
        {blocks}
        {tr('releases.no_match', ('Aucun résultat', 'No result'), 'p', 'rel-status', ' id="toc-empty" hidden')}
      </div>
    </div>
  </div>
"""
    page(filename, title, body, css=("help", "releases", "toc"), scripts=("toc.js",))


def help_page():
    blocks = []
    for anchor, title, entries in C.HELP:
        cards = "".join(
            f'<div class="help-card reveal" id="{anchor}-{i}" data-toc="h3">{tr(f"help.{anchor}.{i}.q", q, "h3")}'
            f'{tr(f"help.{anchor}.{i}.a", a, "p", raw=True)}</div>'
            for i, (q, a) in enumerate(entries)
        )
        blocks.append(
            f'<section class="help-block" id="{anchor}" data-toc="h2">'
            f'{tr(f"help.{anchor}", title, "h2", "section-title")}{cards}</section>'
        )
    head = header("page.help", ("Centre d'aide", "Help"), (
        "Installer, mettre à jour et utiliser les applications.", "Install, update and use the apps.",
    ))
    toc_page("help.html", "Aide · Librairy", "help", head, "".join(blocks))


def legal_page():
    blocks = "".join(
        f'<section class="help-card legal-block reveal" id="{anchor}" data-toc="h2">{tr(f"legal.{anchor}", title, "h2")}'
        + "".join(tr(f"legal.{anchor}.{i}", text, "p", raw=True) for i, text in enumerate(paragraphs))
        + "</section>"
        for anchor, title, paragraphs in C.LEGAL
    )
    head = header("page.legal", ("Mentions légales", "Legal notice"), (
        "Qui publie ce site, et ce qu'il fait de vos données.",
        "Who publishes this site, and what it does with your data.",
    ))
    toc_page("legal.html", "Mentions légales · Librairy", "legal", head, blocks)


def about():
    body = header("page.about", ("Description du projet", "About the project"), (
        "Le contenu du README du dépôt GitHub.", "The README of the GitHub repository.",
    )) + f"""  <main class="about-content">
    <nav class="readme-toc" id="readme-toc" aria-hidden="true" aria-label="Sommaire">
      <div class="readme-progress-track"><div class="readme-progress-bar" id="readme-progress-bar"></div></div>
      <div class="readme-toc-list" id="readme-toc-list"></div>
    </nav>
    <div id="readme-status" class="about-status">…</div>
    <article id="readme-body" class="markdown-body reveal-fade"></article>
  </main>
{LIGHTBOX}"""
    text = (OUT / "about.html")
    page("about.html", "Description · Librairy", body, css=("help", "about"),
         scripts=("https://cdnjs.cloudflare.com/ajax/libs/marked/12.0.2/marked.min.js", "lightbox.js", "readme.js"))
    text.write_text(text.read_text(encoding="utf-8").replace(
        'assets/js/readme.js"', f'assets/js/readme.js" data-repo="{C.REPO}"'), encoding="utf-8")


# ---------------------------------------------------------------------------- build

def main():
    add_unwritten_apps()
    shutil.rmtree(OUT, ignore_errors=True)
    shutil.copytree(SITE / "assets", OUT / "assets")
    (OUT / "assets" / "logos").mkdir(exist_ok=True)
    (OUT / "data").mkdir()
    shutil.copy(SITE / "news.json", OUT / "data" / "news.json")
    shutil.copy(SITE / "suite.svg", OUT / "assets" / "logos" / "suite.svg")
    everything = [C.HUB, *C.APPS]
    for app in everything:
        if logo(app):
            shutil.copy(ROOT / "apps" / app["id"] / "icon.svg", OUT / logo(app))
        if screens(app):
            shutil.copytree(SITE / "screens" / app["id"], OUT / "assets" / "screens" / app["id"])

    home()
    for app in everything:
        app_page(app)
    releases()
    commits()
    news()
    help_page()
    legal_page()
    about()

    # what the download window needs to know about each app
    apps = [
        {"id": a["id"], "file": app_name(a), "name": dict(zip(("fr", "en"), title_of(a))), "logo": logo(a)}
        for a in everything if app_name(a)
    ]
    (OUT / "assets" / "js" / "apps.js").write_text(
        f"window.SUITE_APPS = {json.dumps(apps, ensure_ascii=False)};\n", encoding="utf-8")

    (OUT / "i18n").mkdir(exist_ok=True)
    for lang in LANGUAGES:
        texts = json.loads((SITE / "i18n" / f"{lang}.json").read_text(encoding="utf-8"))
        texts.update(TEXTS.get(lang, {}))
        missing = [k for k in TEXTS["en"] if k not in texts]
        if missing:
            print(f"{lang}: {len(missing)} texts not translated yet ({', '.join(missing[:5])}…)")
        (OUT / "i18n" / f"{lang}.js").write_text(
            f"window.I18N = window.I18N || {{}};\nwindow.I18N.{lang} = {json.dumps(texts, ensure_ascii=False)};\n",
            encoding="utf-8")
    (OUT / ".nojekyll").touch()
    print(f"{len(list(OUT.glob('*.html')))} pages in {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
