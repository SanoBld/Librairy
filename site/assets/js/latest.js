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
    const en = window.i18n && i18n.lang === 'en';
    const date = new Date(found.published_at).toLocaleDateString(en ? 'en' : 'fr', { year: 'numeric', month: 'long', day: 'numeric' });
    line.textContent = `Version ${found.tag_name.replace(/^v/, '')} · ${date}`;
    line.hidden = false;
  }

  ghData.get().then((d) => {
    found = d.releases.find((r) => !r.draft && !r.prerelease &&
      (!app || (r.assets || []).some((a) => a.name.toLowerCase().startsWith((app.file + '-').toLowerCase())))) || null;
    render();
  }).catch(() => {});
  if (window.i18n) i18n.onChange(render);
})();
