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
    ("index.html", ("Applis", "Apps")),
    ("releases.html", ("Versions", "Versions")),
    ("news.html", ("Actus", "News")),
    ("help.html", ("Aide", "Help")),
]

FOOTER = [
    ("commits.html", ("Changements du code", "Code changes")),
    ("about.html", ("Le projet", "The project")),
    (GITHUB, ("GitHub", "GitHub")),
    ("legal.html", ("Mentions légales", "Legal notice")),
]


def nav(current):
    # an app page belongs to the first tab
    current = "index.html" if current.startswith("app-") else current
    links = "".join(
        tr(f"tab.{i}", label, "a", "tab" + (" is-active" if href == current else ""), f' href="{href}"')
        for i, (href, label) in enumerate(TABS)
    )
    return f"""  <nav class="nav topbar">
    <a href="index.html" class="brand">Librairy</a>
    <div class="tabs">{links}</div>
    <div class="nav-toggles">
      <button type="button" class="look-toggle md-ripple" id="look-toggle"></button>
      <button type="button" class="lang-toggle md-ripple" aria-label="Français">FR</button>
      <button id="theme-toggle" class="theme-toggle md-ripple" aria-label="Changer de thème"><span class="dot"></span></button>
    </div>
  </nav>
"""


def footer():
    links = []
    for i, (href, label) in enumerate(FOOTER):
        ext = ' target="_blank" rel="noopener"' if href.startswith("http") else ""
        links.append(tr(f"footer.{i}", label, "a", "md-ripple", f' href="{href}"{ext}'))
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


def page(filename, title, body, css=(), scripts=(), description=None):
    styles = "".join(
        f'<link rel="stylesheet" href="assets/css/{name}.css">\n'
        for name in ("style", "project", *css, "expressive", "site")
    )
    tags = "".join(
        f'  <script src="{s}"></script>\n' if s.startswith("http") else f'  <script src="assets/js/{s}"></script>\n'
        for s in ("theme.js", "look.js", "i18n-load.js", "i18n.js", "main.js", "ripple.js", "expressive.js",
                  "nav-autohide.js", *scripts)
    )
    text = f"""<!DOCTYPE html>
<html lang="fr">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>{esc(title)}</title>
<meta name="description" content="{esc(description or C.TAGLINE[0])}">
<meta name="theme-color" content="#10617D">
<script>try{{document.documentElement.dataset.look=localStorage.getItem("look")||"nothing"}}catch(e){{document.documentElement.dataset.look="nothing"}}</script>
<script src="assets/js/palette-data.js"></script>
<script src="assets/js/palette.js"></script>
<link rel="preload" href="assets/fonts/GoogleSansFlex-Regular.woff2" as="font" type="font/woff2" crossorigin>
<link rel="icon" href="assets/logos/suite.svg" type="image/svg+xml">
{styles}</head>
<body>
{nav(filename)}
{body}
{footer()}
{tags}</body>
</html>
"""
    (OUT / filename).write_text(text, encoding="utf-8")


def header(key, title, desc):
    return f"""  <header class="page-head">
    {tr(key + '.title', title, 'h1')}
    {tr(key + '.desc', desc, 'p')}
  </header>
"""


def download_button(app_id=None, label=("Télécharger", "Download"), key="common.download", cls=""):
    target = f' data-download="{app_id or ""}"'
    return (
        f'<button type="button" class="md-ripple {cls}"{target}>{icon("download", 18)}'
        f"{tr(key, label)}</button>"
    )


