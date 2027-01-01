package com.zobaer53.zedmovies.ui.webview

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject

/**
 * Allowed origin rules for WebMessageListener and DocumentStartScript: the site and the mirrors
 * it redirects to. Origin rules can't wildcard a TLD, so a mirror on a TLD missing here gets no
 * bridge and no document-start script (no early ad-script lock) at all.
 */
val STREAM_ALLOWED_ORIGIN_RULES: Set<String> =
    setOf(STREAM_BASE_URL) + listOf("cc", "com", "xyz", "to", "net", "app").flatMap { tld ->
        listOf("https://$STREAM_SITE_NAME.$tld", "https://*.$STREAM_SITE_NAME.$tld")
    }

private val STREAM_WELCOME_SEEN_KEY = "${STREAM_SITE_NAME}_welcome_seen"

/** Server 2's own origin, with and without `www.`; empty when it isn't configured. */
val ALT_STREAM_ALLOWED_ORIGIN_RULES: Set<String> = ALT_STREAM_HOSTS.map { "https://$it" }.toSet()

/** The JS object the stream site's pages post its resume data to (see [STREAM_DOCUMENT_START_SCRIPT]). */
const val STREAM_BRIDGE_NAME = "NoFlixBridge"

// Services a player page may load scripts from besides its own site: Cloudflare's check and
// Google's Cast SDK (the player's Cast button).
private val SCRIPT_SERVICES = listOf("https://challenges.cloudflare.com", "https://www.gstatic.com")

private fun scriptPolicy(sources: Collection<String>): String =
    (listOf("script-src", "'self'", "'unsafe-inline'", "'unsafe-eval'", "blob:") + sources + SCRIPT_SERVICES)
        .joinToString(" ") + "; worker-src 'self' blob:"

/**
 * The only places a stream-site page may load scripts from. The site's own code injects
 * ad-network loaders from CDN and throwaway domains (pop-up "win" banners, floating ads), and
 * filter lists can't keep up with names that change, so every other script is refused. Only
 * scripts are limited: the video, its data and the player frames are not.
 */
internal val STREAM_SCRIPT_POLICY: String = scriptPolicy(STREAM_ALLOWED_ORIGIN_RULES)

/** Server 2's pages: its own scripts and the same two services. Its analytics script is refused. */
internal val ALT_STREAM_SCRIPT_POLICY: String = scriptPolicy(ALT_STREAM_ALLOWED_ORIGIN_RULES)

/**
 * The same for the other companies' players the site embeds in a frame (its backup server),
 * which load their own ad scripts: their own domain's scripts only.
 */
internal val PLAYER_FRAME_SCRIPT_POLICY: String = scriptPolicy(emptyList())

// Declares nfxScriptPolicy(), which adds [policy] to the page as a <meta> tag, which the browser
// enforces for every script loaded from then on. It returns false while the page has no <head>.
private fun scriptPolicyFunction(policy: String) = """
function nfxScriptPolicy() {
  if (!document.head) return false;
  if (!document.getElementById('nfx-csp')) {
    var meta = document.createElement('meta');
    meta.id = 'nfx-csp';
    meta.httpEquiv = 'Content-Security-Policy';
    meta.content = ${Json.encodeToString(policy)};
    document.head.insertBefore(meta, document.head.firstChild);
    // .maestro/run.sh looks for this line in logcat.
    console.log('NoFlix script policy applied');
  }
  return true;
}
"""

// Adds the policy as soon as the document has a <head>, before any of its scripts can add more.
private fun lockScriptsAtStart(policy: String) = scriptPolicyFunction(policy) + """
if (!nfxScriptPolicy()) {
  new MutationObserver(function (changes, observer) {
    if (nfxScriptPolicy()) observer.disconnect();
  }).observe(document, { childList: true, subtree: true });
}
"""

/**
 * Runs at the start of every frame of every origin and locks down the ones that aren't the
 * stream site's (those are handled by [STREAM_DOCUMENT_START_SCRIPT]).
 */
