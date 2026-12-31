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

  // "Show password", at the password box in use. The password is hidden again when it is sent,
  // when the remote or the cursor moves on, and when its box goes away.
  var secret = null;
  var revealed = false; // shown by our button, so ours to hide again
  var edited = new WeakSet(); // password boxes typed in and not sent
  var watch = 0;
  var peek = document.createElement('button');
  peek.type = 'button';
  peek.style.cssText = 'all:initial;position:fixed;z-index:2147483647;display:none;box-sizing:border-box;' +
    'width:150px;height:36px;border-radius:8px;background:#1d2a44;color:#fff;font:15px sans-serif;' +
    'text-align:center;cursor:pointer';

  function conceal() {
    if (revealed && secret.type === 'text') secret.type = 'password';
    revealed = false;
  }

  function mask() {
    conceal();
    placePeek();
  }

  // Beside the box, and only where that covers nothing else to press.
  function placePeek() {
    peek.style.display = 'none'; // Out of the way while looking at what is there.
    if (!secret) return;
    if (!secret.isConnected) {
      clearInterval(watch);
      conceal();
      secret = null;
      return;
    }
    var r = usable(secret);
    if (!r || !onScreen(r) || document.fullscreenElement) return conceal();
    var left = r.right + 8, top = (r.top + r.bottom) / 2 - 18;
    var taken = left + 150 > innerWidth || [].some.call(document.querySelectorAll('*'), function (el) {
      var o = el.getBoundingClientRect();
      return el !== peek && !el.contains(secret) && o.width > 0 && o.left < left + 150 && o.right > left && o.top < top + 36 && o.bottom > top &&
        getComputedStyle(el).visibility !== 'hidden' &&
        (el.matches(CONTROLS) || getComputedStyle(el).cursor === 'pointer');
    });
    if (taken) return conceal();
    peek.textContent = secret.type === 'password' ? 'Show password' : 'Hide password';
    peek.style.left = left + 'px';
    peek.style.top = top + 'px';
    peek.style.display = 'block';
    // In a dialog moved by a transform, "fixed" counts from the dialog. Make up the difference.
    var at = peek.getBoundingClientRect();
    peek.style.left = 2 * left - at.left + 'px';
    peek.style.top = 2 * top - at.top + 'px';
  }

  function chosen(el) {
    if (!el || el === secret || el === peek) return;
    mask();
    if (!el.matches || !el.matches('input[type=password]')) return;
    secret = el;
    // A modal dialog covers everything outside it.
    (el.closest('dialog') || document.documentElement).appendChild(peek);
    clearInterval(watch);
    watch = setInterval(placePeek, 300); // Pages hide and move their forms without a word.
    placePeek();
  }

  ['pointerdown', 'mousedown', 'click'].forEach(function (type) {
    peek.addEventListener(type, function (e) {
      e.preventDefault(); // Keeps the cursor in the password box.
      e.stopPropagation();
      if (type !== 'click' || !secret) return;
      revealed = secret.type === 'password';
      secret.type = revealed ? 'text' : 'password';
      placePeek();
    });
  });
  document.addEventListener('focusin', function (e) { chosen(e.target); }, true);
  document.addEventListener('input', function (e) {
    if (e.target === secret || e.target.type === 'password') edited.add(e.target);
  }, true);
  document.addEventListener('submit', function (e) {
    [].forEach.call(e.target.elements, function (el) { edited.delete(el); });
    mask();
  }, true);
  document.addEventListener('visibilitychange', mask);
  addEventListener('popstate', mask);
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
    // True while a typed password is on the page and no form was sent, so that Back can ask first.
    unsent: function () {
      return [].some.call(document.querySelectorAll('input'), function (el) {
        return edited.has(el) && !!el.value && !!usable(el);
      });
    },
    // Returns the new box, or "edge" when nothing is further that way.
    move: function (dir) {
      wake();
      // The keyboard takes the box away. Go on from the password box it was typing in.
      var resume = !where() && !!secret && document.activeElement === secret;
      if (resume) current = secret;
      var here = where();
      var list = targets();
      var next = here ? best(last, dir, list) : first(list);
      if (here && current === secret && dir === 'right' && usable(peek)) next = peek;
      if (here && current === peek && dir === 'left') next = secret;
      if (!next) return here && !resume ? 'edge' : here;
      if (next !== secret && next !== peek) mask();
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
