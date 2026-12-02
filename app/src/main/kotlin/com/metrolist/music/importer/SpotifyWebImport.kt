/**
 * Vegas: reads the user's Spotify library by browsing open.spotify.com in a WebView, the way the user
 * would. Vegas never calls Spotify's internal API itself (accounts are reportedly banned for that):
 * the web player loads each page as usual and Vegas only reads the responses the page receives.
 *
 * Steps: sign in → Vegas opens the web player and scrolls the library to list the playlists → the user
 * picks what to bring → Vegas opens «Canciones que te gustan» and each playlist, scrolling until the
 * page has loaded every song → the result is an [ImportBundle] for the usual matching and review.
 *
 * No Spotify cookie or token is read or stored by Vegas; the sign-in stays in the WebView's own
 * cookie store (like a browser) until «Cerrar sesión de Spotify».
 * Licensed under GPL-3.0
 */

package com.metrolist.music.importer

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.alextorres.vegas.importer.CollectionKind
import dev.alextorres.vegas.importer.ImportBundle
import dev.alextorres.vegas.importer.SourceCollection
import dev.alextorres.vegas.importer.SpotifyListCollector
import dev.alextorres.vegas.importer.SpotifyPlaylistRef
import dev.alextorres.vegas.importer.SpotifyWebParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SpotifyState {
    /** The user signs in in the WebView. */
    data object SignIn : SpotifyState

    /** Reading the library list; [found] playlists so far. */
    data class Library(val found: Int) : SpotifyState

    data class Pick(val playlists: List<SpotifyPlaylistRef>) : SpotifyState

    data class Reading(val name: String, val index: Int, val of: Int, val songs: Int, val expected: Int?) : SpotifyState

    data class Failed(val message: String) : SpotifyState
}

class SpotifyWebImport(private val scope: CoroutineScope, private val onBundle: (ImportBundle) -> Unit) {
    private val _state = MutableStateFlow<SpotifyState>(SpotifyState.SignIn)
    val state: StateFlow<SpotifyState> = _state

    private var webView: WebView? = null
    private var job: Job? = null
    private val lock = Any()
    private val library = LinkedHashMap<String, SpotifyPlaylistRef>()
    private var collector: SpotifyListCollector? = null
    private var collectingLibrary = false
    @Volatile private var lastChange = 0L
    private var signedIn = false

    private inner class Bridge {
        @JavascriptInterface
        fun onData(url: String?, body: String?, text: String?) {
            if (url == null || text == null) return
            val operation = SpotifyWebParser.operation(url, body)
            val wanted = SpotifyWebParser.isLibrary(operation) || SpotifyWebParser.isLikedTracks(operation) || SpotifyWebParser.isPlaylistTracks(operation)
            if (!wanted) return
            val chunk = SpotifyWebParser.parse(operation, text)
            synchronized(lock) {
                if (collectingLibrary && SpotifyWebParser.isLibrary(operation)) {
                    val before = library.size
                    chunk.playlists.forEach { library.putIfAbsent(it.id, it) }
                    if (library.size > before) {
                        lastChange = System.currentTimeMillis()
                        _state.value = SpotifyState.Library(library.size)
                    }
                }
                val c = collector
                if (c != null && c.accept(chunk, body)) {
                    lastChange = System.currentTimeMillis()
                    (_state.value as? SpotifyState.Reading)?.let { _state.value = it.copy(songs = c.count, expected = c.expected) }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun attach(view: WebView) {
        webView = view
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            // The full web player is served to desktop browsers.
            userAgentString = DESKTOP_UA
        }
        CookieManager.getInstance().setAcceptCookie(true)
        view.addJavascriptInterface(Bridge(), "VegasSpotify")
        val early = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (early) WebViewCompat.addDocumentStartJavaScript(view, HOOK_JS, setOf("https://open.spotify.com"))
        view.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (!early && isWebPlayer(url)) view.evaluateJavascript(HOOK_JS, null)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!early && isWebPlayer(url)) view.evaluateJavascript(HOOK_JS, null)
                // After signing in Spotify may stay on its account pages: go on to the web player.
                if (!signedIn && url?.let(Uri::parse)?.host == "accounts.spotify.com" && hasSession()) go(WEB_PLAYER)
                if (!signedIn && isWebPlayer(url) && hasSession()) {
                    signedIn = true
                    readLibrary()
                }
            }
        }
        signedIn = false
        _state.value = SpotifyState.SignIn
        go(if (hasSession()) WEB_PLAYER else LOGIN_URL)
    }