val PLAYER_FRAME_DOCUMENT_START_SCRIPT = playerFrameScript(STREAM_ALLOWED_ORIGIN_RULES)

/** The same while Server 2 plays, whose own frames are the ones left out. */
val ALT_PLAYER_FRAME_DOCUMENT_START_SCRIPT = playerFrameScript(ALT_STREAM_ALLOWED_ORIGIN_RULES)

private fun playerFrameScript(siteRules: Set<String>) = """
(function () {
  if (window.top === window || !/^https?:$/.test(location.protocol)) return;
  var site = ${Json.encodeToString(siteRules.toList())}.some(function (rule) {
    var i = rule.indexOf('://*.');
    return i < 0 ? location.origin === rule
      : location.protocol === rule.slice(0, i + 1) && location.hostname.endsWith(rule.slice(i + 4));
  });
  if (site) return;
  ${lockScriptsAtStart(PLAYER_FRAME_SCRIPT_POLICY)}
})();
"""

// Declares notifyPlaybackActive(video), which tells the app that a video is really playing.
private val NOTIFY_PLAYBACK_ACTIVE_FUNCTION = """
  var lastPlaybackActive = 0;
  function notifyPlaybackActive(video) {
    // timeupdate fires several times a second: the app needs no more than one report in 5 s.
    if (Date.now() - lastPlaybackActive < 5000) return;
    if (!video || video.tagName !== 'VIDEO') return;
    var r = video.getBoundingClientRect();
    if (video.videoWidth > 0 && video.videoHeight > 0 && r.height > 50 && !video.paused && video.currentTime > 0) {
      try {
        var bridge = window.$STREAM_BRIDGE_NAME;
        if (bridge) {
          lastPlaybackActive = Date.now();
          bridge.postMessage(JSON.stringify({
            type: 'playback_active',
            videoWidth: video.videoWidth,
            videoHeight: video.videoHeight,
            renderedWidth: Math.round(r.width),
            renderedHeight: Math.round(r.height),
            currentTime: Math.round(video.currentTime * 10) / 10
          }));
        }
      } catch (e) {}
    }
  }
"""

// Runs in every stream-site frame before the site's own scripts.
// - Ad scripts are locked out (see STREAM_SCRIPT_POLICY) as soon as the page has a <head>.
// - The site's welcome popup reads its flag once, when its scripts start, so it has to be set
//   before they run (STREAM_PAGE_SCRIPT also sets it, but only after the page loads). The site
//   now reads it from sessionStorage; localStorage is kept for older builds of the site.
// - The top frame posts the site's resume data to the app whenever it changes. The player
//   saves progress to localStorage, which the top frame posts via the bridge. Posts are coalesced to one a second.
// - The top frame opens the site's watch-page links (/watch/<id>[/<s>/<e>], in-page route changes)
//   in the bare player (/embed/…) instead. The watch page wraps the player in the site's own
//   layout, where the player plays black or shifted down (#5, see streamPageAccess). The app checks the same
//   rule for every URL (streamPageAccess) in case a route change gets past this.

/**
 * A JS function declaration, `nfxPlayerUrl(url)`: the bare-player path for a link to the site's
 * watch page (`/watch/<id>[/<s>/<e>]`), or null for any other URL. It carries the resume position
 * the watch page would hand its player (`?t=`, from the site's saved progress), so the site's
 * "Continue" button still resumes. Only used on stream-site pages.
 */
