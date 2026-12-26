// Follows a trip shared from Map: the phone itself sends its position to this page, over an encrypted direct link.
(function () {
  var fr = !/^en/i.test(navigator.language) && /^fr/i.test(navigator.language || 'fr');
  var T = fr
    ? { wait: 'Connexion…', live: 'En direct', lost: 'Connexion perdue, nouvel essai…', end: 'Trajet terminé', gone: 'Ce partage est terminé ou injoignable', arrive: 'Arrivée vers ', left: ' restants', to: 'Vers ', beta: 'Fonction en test : la connexion peut échouer ou couper selon le réseau.' }
    : { wait: 'Connecting…', live: 'Live', lost: 'Connection lost, trying again…', end: 'Trip over', gone: 'This share is over or cannot be reached', arrive: 'Arriving around ', left: ' to go', to: 'To ', beta: 'Feature in testing: the connection may fail or drop on some networks.' };
  function $(id) { return document.getElementById(id); }
  function state(text) { $('state').textContent = text; }
  $('beta').textContent = T.beta;
  state(T.wait);
  var id = location.hash.slice(1);
  if (!/^map-[0-9a-f]{32}$/.test(id)) { state(T.gone); return; }

  var map = null, marker = null, route = null, ready = false, first = true, over = false, tries = 0, heard = 0;
  try {
    map = new maplibregl.Map({ container: 'map', style: 'https://tiles.openfreemap.org/styles/liberty', center: [2.4, 46.6], zoom: 5, attributionControl: false });
    // At the top: the card holds the bottom
    map.addControl(new maplibregl.AttributionControl({ compact: true }), 'top-right');
    map.setPadding({ top: 0, right: 0, left: 0, bottom: 190 });
    map.on('load', function () { ready = true; draw(); });
  } catch (e) { /* No WebGL: the card alone still tells */ }

  function draw() {
    if (!ready || !route) return;
    var data = { type: 'Feature', geometry: { type: 'LineString', coordinates: route } };
    if (map.getSource('route')) { map.getSource('route').setData(data); return; }
    map.addSource('route', { type: 'geojson', data: data });
    map.addLayer({ id: 'route', type: 'line', source: 'route', paint: { 'line-color': '#4a5c92', 'line-width': 6 }, layout: { 'line-cap': 'round', 'line-join': 'round' } });
  }

  function show(m) {
    if (m.t === 'route') { route = m.points; draw(); return; }
    if (m.t === 'end') { over = true; state(T.end); $('eta').textContent = ''; return; }
    if (m.t !== 'pos') return;
    heard = Date.now();
    state(T.live);
    $('eta').textContent = T.arrive + new Date(m.eta).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    $('more').textContent = T.to + m.to + ' · ' + (m.left >= 1000 ? (m.left / 1000).toLocaleString(undefined, { maximumFractionDigits: 1 }) + ' km' : Math.round(m.left) + ' m') + T.left;
    // The speed and the road one is on, on one line
    $('now').textContent = [m.speed, m.road].filter(Boolean).join(' · ');
    if (!map) return;
    var at = [m.lon, m.lat];
    if (!marker) {
      var dot = document.createElement('div');
      dot.className = 'me';
      marker = new maplibregl.Marker({ element: dot }).setLngLat(at).addTo(map);
      shown = at;
    } else glide(at);
    if (first) { map.jumpTo({ center: at, zoom: 14 }); first = false; } else map.easeTo({ center: at, duration: 2000, easing: function (t) { return t; } });
  }

  // From one position to the next without a jump: the way takes as long as the wait before it
  var shown = null, last = 0, frame = 0;
  function glide(to) {
    var from = shown, start = performance.now();
    var far = Math.abs(to[0] - from[0]) + Math.abs(to[1] - from[1]) > 0.008;
    var time = far ? 0 : Math.max(300, Math.min(last ? start - last : 2000, 4000));
    last = start;
    cancelAnimationFrame(frame);
    (function step(now) {
      var t = time ? Math.max(0, Math.min((now - start) / time, 1)) : 1;
      shown = [from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t];
      marker.setLngLat(shown);
      if (t < 1) frame = requestAnimationFrame(step);
    })(start);
  }

  var peer = new Peer();
  function join() {
    if (over) return;
    var link = peer.connect(id, { reliable: true });
    var opened = false;
    link.on('open', function () { opened = true; tries = 0; });
    link.on('data', function (text) { try { show(JSON.parse(text)); } catch (e) {} });
    link.on('close', function () { again(); });
    setTimeout(function () { if (!opened) { link.close(); again(); } }, 12000);
  }
  var waiting = false;
  function again() {
    if (over || waiting) return;
    waiting = true;
    tries++;
    state(tries > 5 ? T.gone : T.lost);
    setTimeout(function () { waiting = false; join(); }, Math.min(3000 * tries, 20000));
  }
  peer.on('open', join);
  peer.on('error', function () { again(); });
  // The phone went silent without closing: said, rather than a frozen dot passing for live
  setInterval(function () { if (!over && heard && Date.now() - heard > 20000) state(T.lost); }, 5000);
})();
