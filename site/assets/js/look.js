// Look of the site: "nothing" (black, white, dots) or "material" (colour, round shapes), as in the apps.
(function () {
  const root = document.documentElement;
  const btn = document.getElementById('look-toggle');
  if (!btn) return;
  const paint = () => {
    const next = root.dataset.look === 'nothing' ? 'Material' : 'Nothing';
    btn.textContent = next;
    const label = (window.i18n && i18n.lang === 'en' ? 'Switch to the style ' : 'Passer au style ') + next;
    btn.setAttribute('aria-label', label);
    btn.title = label;
  };
  btn.addEventListener('click', () => {
    root.dataset.look = root.dataset.look === 'nothing' ? 'material' : 'nothing';
    try { localStorage.setItem('look', root.dataset.look); } catch (e) {}
    paint();
  });
  if (window.i18n) i18n.onChange(paint);
  paint();
})();
