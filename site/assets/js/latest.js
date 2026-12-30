// The version offered now, under the download buttons: the latest stable one, or on the page of an
// app (data-latest="<id>") the latest stable one that has files for it.
(function () {
  const line = document.querySelector('[data-latest]');
  if (!line || !window.ghData) return;
  const app = (window.SUITE_APPS || []).find((a) => a.id === line.dataset.latest);
  if (line.dataset.latest && !app) return;
  let found = null;

  function render() {
    if (!found) return;
    const lang = window.i18n ? i18n.lang : 'fr';
    const date = new Date(found.published_at).toLocaleDateString(lang, { year: 'numeric', month: 'long', day: 'numeric' });
    line.textContent = `${window.i18n ? i18n.t('vr.version') : 'Version'} ${ghData.versionOf(found.tag_name)} · ${date}`;
    line.hidden = false;
  }

  ghData.get().then((d) => {
    found = app ? ghData.releaseFor(d.releases, app.file) : d.releases.find((r) => !r.draft && !r.prerelease) || null;
    render();
  }).catch(() => {});
  if (window.i18n) i18n.onChange(render);
})();