internal val STREAM_PLAYER_URL_FUNCTION = """
function nfxPlayerUrl(url) {
  try {
    var target = new URL(String(url), location.href);
    var watch = target.pathname.match(/^\/watch\/(\d+)(?:\/(\d+)\/(\d+))?\/?$/);
    if (!watch || target.origin !== location.origin) return null;
    var params = new URLSearchParams(target.search);
    if (!params.has('t')) {
      var list = [];
      try { list = JSON.parse(localStorage.getItem('$STREAM_WATCH_PROGRESS_KEY') || '[]') || []; } catch (e) {}
      for (var i = 0; i < list.length; i++) {
        var it = list[i];
        if (!it || String(it.id) !== watch[1]) continue;
        var same = watch[2]
          ? it.mediaType === 'tv' && String(it.season) === watch[2] && String(it.episode) === watch[3]
          : it.mediaType !== 'tv';
        if (!same) continue;
        var t = Math.floor(Number(it.timestamp) || 0);
        if (!it.completed && t > 15) params.set('t', String(t));
        break;
      }
    }
    var query = params.toString();
    return '/embed/' + watch[1] + (watch[2] ? '/' + watch[2] + '/' + watch[3] : '') + (query ? '?' + query : '');
  } catch (e) {
    return null;
  }
}
"""

/**
 * JS run on a stream-site page that leaves it for the bare player of the watch page at [watchUrl],
 * with its resume position, or for [fallback] when that can't be worked out.
 */
internal fun streamOpenPlayerScript(watchUrl: String, fallback: String, replace: Boolean): String =
    "(function () {$STREAM_PLAYER_URL_FUNCTION location.${if (replace) "replace" else "assign"}(" +
        "nfxPlayerUrl(${JSONObject.quote(watchUrl)}) || ${JSONObject.quote(fallback)}); })()"

val STREAM_DOCUMENT_START_SCRIPT = """
(function () {
  ${lockScriptsAtStart(STREAM_SCRIPT_POLICY)}
  try {
    sessionStorage.setItem('$STREAM_WELCOME_SEEN_KEY', 'true');
    localStorage.setItem('$STREAM_WELCOME_SEEN_KEY', 'true');
    var p = location.pathname || '';
    if (p.indexOf('/watch/') === 0 || p.indexOf('/embed') === 0) {
      document.documentElement.classList.add('nfx-watch');
    }
  } catch (e) {}
  if (window.top !== window) return;
  $STREAM_PLAYER_URL_FUNCTION
  var leaving = false;
  ['pushState', 'replaceState'].forEach(function (m) {
    var original = history[m];
    history[m] = function (state, title, url) {
      // The router keeps rendering until the new page loads; ignore its history calls meanwhile.
      if (leaving) return;
      var embed = url != null ? nfxPlayerUrl(url) : null;
      if (embed) {
        leaving = true;
        if (m === 'pushState') location.assign(embed); else location.replace(embed);
        return;
      }
      return original.apply(this, arguments);
    };
  });
  var key = '$STREAM_WATCH_PROGRESS_KEY', last = null, timer = 0;
  function post() {
    timer = 0;
    try {
      var bridge = window.$STREAM_BRIDGE_NAME, value = localStorage.getItem(key);
      if (bridge && value && value !== last) { last = value; bridge.postMessage(value); }
    } catch (e) {}
  }
  function schedule() { if (!timer) timer = setTimeout(post, 1000); }
  window.addEventListener('storage', function (e) { if (e.key === key) schedule(); });
  window.addEventListener('$STREAM_SITE_NAME:progress_updated', schedule);
  window.addEventListener('load', schedule);
  window.addEventListener('pagehide', post);

  function recordVideoProgress(video) {
    if (!video || !video.duration || isNaN(video.duration)) return;
    var path = location.pathname || '';
    var epMatch = path.match(/\/(?:watch|embed(?:\/tv)?)\/(\d+)\/(\d+)\/(\d+)/);
    var movieMatch = !epMatch && path.match(/\/(?:watch|embed(?:\/movie)?)\/(\d+)/);
    if (!epMatch && !movieMatch) return;

    var mediaType = epMatch ? 'tv' : 'movie';
    var id = epMatch ? epMatch[1] : movieMatch[1];
    var season = epMatch ? parseInt(epMatch[2], 10) : undefined;
    var episode = epMatch ? parseInt(epMatch[3], 10) : undefined;
    var currentTime = video.currentTime || 0;
    var duration = video.duration || 0;
    var completed = duration > 0 && (currentTime / duration >= 0.92);

    try {
      var raw = localStorage.getItem(key);
      var list = raw ? JSON.parse(raw) : [];
      if (!Array.isArray(list)) list = [];

      var entryKey = mediaType === 'tv'
        ? ('tv:' + id + ':s' + (season || 1) + ':e' + (episode || 1))
        : ('movie:' + id);

      var entry = {
        mediaType: mediaType,
        id: id,
        timestamp: currentTime,
        duration: duration,
        completed: completed,
        updatedAt: Date.now()
      };
      if (season !== undefined) entry.season = season;
      if (episode !== undefined) entry.episode = episode;

      var filtered = list.filter(function (it) {
        if (!it || !it.id) return false;
        var k = it.mediaType === 'tv'
          ? ('tv:' + it.id + ':s' + (it.season || 1) + ':e' + (it.episode || 1))
          : ('movie:' + it.id);
        return k !== entryKey;
      });
      filtered.unshift(entry);
      localStorage.setItem(key, JSON.stringify(filtered.slice(0, 30)));
      schedule();
    } catch (e) {}
  }

$NOTIFY_PLAYBACK_ACTIVE_FUNCTION
  var lastRecord = 0;
  document.addEventListener('timeupdate', function (e) {
    if (e.target && e.target.tagName === 'VIDEO') {
      notifyPlaybackActive(e.target);
    }
    var now = Date.now();
    if (now - lastRecord < 3000) return;
    lastRecord = now;
    if (e.target && e.target.tagName === 'VIDEO') recordVideoProgress(e.target);
  }, true);
  document.addEventListener('playing', function (e) {
    if (e.target && e.target.tagName === 'VIDEO') {
      notifyPlaybackActive(e.target);
      recordVideoProgress(e.target);
    }
  }, true);
  document.addEventListener('pause', function (e) {
    if (e.target && e.target.tagName === 'VIDEO') recordVideoProgress(e.target);
  }, true);
  document.addEventListener('ended', function (e) {
    if (e.target && e.target.tagName === 'VIDEO') recordVideoProgress(e.target);
  }, true);
})();
"""