    fun detach() {
        job?.cancel()
        webView?.apply {
            stopLoading()
            removeJavascriptInterface("VegasSpotify")
            destroy()
        }
        webView = null
    }

    private fun isWebPlayer(url: String?) = url?.let(Uri::parse)?.host == "open.spotify.com"

    /**
     * Loads [url] with the user agent it needs: the full web player is only served to desktop browsers,
     * but Spotify's sign-in rejects a desktop agent coming from an Android WebView (its anti-bot check
     * sees the mismatch), so account pages keep the WebView's default one.
     */
    private fun go(url: String) {
        val view = webView ?: return
        val agent = if (isWebPlayer(url)) DESKTOP_UA else WebSettings.getDefaultUserAgent(view.context)
        if (view.settings.userAgentString != agent) view.settings.userAgentString = agent
        view.loadUrl(url)
    }

    /** Whether the WebView holds a Spotify session. Only checks the cookie's name, never its value. */
    private fun hasSession(): Boolean =
        CookieManager.getInstance().getCookie(WEB_PLAYER).orEmpty().split(';').any { it.trim().startsWith("sp_dc=") }

    private fun readLibrary() {
        job?.cancel()
        job = scope.launch(Dispatchers.Main) {
            synchronized(lock) {
                library.clear()
                collectingLibrary = true
                lastChange = System.currentTimeMillis()
            }
            _state.value = SpotifyState.Library(0)
            // Now and then the web player shows an empty library on the first load: try once more.
            for (attempt in 1..2) {
                go(WEB_PLAYER)
                scrollUntilIdle(idleMs = 10_000, maxMs = 90_000) { false }
                if (synchronized(lock) { library.isNotEmpty() }) break
                synchronized(lock) { lastChange = System.currentTimeMillis() }
            }
            val found = synchronized(lock) {
                collectingLibrary = false
                library.values.toList()
            }
            _state.value = SpotifyState.Pick(found)
        }
    }

    /** Reads liked songs (if [liked]) and the chosen playlists, one page after another. */
    fun read(liked: Boolean, playlists: List<SpotifyPlaylistRef>) {
        job?.cancel()
        job = scope.launch(Dispatchers.Main) {
            val targets = buildList {
                if (liked) add(null)
                addAll(playlists)
            }
            val collections = mutableListOf<SourceCollection>()
            targets.forEachIndexed { i, target ->
                val name = target?.name ?: "Me gusta"
                val c = SpotifyListCollector(target?.id)
                synchronized(lock) {
                    collector = c
                    lastChange = System.currentTimeMillis()
                }
                _state.value = SpotifyState.Reading(name, i + 1, targets.size, 0, target?.trackCount)
                go(if (target == null) LIKED_URL else "$WEB_PLAYER/playlist/${target.id}")
                scrollUntilIdle(idleMs = 12_000, maxMs = 6 * 60_000) { c.complete }
                synchronized(lock) { collector = null }
                if (c.count > 0) {
                    collections += SourceCollection(name, if (target == null) CollectionKind.LIKED else CollectionKind.PLAYLIST, c.tracks)
                }
                delay(1_200) // Calm pace between pages, like a person.
            }
            if (collections.isEmpty()) {
                _state.value = SpotifyState.Failed("Spotify no ha cargado ninguna canción. Prueba otra vez.")
            } else {
                onBundle(ImportBundle("Spotify", collections))
            }
        }
    }

