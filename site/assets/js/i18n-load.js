// Loads the two dictionaries of the site. Must stay a plain blocking <script> placed right before
// js/i18n.js: document.write puts the dictionaries in front of it.
(function () {
  var LANGS = { fr: 'Français', en: 'English' };
  window.I18N_LANGS = LANGS;
  var base = (document.currentScript && document.currentScript.src || '').replace(/assets\/js\/i18n-load\.js.*$/, '');
  window.I18N_BASE = base + 'i18n/';

  function detect() {
    try {
      var saved = localStorage.getItem('lang');
      if (saved && LANGS[saved]) return saved;
    } catch (e) {}
    var prefs = navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language || ''];
    for (var i = 0; i < prefs.length; i++) {
      var code = String(prefs[i]).slice(0, 2).toLowerCase();
      if (LANGS[code]) return code;
    }
    return 'en';
  }

  var need = ['fr', 'en'];
  var mine = detect();
  if (need.indexOf(mine) < 0) need.push(mine);
  for (var j = 0; j < need.length; j++) {
    document.write('<script src="' + window.I18N_BASE + need[j] + '.js"><\/script>');
  }
})();
