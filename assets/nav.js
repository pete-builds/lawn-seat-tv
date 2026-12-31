// Moves a highlight between the page's buttons for the remote. The app draws the
// box and does the tapping: this file only picks targets and reports where they are.
(function () {
  if (window.__tvNav) return;
  // The browser marks the focused button in orange. Match the app's blue instead.
  try {
    var look = new CSSStyleSheet();
    look.replaceSync(':focus{outline-color:#8fb8ff!important}:fullscreen{outline:none!important}');
    document.adoptedStyleSheets = document.adoptedStyleSheets.concat(look);
  } catch (e) { /* an older browser keeps its own color */ }
  var current = null;
  var last = null; // where the box was, for when the page replaces that button
  var CONTROLS = 'a[href],button,input,select,textarea,summary,[role=button],[role=link],[role=tab],' +
    '[role=menuitem],[role=option],[role=checkbox],[role=switch],[role=radio]';
  // Tapping the middle of these jumps the video or covers the whole picture.
  // The bmpui names belong to Bitmovin's widely used web player.
  var SKIP = '.bmpui-ui-seekbar,.bmpui-ui-volumeslider,.bmpui-ui-playbacktoggle-overlay,' +
    '.bmpui-ui-hugeplaybacktogglebutton,.bmpui-ui-clickoverlay';

  // "Show password", beside the password box in use. It hides the password again when the form is
  // sent or another box is chosen.
  var secret = null;
  var peek = document.createElement('button');
  peek.type = 'button';
  peek.style.cssText = 'all:initial;position:fixed;z-index:2147483647;display:none;box-sizing:border-box;' +
    'width:150px;height:36px;border-radius:8px;background:#1d2a44;color:#fff;font:15px sans-serif;' +
    'text-align:center;cursor:pointer';

  function mask(hidden) {
    if (secret) secret.type = hidden ? 'password' : 'text';
    placePeek();
  }

  function placePeek() {
    var r = secret && secret.isConnected ? secret.getBoundingClientRect() : null;
    var show = !!r && r.width > 0 && !document.fullscreenElement;
    peek.style.display = show ? 'block' : 'none';
    if (!show) return;
    peek.textContent = secret.type === 'password' ? 'Show password' : 'Hide password';
    var beside = r.right + 158 < innerWidth;
    peek.style.left = (beside ? r.right + 8 : r.right - 150) + 'px';
    peek.style.top = (beside ? (r.top + r.bottom) / 2 - 18 : r.bottom + 4) + 'px';
  }

  function chosen(el) {
    if (!el || el === secret || el === peek) return;
    if (secret) mask(true);
    if (!el.matches || !el.matches('input[type=password]')) return;
    secret = el;
    // A modal dialog covers everything outside it.
    (el.closest('dialog') || document.documentElement).appendChild(peek);
    placePeek();
  }

  ['pointerdown', 'mousedown', 'click'].forEach(function (type) {
    peek.addEventListener(type, function (e) {
      e.preventDefault(); // Keeps the cursor in the password box.
      e.stopPropagation();
      if (type === 'click') mask(secret.type === 'text');
    });
  });
  document.addEventListener('focusin', function (e) { chosen(e.target); }, true);
  document.addEventListener('submit', function () { mask(true); }, true);
  document.addEventListener('visibilitychange', function () { mask(true); });
  addEventListener('scroll', placePeek, true);
  addEventListener('resize', placePeek);
  chosen(document.activeElement);

  function onScreen(r) {
    return r.right > 4 && r.bottom > 4 && r.left < innerWidth - 4 && r.top < innerHeight - 4;
  }

  // The visible part of an element, so the tap lands on it.
  function clip(r) {
    var left = Math.max(0, r.left), top = Math.max(0, r.top);
    return { left: left, top: top, right: Math.min(innerWidth, r.right), bottom: Math.min(innerHeight, r.bottom) };
  }

  function reachable(el, r) {
    var c = clip(r);
    var hit = document.elementFromPoint((c.left + c.right) / 2, (c.top + c.bottom) / 2);
    return !!hit && (el.contains(hit) || (hit.contains(el) && hit.contains(el.parentElement) && hit === el.parentElement));
  }

  function usable(el) {
    if (!el.isConnected || el.disabled || el.type === 'hidden' || el.closest(SKIP)) return null;
    var r = el.getBoundingClientRect();
    if (r.width < 8 || r.height < 8 || r.width * r.height > innerWidth * innerHeight * 0.6) return null;
    var style = getComputedStyle(el);
    if (style.visibility === 'hidden' || style.pointerEvents === 'none') return null;
    if (onScreen(r)) return reachable(el, r) ? r : null;
    // Just off screen: allowed, and scrolled into view when chosen.
    var near = r.bottom > -innerHeight && r.top < innerHeight * 2 && r.right > -innerWidth && r.left < innerWidth * 2;
    return near ? r : null;
  }

  function scope() {
    if (document.fullscreenElement) return document.fullscreenElement;
    var middle = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
    var modal = middle && middle.closest('[role=dialog],dialog,#modals > *');
    return modal || document;
  }

  function targets() {
    var root = scope(), found = [];
    root.querySelectorAll('*').forEach(function (el) {
      var control = el.matches(CONTROLS);
      if (!control) {
        // Pages also make plain boxes clickable. Take the outermost one with a hand cursor.
        if (getComputedStyle(el).cursor !== 'pointer') return;
        if (el.parentElement && getComputedStyle(el.parentElement).cursor === 'pointer') return;
        if (el.querySelector(CONTROLS)) return;
      }
      var r = usable(el);
      if (r) found.push({ el: el, r: r });
    });
    var extra = !root.contains(peek) && usable(peek);
    if (extra) found.push({ el: peek, r: extra });
    return found;
  }

  function gap(a1, a2, b1, b2) { return Math.max(0, b1 - a2, a1 - b2); }

  function best(from, dir, list) {
    var fx = (from.left + from.right) / 2, fy = (from.top + from.bottom) / 2, pick = null, low = Infinity;
    list.forEach(function (t) {
      if (t.el === current) return;
      var r = t.r, x = (r.left + r.right) / 2, y = (r.top + r.bottom) / 2, along, across, off;
      if (dir === 'left' || dir === 'right') {
        if (dir === 'right' ? x <= fx + 2 : x >= fx - 2) return;
        along = dir === 'right' ? r.left - from.right : from.left - r.right;
        across = gap(from.top, from.bottom, r.top, r.bottom);
        off = Math.abs(y - fy);
        if (across > Math.abs(x - fx)) return;
      } else {
        if (dir === 'down' ? y <= fy + 2 : y >= fy - 2) return;
        along = dir === 'down' ? r.top - from.bottom : from.top - r.bottom;
        across = gap(from.left, from.right, r.left, r.right);
        off = Math.abs(x - fx);
      }
      if (along < -Math.min(r.right - r.left, r.bottom - r.top) / 2) return;
      var score = Math.max(0, along) + across * 2 + off * 0.2;
      if (score < low) { low = score; pick = t.el; }
    });
    return pick;
  }

  function first(list) {
    var play = list.filter(function (t) { return t.el.matches('.bmpui-ui-playbacktogglebutton'); })[0];
    if (document.fullscreenElement && play) return play.el;
    var from = last || { left: innerWidth / 2, right: innerWidth / 2, top: innerHeight / 2, bottom: innerHeight / 2 };
    var x = (from.left + from.right) / 2, y = (from.top + from.bottom) / 2, pick = null, low = Infinity;
    list.forEach(function (t) {
      if (!onScreen(t.r)) return;
      var d = Math.hypot((t.r.left + t.r.right) / 2 - x, (t.r.top + t.r.bottom) / 2 - y);
      if (d < low) { low = d; pick = t.el; }
    });
    return pick;
  }

  // Keeps the video controls showing while the box is on them.
  function wake() {
    var full = document.fullscreenElement;
    var ui = full && (full.querySelector('.bmpui-ui-uicontainer') || full);
    if (ui) ui.dispatchEvent(new MouseEvent('mousemove', { bubbles: true, clientX: innerWidth / 2, clientY: innerHeight / 2 }));
  }

  // The box in screen pixels as "left,top,right,bottom", or "" when there is none.
  function where() {
    var r = current && usable(current);
    if (!r || !onScreen(r)) { current = null; return ''; }
    if (document.fullscreenElement && !document.fullscreenElement.contains(current)) { current = null; return ''; }
    last = clip(r);
    var s = devicePixelRatio * (window.visualViewport ? visualViewport.scale : 1);
    return [last.left * s, last.top * s, last.right * s, last.bottom * s].join(',');
  }

  // The video in use: the full screen one, else the one playing, else the last one that played.
  var played = null;
  document.addEventListener('playing', function (e) { played = e.target; }, true);
  function media() {
    var full = document.fullscreenElement;
    var all = [].slice.call(document.querySelectorAll('video,audio'));
    var inside = all.filter(function (m) { return full && full.contains(m); });
    if (inside.length) all = inside;
    return all.filter(function (m) { return !m.paused; })[0] || (all.indexOf(played) >= 0 ? played : all[0]);
  }

  window.__tvNav = {
    media: media,
    playing: function () { var v = media(); return !!v && !v.paused && v.readyState > 2; },
    where: function (keep) { if (keep) wake(); return where(); },
    clear: function () { current = null; },
    // True while a password is typed but not sent, so that Back can ask first.
    unsent: function () {
      return [].some.call(document.querySelectorAll('input[type=password]'), function (p) { return !!p.value; }) ||
        !!secret && secret.isConnected && !!secret.value;
    },
    // Returns the new box, or "edge" when nothing is further that way.
    move: function (dir) {
      wake();
      var here = where();
      var list = targets();
      var next = here ? best(last, dir, list) : first(list);
      if (!next) return here ? 'edge' : '';
      current = next;
      var r = next.getBoundingClientRect();
      if (r.top < 0 || r.left < 0 || r.bottom > innerHeight || r.right > innerWidth) {
        next.scrollIntoView({ block: 'center', inline: 'center', behavior: 'instant' });
      }
      return where();
    },
    skip: function (dir) {
      var v = media();
      if (v) v.currentTime = Math.max(0, v.currentTime + dir * 10);
    }
  };
})();