// Hides the site's logo header, bottom menu bar and footer, its seasonal pop-ups, the "Cast" and "More Like This"
// sections, the show page's "More like this" tab, and the player menu's wallet items (the last
// three tagged nfx-hidden by the script below). The menu bar is a floating dock since the site's
// late-2026 redesign (fixed, but no longer bottom-0); the app blocks the pages it leads to anyway.
// On /watch/ and /embed/ pages the player is stretched over the whole viewport so the video plays
// full screen, with explicit 100% height and fixed inset pinning rather than the site's vh-based
// h-screen (which collapses to 0 in a wrap-content WebView, see WebView.kt).
private const val STREAM_PAGE_CSS = """
header.sticky.top-0,
nav.fixed,
#root footer,
[data-testid^="holiday"],
.nfx-hidden { display: none !important; }

html.nfx-watch, html.nfx-watch body {
  width: 100% !important;
  height: 100% !important;
  position: fixed !important;
  inset: 0 !important;
  margin: 0 !important;
  padding: 0 !important;
  overflow: hidden !important;
  background: #000 !important;
}

html.nfx-watch #root,
html.nfx-watch #root > div,
html.nfx-watch .h-screen,
html.nfx-watch [class*="h-screen"] {
  width: 100% !important;
  height: 100% !important;
  min-height: 100% !important;
  max-height: 100% !important;
  overflow: hidden !important;
  background: #000 !important;
}

html.nfx-watch iframe[data-testid="player-iframe"] {
  position: fixed !important;
  inset: 0 !important;
  width: 100% !important;
  height: 100% !important;
  z-index: 2147483647 !important;
}
"""

