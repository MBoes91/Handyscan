/* Handyscan-App: Verbindung zwischen Web-App und Android.
   Wird vor allen Skripten der Seite eingefügt. Die Web-App selbst bleibt unverändert. */
(function () {
  if (window.__handyscanApp) return;
  var N = window.HandyscanAndroid;
  if (!N) return;
  window.__handyscanApp = true;

  // OpenCV aus der App laden statt aus dem Netz (läuft auch offline)
  window.CV_SRC = 'https://appassets.androidplatform.net/assets/www/opencv.js';

  // Die Web-App fordert beim Zusammensetzen eine Bildschirmsperre an und gibt sie danach frei.
  // In der App startet das stattdessen den Hintergrunddienst, der die Arbeit am Leben hält.
  var held = 0;
  function sentinel() {
    var ls = [];
    var s = {
      type: 'screen', released: false, onrelease: null,
      addEventListener: function (t, f) { if (t === 'release') ls.push(f); },
      removeEventListener: function (t, f) { var i = ls.indexOf(f); if (i >= 0) ls.splice(i, 1); },
      release: function () {
        if (s.released) return Promise.resolve();
        s.released = true; held = Math.max(0, held - 1);
        if (!held) N.setBusy(false);
        ls.forEach(function (f) { try { f({ type: 'release' }); } catch (e) {} });
        if (s.onrelease) try { s.onrelease({ type: 'release' }); } catch (e) {}
        return Promise.resolve();
      }
    };
    return s;
  }
  try {
    Object.defineProperty(navigator, 'wakeLock', {
      configurable: true,
      value: { request: function () { held++; N.setBusy(true); return Promise.resolve(sentinel()); } }
    });
  } catch (e) {}

  // Speichern: Datei in Stücken an Android geben, landet in Downloads/Handyscan
  function b64(u8) {
    var s = '', CH = 0x8000;
    for (var i = 0; i < u8.length; i += CH) s += String.fromCharCode.apply(null, u8.subarray(i, i + CH));
    return btoa(s);
  }
  var downloads = {
    save: function (o) {
      var data = o.data instanceof Blob ? o.data : new Blob([o.data]);
      return data.arrayBuffer().then(function (buf) {
        var u8 = new Uint8Array(buf), id = N.saveBegin(o.filename || 'Scan');
        if (!id) throw new Error('Speichern nicht möglich');
        var STEP = 768 * 1024;
        for (var i = 0; i < u8.length; i += STEP) {
          if (!N.saveChunk(id, b64(u8.subarray(i, i + STEP)))) throw new Error('Speichern fehlgeschlagen');
        }
        var r = N.saveEnd(id);
        if (!r) throw new Error('Speichern fehlgeschlagen');
        return r;
      });
    }
  };
  window.claude = window.claude || {};
  window.claude.use = function (name) {
    return name === 'downloads' ? Promise.resolve(downloads) : Promise.reject(new Error('nicht verfügbar'));
  };

  // Fortschritt in die Benachrichtigung spiegeln, Hinweistext an die App anpassen
  function hook() {
    // #st2 + #pb: Zusammensetzen, #st3: Scan erstellen (ohne Balken)
    var pb = document.getElementById('pb'), cur = null, last = 0, timer = null;
    var send = function () {
      timer = null; last = Date.now();
      if (!cur) return;
      var p = (cur.id === 'st2' && pb) ? parseFloat(pb.style.width) : NaN;
      N.progress(cur.textContent || '', isNaN(p) ? -1 : Math.round(p));
    };
    var watch = function (el) {
      if (!el) return;
      new MutationObserver(function () {
        cur = el;
        if (!timer) timer = setTimeout(send, Math.max(0, 1000 - (Date.now() - last)));
      }).observe(el, { childList: true, characterData: true, subtree: true });
    };
    watch(document.getElementById('st2'));
    watch(document.getElementById('st3'));
    if (pb) new MutationObserver(function () {
      cur = document.getElementById('st2');
      if (!timer) timer = setTimeout(send, Math.max(0, 1000 - (Date.now() - last)));
    }).observe(pb, { attributes: true, attributeFilter: ['style'] });
    var lis = document.querySelectorAll('li');
    for (var i = 0; i < lis.length; i++) {
      if (/auf der Seite bleiben/.test(lis[i].textContent)) {
        lis[i].textContent = 'Das Zusammensetzen läuft in der App auch weiter, wenn du sie verlässt oder der Bildschirm ausgeht. Den Stand siehst du in der Benachrichtigung.';
      }
    }
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', hook);
  else hook();
})();