def gallery(app, prefix):
    """The screenshots of an app, or the place kept for them."""
    shots = screens(app)
    heading = tr("gallery.title", ("Captures d'écran", "Screenshots"), "h2", "section-title")
    if not shots:
        text = (
            "Les captures arriveront quand toutes les applications seront terminées.",
            "Screenshots will come once every app is finished.",
        )
        slots = "".join(f'<span class="shot-slot">{icon("smartphone", 32)}</span>' for _ in range(3))
        return f'{heading}<div class="shot-slots reveal">{slots}</div>{tr("gallery.soon", text, "p", "shot-note reveal")}'
    title = title_of(app)[0]
    figures = []
    for i, shot in enumerate(shots, 1):
        size = image_size(shot)
        dims = f' width="{size[0]}" height="{size[1]}"' if size else ""
        figures.append(
            f'<figure class="shot lightbox-trigger"><img src="assets/screens/{app["id"]}/{esc(shot.name)}" '
            f'alt="{esc(title)} {i}" loading="lazy" decoding="async"{dims}></figure>'
        )
    return f'{heading}<div class="shots reveal">{"".join(figures)}</div>'


# ---------------------------------------------------------------------------- pages

# drawn: the icon font of the site has no "apps" symbol
SVG_APPS = (
    '<svg viewBox="0 0 24 24" width="22" height="22" fill="currentColor" aria-hidden="true">'
    '<rect x="4" y="4" width="7" height="7" rx="2"/><rect x="13" y="4" width="7" height="7" rx="3.5"/>'
    '<rect x="4" y="13" width="7" height="7" rx="3.5"/><rect x="13" y="13" width="7" height="7" rx="2"/></svg>'
)


def app_visual(app, size):
    image = logo(app)
    return f'<img src="{image}" alt="" width="{size}" height="{size}">' if image else SVG_APPS


def row(app):
    soon = app_name(app) is None
    badge = tr("app.soon", ("bientôt", "soon"), "span", "soon") if soon else ""
    button = "" if soon else (
        f'<button type="button" class="get md-ripple" data-download="{app["id"]}" aria-label="Télécharger">{icon("download", 20)}</button>'
    )
    return f"""<article class="app-row reveal">
        <a class="app-link" href="app-{app['id']}.html">
          <span class="app-icon">{app_visual(app, 56)}</span>
          <span class="app-text">
            <span class="app-name">{tr(f"{app['id']}.name", title_of(app))}{badge}</span>
            {tr(f"{app['id']}.short", app['short'], 'span', 'app-short')}
          </span>
        </a>
        {button}
      </article>"""


def home():
    hub = C.HUB
    has_hub = app_name(hub) is not None
    if has_hub:
        main_button = download_button(hub["id"], ("Télécharger Librairy", "Get Librairy"), "home.get")
        other = download_button(None, ("Une seule appli", "A single app"), "home.one", "tonal")
    else:
        main_button = download_button(None, ("Télécharger", "Download"), "home.download")
        other = tr("home.see", ("Voir les applis", "See the apps"), "a", "md-ripple tonal", ' href="#apps"')
    tiles = "".join(
        f'<a href="app-{a["id"]}.html" class="tile" aria-label="{esc(title_of(a)[0])}">{app_visual(a, 64)}</a>'
        for a in C.APPS
    )
    points = "".join(
        f'<li>{tr(f"hub.f{i}.title", head, "strong")}{tr(f"hub.f{i}.text", text)}</li>'
        for i, (head, text) in enumerate(hub["features"])
    )
    state = "" if has_hub else tr("app.soon", ("bientôt", "soon"), "span", "soon")
    styles = "".join(
        f'<div class="panel look-{name[0].lower().split()[0]} reveal">{tr(f"style.{i}.name", name, "h3")}{tr(f"style.{i}.text", text, "p")}</div>'
        for i, (_, name, text) in enumerate(C.STYLES)
    )
    body = f"""  <main class="home">
    <section class="intro">
      <div class="intro-text">
        {tr('headline', C.HEADLINE, 'h1')}
        {tr('tagline', C.TAGLINE, 'p')}
        <div class="project-actions">{main_button}{other}</div>
        <p class="latest" data-latest="" hidden></p>
      </div>
      <div class="launcher" aria-hidden="false">{tiles}</div>
    </section>

    <section class="panel hub reveal">
      <div>
        <h2>{tr('hub.title', hub['title'])}{state}</h2>
        {tr('hub.about', hub['about'], 'p')}
        {tr('hub.more', ('En savoir plus', 'Learn more'), 'a', 'more', ' href="app-library.html"')}
      </div>
      <ul>{points}</ul>
    </section>

    <section id="apps">
      {tr('home.apps', ('Les applis', 'The apps'), 'h2')}
      <div class="app-list">{''.join(row(a) for a in C.APPS)}</div>
    </section>

    <section>
      {tr('home.styles', ('Deux styles, à vous de choisir', 'Two styles, your pick'), 'h2')}
      <div class="panels">{styles}</div>
    </section>
  </main>
"""
    page("index.html", "Librairy", body, css=("help",), scripts=("gh-data.js", "apps.js", "download-modal.js", "latest.js"))


