// On the page of an app: every published version that has files for it, each file to download.
// <div id="versions" data-app="<id>">; the file names come from apps.js, the releases from gh-data.js.
(function () {
  const box = document.getElementById('versions');
  if (!box) return;
  const app = (window.SUITE_APPS || []).find((a) => a.id === box.dataset.app);

  const TEXT = {
    fr: { none: 'Aucune version publiée pour l’instant.', error: 'Impossible de charger les versions. Réessayez plus tard.', latest: 'Dernière', pre: 'Bêta', setup: 'installateur', zip: 'sans installation' },
    en: { none: 'No version published yet.', error: 'Could not load the versions. Try again later.', latest: 'Latest', pre: 'Beta', setup: 'installer', zip: 'portable' },
  };
  const lang = () => (window.i18n && i18n.lang === 'en' ? 'en' : 'fr');
  const t = (k) => TEXT[lang()][k];

  // "-Setup-arm64.exe" -> "Windows ARM64, installer (.exe)"
  function label(rest) {
    const arm = /arm64/i.test(rest);
    const ext = rest.slice(rest.lastIndexOf('.'));
    if (/^-android/i.test(rest)) return 'Android (.apk)';
    if (/^-iphone/i.test(rest)) return 'iPhone (.ipa)';
    if (/^-setup/i.test(rest)) return `Windows${arm ? ' ARM64' : ''}, ${t('setup')} (.exe)`;
    if (/^-windows/i.test(rest)) return `Windows${arm ? ' ARM64' : ''}, ${t('zip')} (.zip)`;
    if (/^-linux/i.test(rest)) return `Linux${arm ? ' ARM64' : ''} (${ext})`;
    if (/^-macos/i.test(rest)) return `macOS ${arm ? 'Apple Silicon' : 'Intel'} (${ext})`;
    return rest;
  }

  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };

  let releases = null;
  let failed = false;

  function render() {
    box.textContent = '';
    if (failed) { box.appendChild(el('p', 'note', t('error'))); return; }
    if (!releases) return;
    const prefix = app ? (app.file + '-').toLowerCase() : null;
    const found = releases.filter((r) => !r.draft).map((release) => ({
      release,
      files: prefix ? (release.assets || []).filter((a) => a.name.toLowerCase().startsWith(prefix)) : [],
    })).filter((v) => v.files.length);
    if (!found.length) { box.appendChild(el('p', 'note', t('none'))); return; }
    const latest = found.find((v) => !v.release.prerelease);
    found.forEach((v) => {
      const details = el('details', 'version');
      details.open = v === (latest || found[0]);
      const summary = el('summary');
      summary.appendChild(el('strong', '', v.release.tag_name));
      if (v === latest) summary.appendChild(el('span', 'soon', t('latest')));
      if (v.release.prerelease) summary.appendChild(el('span', 'soon', t('pre')));
      if (v.release.published_at) {
        summary.appendChild(el('span', 'version-date', new Date(v.release.published_at).toLocaleDateString(lang(), { year: 'numeric', month: 'long', day: 'numeric' })));
      }
      details.appendChild(summary);
      const list = el('div', 'version-files');
      v.files.forEach((file) => {
        const link = el('a', 'version-file md-ripple', label(file.name.slice(app.file.length)));
        link.href = file.browser_download_url;
        link.title = file.name;
        list.appendChild(link);
      });
      details.appendChild(list);
      box.appendChild(details);
    });
  }

  (window.ghData ? ghData.get() : Promise.reject(new Error('no loader')))
    .then((d) => { releases = d.releases; render(); })
    .catch(() => { failed = true; render(); });
  if (window.i18n) i18n.onChange(render);
})();