// Idempotent: safe to run on every page callback. The site is a SPA, so route
// changes are tracked through history.pushState/replaceState and popstate.
val STREAM_PAGE_SCRIPT = """
(function () {
  ${scriptPolicyFunction(STREAM_SCRIPT_POLICY)}
  nfxScriptPolicy();
  try {
    sessionStorage.setItem('$STREAM_WELCOME_SEEN_KEY', 'true');
    localStorage.setItem('$STREAM_WELCOME_SEEN_KEY', 'true');
  } catch (e) {}
  var d = document;
  if (!d.getElementById('nfx-style')) {
    var s = d.createElement('style');
    s.id = 'nfx-style';
    s.textContent = ${Json.encodeToString(STREAM_PAGE_CSS)};
    (d.head || d.documentElement).appendChild(s);
  }
  function sync() {
    var p = location.pathname;
    d.documentElement.classList.toggle('nfx-watch', p.indexOf('/watch/') === 0 || p.indexOf('/embed') === 0);
  }
  // These sections and menu items have no stable class names, so they are matched by text.
  // The player's settings menu offers a token-gated "Download" and a "Connect Wallet" login,
  // neither of which works in the app.
  function hideSections() {
    d.querySelectorAll('section h2, section h3').forEach(function (h) {
      if (/^(Cast\b|More Like This)/i.test(h.textContent.trim())) {
        h.closest('section').classList.add('nfx-hidden');
      }
    });
    // Its recommendations lead to other titles, which the player doesn't open.
    d.querySelectorAll('button').forEach(function (b) {
      if (/^More like this$/i.test(b.textContent.trim())) b.classList.add('nfx-hidden');
    });
    d.querySelectorAll('[role="menuitem"]').forEach(function (item) {
      var label = item.querySelector('span');
      if (label && /^(Download|Connect Wallet)$/i.test(label.textContent.trim())) {
        item.classList.add('nfx-hidden');
      }
    });
    // Fallback for the welcome popup if the site stops honouring the flag set above: press its
    // "Continue" button, which closes it and records the dismissal like a user tap would.
    var welcome = d.querySelector('[data-testid="welcome-modal"] [data-testid="welcome-continue-btn"]');
    if (welcome) welcome.click();
    // Seasonal pop-ups (a "holiday greeting" over the whole page that blocks every tap and
    // looks like a page that never finishes loading): closed like a tap would, so the site
    // records the dismissal, and hidden in case it has no close button.
    d.querySelectorAll('[data-testid^="holiday"]').forEach(function (popup) {
      var close = popup.querySelector('button[aria-label^="Close"]');
      if (close) close.click();
      popup.classList.add('nfx-hidden');
    });
  }
  sync();
  hideSections();
  if (!window.__nfxHooked) {
    new MutationObserver(hideSections).observe(d.documentElement, { childList: true, subtree: true });
    window.__nfxHooked = true;
    ['pushState', 'replaceState'].forEach(function (m) {
      var original = history[m];
      history[m] = function () {
        var result = original.apply(this, arguments);
        sync();
        return result;
      };
    });
    window.addEventListener('popstate', sync);
  }
})();
"""


/** The localStorage key the app keeps Server 2's resume data under, in Server 1's list format. */
private const val ALT_STREAM_PROGRESS_KEY = "noflix_watch_progress_v1"