def app_page(app):
    title = title_of(app)
    name = app_name(app)
    if name:
        actions = download_button(app["id"])
        state = ""
    else:
        actions = ""
        state = tr("app.soon.text", (
            "Pas encore prête. Le bouton de téléchargement apparaîtra ici.",
            "Not ready yet. The download button will show up here.",
        ), "p", "note")
    features = "".join(
        f'<div class="panel reveal">{tr(f"{app["id"]}.f{i}.title", head, "h3")}{tr(f"{app["id"]}.f{i}.text", text, "p")}</div>'
        for i, (head, text) in enumerate(app["features"])
    )
    code = f"{GITHUB}/tree/main/apps/{app['id']}" if name else GITHUB
    body = f"""  <main class="app-page">
    <header class="app-head">
      <span class="app-icon big">{app_visual(app, 96)}</span>
      <div>
        {tr(f"{app['id']}.name", title, 'h1')}
        {tr(f"{app['id']}.short", app['short'], 'p')}
      </div>
    </header>
    <div class="project-actions">
      {actions}
      <a href="{code}" target="_blank" rel="noopener" class="md-ripple tonal">{tr('app.code', ('Code source', 'Source code'))}{icon('open_in_new', 16)}</a>
    </div>
    <p class="latest" data-latest="{app['id']}" hidden></p>
    {state}
    {tr(f"{app['id']}.about", app['about'], 'p', 'lead')}
    <div class="panels">{features}</div>
    {gallery(app, app['id']) if app is not C.HUB else ''}
    {tr('versions.title', ('Toutes les versions', 'All versions'), 'h2', 'section-title')}
    <div id="versions" class="versions" data-app="{app['id']}"></div>
  </main>
{LIGHTBOX}"""
    page(f"app-{app['id']}.html", f"{title[0]} · Librairy", body, css=("help",),
         scripts=("lightbox.js", "gh-data.js", "apps.js", "download-modal.js", "versions.js", "latest.js"), description=app["short"][0])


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
    page("news.html", "Actus · Librairy", body, css=("help", "releases", "commits", "news"), scripts=("news.js",))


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
    fonts = ROOT / "core" / "design" / "src" / "commonMain" / "composeResources" / "font"
    for font in ("librairy_dot.ttf", "geist.ttf"):
        shutil.copy(fonts / font, OUT / "assets" / "fonts" / font)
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

    for lang in ("fr", "en"):
        texts = json.loads((SITE / "i18n" / f"{lang}.json").read_text(encoding="utf-8"))
        texts.update(TEXTS[lang])
        (OUT / "i18n").mkdir(exist_ok=True)
        (OUT / "i18n" / f"{lang}.js").write_text(
            f"window.I18N = window.I18N || {{}};\nwindow.I18N.{lang} = {json.dumps(texts, ensure_ascii=False)};\n",
            encoding="utf-8")
    (OUT / ".nojekyll").touch()
    print(f"{len(list(OUT.glob('*.html')))} pages in {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