    fun backToPick() {
        job?.cancel()
        synchronized(lock) { collector = null }
        if (signedIn) readLibrary() else _state.value = SpotifyState.SignIn
    }

    /** Scrolls every scrollable area of the page every 1.5 s until [done] or nothing new arrives for [idleMs]. */
    private suspend fun scrollUntilIdle(idleMs: Long, maxMs: Long, done: () -> Boolean) {
        val start = System.currentTimeMillis()
        delay(2_500)
        while (!done()) {
            val now = System.currentTimeMillis()
            if (now - start > maxMs || now - lastChange > idleMs) break
            webView?.evaluateJavascript(SCROLL_JS, null)
            delay(1_500)
        }
    }

    /** Forgets the Spotify sign-in kept by the WebView. */
    suspend fun signOut() {
        val manager = CookieManager.getInstance()
        withContext(Dispatchers.Main) {
            listOf("https://open.spotify.com", "https://accounts.spotify.com", "https://www.spotify.com").forEach { url ->
                manager.getCookie(url).orEmpty().split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.forEach { name ->
                    manager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.spotify.com")
                    manager.setCookie(url, "$name=; Max-Age=0; Path=/")
                }
            }
            manager.flush()
            signedIn = false
            _state.value = SpotifyState.SignIn
            go(LOGIN_URL)
        }
    }

    companion object {
        const val WEB_PLAYER = "https://open.spotify.com"
        const val LIKED_URL = "https://open.spotify.com/collection/tracks"
        const val LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

        /** Passes the web player's own API responses (library, liked songs, playlists) to Vegas. */
        private val HOOK_JS = """
            (function () {
              if (window.__vegasHook) return; window.__vegasHook = true;
              function want(u) { return u && (u.indexOf('pathfinder') >= 0 || u.indexOf('graphql') >= 0); }
              function send(u, b, t) {
                try {
                  if (t && (t.indexOf('spotify:track:') >= 0 || t.indexOf('spotify:playlist:') >= 0))
                    VegasSpotify.onData(String(u), b == null ? null : String(b), t);
                } catch (e) {}
              }
              var of = window.fetch;
              window.fetch = function (input, init) {
                var u = typeof input === 'string' ? input : (input && input.url);
                var b = init && typeof init.body === 'string' ? init.body : null;
                var bodyP = (b == null && input && typeof input !== 'string' && input.clone)
                  ? input.clone().text().catch(function () { return null; }) : Promise.resolve(b);
                var p = of.apply(this, arguments);
                if (want(u)) p.then(function (r) {
                  Promise.all([bodyP, r.clone().text()]).then(function (v) { send(u, v[0], v[1]); });
                }).catch(function () {});
                return p;
              };
              var oo = XMLHttpRequest.prototype.open, os = XMLHttpRequest.prototype.send;
              XMLHttpRequest.prototype.open = function (m, u) { this.__vu = u; return oo.apply(this, arguments); };
              XMLHttpRequest.prototype.send = function (b) {
                var x = this;
                if (want(x.__vu)) x.addEventListener('load', function () {
                  try { send(x.__vu, typeof b === 'string' ? b : null, x.responseText); } catch (e) {}
                });
                return os.apply(this, arguments);
              };
            })();
        """.trimIndent()

        private val SCROLL_JS = """
            (function () {
              var els = document.querySelectorAll('div, main, nav, section, ul');
              for (var i = 0; i < els.length; i++) {
                var e = els[i];
                if (e.scrollHeight > e.clientHeight + 40) {
                  var s = getComputedStyle(e).overflowY;
                  if (s === 'auto' || s === 'scroll') e.scrollTop = e.scrollHeight;
                }
              }
              window.scrollTo(0, document.body.scrollHeight);
              // Song lists are virtualised: bringing the last row into view makes the page load more.
              var rows = document.querySelectorAll('[data-testid="tracklist-row"]');
              if (rows.length) rows[rows.length - 1].scrollIntoView({ block: 'end' });
            })();
        """.trimIndent()
    }
}