// Runs in every Server 2 frame before the site's own scripts: locks out other scripts, and the
// top frame records the video's progress and posts it to the app, like Server 1's script does.
// Episodes change in place (pushState), so a video's progress is filed under the page it was
// loaded on, not the one shown by the time of its last events.
val ALT_STREAM_DOCUMENT_START_SCRIPT = """
(function () {
  ${lockScriptsAtStart(ALT_STREAM_SCRIPT_POLICY)}
  if (window.top !== window) return;
  var key = '$ALT_STREAM_PROGRESS_KEY', last = null, timer = 0;
  function post() {
    timer = 0;
    try {
      var bridge = window.$STREAM_BRIDGE_NAME, value = localStorage.getItem(key);
      if (bridge && value && value !== last) { last = value; bridge.postMessage(value); }
    } catch (e) {}
  }
  function schedule() { if (!timer) timer = setTimeout(post, 1000); }
  window.addEventListener('pagehide', post);

  function recordVideoProgress(video) {
    if (!video.duration || !isFinite(video.duration)) return;
    var path = video.__nfxPath || location.pathname;
    var match = path.match(/^\/watch\/(?:movie\/(\d+)|tv\/(\d+)\/(\d+)\/(\d+))\/?$/);
    if (!match) return;
    var time = video.currentTime || 0;
    if (time <= 0) return;
    var entry = {
      mediaType: match[1] ? 'movie' : 'tv',
      id: match[1] || match[2],
      timestamp: time,
      duration: video.duration,
      completed: time / video.duration >= 0.92,
      updatedAt: Date.now()
    };
    if (match[2]) {
      entry.season = parseInt(match[3], 10);
      entry.episode = parseInt(match[4], 10);
    }
    function entryKey(it) { return [it.mediaType, it.id, it.season, it.episode].join(':'); }
    try {
      var list = JSON.parse(localStorage.getItem(key) || '[]');
      if (!Array.isArray(list)) list = [];
      list = list.filter(function (it) { return it && it.id && entryKey(it) !== entryKey(entry); });
      list.unshift(entry);
      localStorage.setItem(key, JSON.stringify(list.slice(0, 30)));
      schedule();
    } catch (e) {}
  }
$NOTIFY_PLAYBACK_ACTIVE_FUNCTION
  var lastRecord = 0;
  ['loadedmetadata', 'timeupdate', 'playing', 'pause', 'ended'].forEach(function (type) {
    document.addEventListener(type, function (e) {
      var video = e.target;
      if (!video || video.tagName !== 'VIDEO') return;
      if (type === 'loadedmetadata') { video.__nfxPath = location.pathname; return; }
      if (type === 'timeupdate' || type === 'playing') notifyPlaybackActive(video);
      if (type === 'timeupdate') {
        var now = Date.now();
        if (now - lastRecord < 3000) return;
        lastRecord = now;
      }
      recordVideoProgress(video);
    }, true);
  });
})();
"""

// Server 2's watch page is the player. Hidden: what leads off the title, which is the button to
// the title page ("View details") and the Watch Party (tagged nfx-hidden below, by its text). Its
// Back button stays: the app closes the player on it. The player is pinned over the whole
// screen.
private const val ALT_STREAM_PAGE_CSS = """
.player-root button[title="View details"],
.nfx-hidden { display: none !important; }

html, body {
  width: 100% !important;
  height: 100% !important;
  margin: 0 !important;
  overflow: hidden !important;
  background: #000 !important;
}

.player-root {
  position: fixed !important;
  inset: 0 !important;
  width: 100% !important;
  height: 100% !important;
}
"""

// Idempotent: safe to run on every page callback.
val ALT_STREAM_PAGE_SCRIPT = """
(function () {
  ${scriptPolicyFunction(ALT_STREAM_SCRIPT_POLICY)}
  nfxScriptPolicy();
  var d = document;
  if (!d.getElementById('nfx-style')) {
    var s = d.createElement('style');
    s.id = 'nfx-style';
    s.textContent = ${Json.encodeToString(ALT_STREAM_PAGE_CSS)};
    (d.head || d.documentElement).appendChild(s);
  }
  function hide() {
    d.querySelectorAll('.player-root button').forEach(function (b) {
      if (/^Watch Party$/i.test(b.textContent.trim())) b.classList.add('nfx-hidden');
    });
  }
  hide();
  if (!window.__nfxHooked) {
    window.__nfxHooked = true;
    new MutationObserver(hide).observe(d.documentElement, { childList: true, subtree: true });
  }
})();
"""
