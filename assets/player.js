// Runs in the page. When a video first plays, go full screen.
// Browsers allow that only right after a key press, so ask the app to send one (F12).
(function () {
  if (window.__lawnSeat) return;
  window.__lawnSeat = true;
  var waiting = null;
  document.addEventListener('playing', function (e) { started(e.target); }, true);
  function started(video) {
    // Once per video element: after Back leaves full screen, stay out of it.
    if (video.tagName !== 'VIDEO' || video.__tvSeen || !video.videoWidth) return;
    video.__tvSeen = true;
    if (document.fullscreenElement) return;
    waiting = video;
    console.log('lawn-seat:fullscreen');
  }
  window.addEventListener('keydown', function (e) {
    if (e.key !== 'F12' || !waiting) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    var video = waiting;
    waiting = null;
    // The player's own full screen button keeps its controls. Without one, enlarge the video's box.
    var button = null, box = video.parentElement;
    for (var up = box, i = 0; up && up !== document.body && i < 6 && !button; up = up.parentElement, i++) {
      button = up.querySelector('button[class*="fullscreen" i],button[aria-label*="fullscreen" i],' +
        'button[aria-label*="full screen" i],button[title*="full screen" i]');
    }
    if (button) button.click();
    else if (video.controls || !box) video.requestFullscreen();
    else box.requestFullscreen();
  }, true);
  // One may have started before this script arrived.
  [].forEach.call(document.querySelectorAll('video'), function (v) { if (!v.paused) started(v); });
})();
