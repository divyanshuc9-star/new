package com.soundbridge.music.importer

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.soundbridge.music.ui.screens.LedDot
import com.soundbridge.music.ui.theme.NothingBlack
import com.soundbridge.music.ui.theme.NothingBorder
import com.soundbridge.music.ui.theme.NothingElevated
import com.soundbridge.music.ui.theme.NothingMuted
import com.soundbridge.music.ui.theme.NothingRed
import com.soundbridge.music.ui.theme.NothingSurface
import com.soundbridge.music.ui.theme.NothingWhite
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Pure Kotlin helpers + Compose in-app WebView extractor for Amazon Music playlists.
 *
 * Amazon Music's website is a JavaScript SPA built with Web Components and Shadow DOM, so plain
 * HTTP GET requests receive an empty HTML shell with 0 tracks. Loading the playlist inside an
 * Android WebView lets the page render normally (and lets the user sign in to view their own
 * private playlists) while extracting **only track metadata** (title, artist, album, duration).
 * No audio streams or DRM-protected content are ever accessed or downloaded.
 */
object AmazonMusicWebViewExtractor {

    /**
     * JavaScript injected into the rendered Amazon Music WebView page.
     * Traverses both Light DOM and Shadow DOM to collect track metadata from Amazon Music
     * web components (`music-image-row`, `music-text-row`, etc.) and ARIA row fallbacks.
     */
    const val EXTRACT_PLAYLIST_JS: String = """
(function() {
  function collectElements(root, selector, out) {
    if (!root || !root.querySelectorAll) return;
    try {
      var matches = root.querySelectorAll(selector);
      for (var i = 0; i < matches.length; i++) out.push(matches[i]);
    } catch (e) {}
    var all;
    try {
      all = root.querySelectorAll('*');
    } catch (e) {
      return;
    }
    for (var j = 0; j < all.length; j++) {
      var el = all[j];
      if (el.shadowRoot) {
        collectElements(el.shadowRoot, selector, out);
      }
    }
  }

  function cleanText(s) {
    if (!s) return '';
    return String(s).replace(/\s+/g, ' ').trim();
  }

  function stripAmazonSuffix(t) {
    return cleanText(t).replace(/\s*[-|·]\s*Amazon Music(?:\s+Unlimited)?$/i, '')
      .replace(/\s+on\s+Amazon Music(?:\s+Unlimited)?$/i, '').trim();
  }

  function isNoise(t) {
    if (!t) return true;
    var l = t.toLowerCase();
    return l.length < 1 || l.length > 180 ||
      l === 'play' || l === 'pause' || l === 'shuffle' || l === 'share' ||
      l === 'title' || l === 'artist' || l === 'album' || l === 'duration' ||
      l === 'song' || l === 'songs' || l === 'explicit' || l === 'e' ||
      l === 'add to playlist' || l === 'more options' || l === 'like';
  }

  function looksLikeDuration(t) {
    return /^\d{1,2}:\d{2}(?::\d{2})?$/.test(cleanText(t));
  }

  // 1. Playlist Title
  var title = '';
  var headers = [];
  collectElements(document, 'music-detail-header', headers);
  for (var h = 0; h < headers.length && !title; h++) {
    title = cleanText(headers[h].getAttribute('headline') || headers[h].getAttribute('primary-text') || '');
  }
  if (!title) {
    var h1s = [];
    collectElements(document, 'h1', h1s);
    for (var k = 0; k < h1s.length && !title; k++) {
      var ht = cleanText(h1s[k].textContent);
      if (ht && ht.toLowerCase() !== 'amazon music') title = ht;
    }
  }
  if (!title) {
    var og = document.querySelector('meta[property="og:title"]');
    if (og && og.content) title = og.content;
  }
  if (!title) title = document.title || '';
  title = stripAmazonSuffix(title);

  // 2. Collect track rows
  var seen = {};
  var tracks = [];
  function addTrack(t, a, al, d, u) {
    t = cleanText(t);
    a = cleanText(a);
    al = cleanText(al);
    d = cleanText(d);
    if (!t || isNoise(t) || looksLikeDuration(t)) return;
    if (isNoise(a)) a = '';
    if (looksLikeDuration(a)) { if (!d) d = a; a = ''; }
    if (al && (isNoise(al) || looksLikeDuration(al))) {
      if (looksLikeDuration(al) && !d) d = al;
      al = '';
    }
    var key = t.toLowerCase() + '||' + (a || '').toLowerCase();
    if (seen[key]) return;
    seen[key] = true;
    tracks.push({
      title: t,
      artist: a || 'Unknown Artist',
      album: al || '',
      duration: looksLikeDuration(d) ? d : '',
      url: u || ''
    });
  }

  // Strategy A: Amazon Music Web Components (music-image-row, music-text-row, music-horizontal-item)
  var compRows = [];
  collectElements(document, 'music-image-row, music-text-row, music-horizontal-item, music-vertical-item', compRows);
  for (var r = 0; r < compRows.length; r++) {
    var row = compRows[r];
    var pt = row.getAttribute('primary-text') || '';
    var st1 = row.getAttribute('secondary-text-1') || row.getAttribute('secondary-text') || '';
    var st2 = row.getAttribute('secondary-text-2') || '';
    var dur = row.getAttribute('duration') || '';
    var href = row.getAttribute('primary-href') || '';
    if (!href) {
      var links = [];
      collectElements(row.shadowRoot || row, 'music-link, a', links);
      for (var li = 0; li < links.length; li++) {
        var lh = links[li].getAttribute('href') || '';
        if (lh && (lh.indexOf('/tracks/') !== -1 || lh.indexOf('/albums/') !== -1)) {
          href = lh;
          break;
        }
      }
    }
    if (pt) {
      if (!dur && row.shadowRoot) {
        var col4 = row.shadowRoot.querySelector('.col4, .duration, [class*="duration"]');
        if (col4) dur = cleanText(col4.textContent);
      }
      if (!st1 && row.shadowRoot) {
        var sec = row.shadowRoot.querySelector('.secondary-text, .col2, music-link');
        if (sec) st1 = cleanText(sec.textContent);
      }
      addTrack(pt, st1, st2, dur, href ? new URL(href, location.href).href : '');
    } else if (row.shadowRoot || row.children.length > 0) {
      var col1 = (row.shadowRoot && row.shadowRoot.querySelector('.col1, .primary-text')) || row.querySelector('.col1, .primary-text');
      var col2 = (row.shadowRoot && row.shadowRoot.querySelector('.col2, .secondary-text')) || row.querySelector('.col2, .secondary-text');
      var col3 = (row.shadowRoot && row.shadowRoot.querySelector('.col3')) || row.querySelector('.col3');
      var col4b = (row.shadowRoot && row.shadowRoot.querySelector('.col4, .duration')) || row.querySelector('.col4, .duration');
      if (col1) {
        addTrack(col1.textContent, col2 ? col2.textContent : '', col3 ? col3.textContent : '', col4b ? col4b.textContent : '', '');
      }
    }
  }

  // Strategy B: ARIA / semantic row fallback (if Amazon changes custom tag names)
  if (tracks.length === 0) {
    var ariaRows = [];
    collectElements(document, '[data-testid*="track"], [role="row"], tr', ariaRows);
    for (var ar = 0; ar < ariaRows.length; ar++) {
      var er = ariaRows[ar];
      var cells = er.querySelectorAll('[role="cell"], td, music-link, a');
      if (cells.length >= 2) {
        var cTitle = cleanText(cells[0].textContent);
        var cArtist = cleanText(cells[1].textContent);
        var cDur = '';
        for (var ci = cells.length - 1; ci >= 2; ci--) {
          var ct = cleanText(cells[ci].textContent);
          if (looksLikeDuration(ct)) { cDur = ct; break; }
        }
        addTrack(cTitle, cArtist, '', cDur, '');
      }
    }
  }

  // Strategy C: JSON-LD script tags inside rendered DOM
  if (tracks.length === 0) {
    var scripts = document.querySelectorAll('script[type="application/ld+json"]');
    for (var s = 0; s < scripts.length; s++) {
      try {
        var obj = JSON.parse(scripts[s].textContent);
        var list = (obj && obj.track) || [];
        if (!Array.isArray(list) && list.itemListElement) list = list.itemListElement;
        for (var ti = 0; ti < list.length; ti++) {
          var item = list[ti].item || list[ti];
          if (item && item.name) {
            var art = '';
            if (item.byArtist) art = typeof item.byArtist === 'string' ? item.byArtist : (item.byArtist.name || '');
            addTrack(item.name, art, (item.inAlbum && item.inAlbum.name) || '', '', item.url || '');
          }
        }
      } catch (e) {}
    }
  }

  return JSON.stringify({
    url: location.href,
    title: title || 'Amazon Music Playlist',
    tracks: tracks
  });
})();
"""

    /**
     * Parses the JSON string returned by `WebView.evaluateJavascript(EXTRACT_PLAYLIST_JS)`.
     * `evaluateJavascript` wraps string results in JSON quotes, so this safely unwraps them first.
     */
    fun parseExtractorJson(rawEvalResult: String?, fallbackUrl: String): ImportedPlaylist? {
        if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") return null

        val unwrapped = try {
            val tokenized = JSONTokener(rawEvalResult).nextValue()
            when (tokenized) {
                is String -> tokenized
                is JSONObject -> rawEvalResult
                else -> return null
            }
        } catch (_: Exception) {
            rawEvalResult
        }

        val root = runCatching { JSONObject(unwrapped) }.getOrNull() ?: return null
        val title = root.optString("title").trim().ifBlank { "Amazon Music Playlist" }
        val resolvedUrl = root.optString("url").trim().ifBlank { fallbackUrl }
        val tracksArray = root.optJSONArray("tracks") ?: JSONArray()

        val tracks = mutableListOf<ImportedTrack>()
        for (i in 0 until tracksArray.length()) {
            val obj = tracksArray.optJSONObject(i) ?: continue
            val trackTitle = obj.optString("title").trim()
            if (trackTitle.isBlank()) continue
            val artist = obj.optString("artist").trim().ifBlank { "Unknown Artist" }
            val album = obj.optString("album").trim()
            val durationMs = PlaylistParsers.parseDurationMs(obj.optString("duration").takeIf { it.isNotBlank() })
            val sourceUri = obj.optString("url").trim().takeIf { it.isNotBlank() }

            tracks += ImportedTrack(
                title = trackTitle,
                artist = artist,
                album = album,
                durationMs = durationMs,
                source = MusicSource.AMAZON_MUSIC,
                sourceUri = sourceUri
            )
        }

        return ImportedPlaylist(
            name = title,
            description = "Imported from Amazon Music ($resolvedUrl)",
            source = MusicSource.AMAZON_MUSIC,
            sourceUrl = resolvedUrl,
            tracks = tracks
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AmazonMusicWebViewDialog(
    initialUrl: String,
    customPlaylistName: String? = null,
    onDismiss: () -> Unit,
    onImportPlaylist: (ImportedPlaylist) -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var extractedPlaylist by remember { mutableStateOf<ImportedPlaylist?>(null) }
    var extractedCount by remember { mutableIntStateOf(0) }
    var scrollStep by remember { mutableIntStateOf(0) }

    fun runExtraction(view: WebView?) {
        val target = view ?: return
        target.evaluateJavascript(AmazonMusicWebViewExtractor.EXTRACT_PLAYLIST_JS) { result ->
            val parsed = AmazonMusicWebViewExtractor.parseExtractorJson(result, currentUrl)
            if (parsed != null && parsed.tracks.isNotEmpty()) {
                val existingCount = extractedPlaylist?.tracks?.size ?: 0
                if (parsed.tracks.size >= existingCount) {
                    val named = if (!customPlaylistName.isNullOrBlank()) {
                        parsed.copy(name = customPlaylistName)
                    } else parsed
                    extractedPlaylist = named
                    extractedCount = named.tracks.size
                }
            }
        }
    }

    // Automatically re-scan DOM as Amazon Music SPA hydrates or user signs in/scrolls
    LaunchedEffect(webViewRef) {
        while (true) {
            delay(1400L)
            runExtraction(webViewRef)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = NothingBlack,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Nothing OS Control Bar
                Surface(
                    color = NothingSurface,
                    border = BorderStroke(1.dp, NothingBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = NothingWhite)
                            }
                            Spacer(Modifier.width(6.dp))
                            LedDot(
                                color = if (extractedCount > 0) NothingRed else NothingMuted,
                                size = 8.dp,
                                pulsing = isLoading || extractedCount > 0
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (extractedCount > 0) "%02d TRACKS FOUND".format(extractedCount) else "AMAZON LIVE IMPORT",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NothingWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = extractedPlaylist?.name?.uppercase()
                                        ?: "WAIT FOR SONGS OR SIGN IN IF PRIVATE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NothingMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    webViewRef?.reload()
                                    runExtraction(webViewRef)
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = NothingWhite)
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scrollStep++
                                    webViewRef?.evaluateJavascript(
                                        "window.scrollBy(0, window.innerHeight * 0.85); true;",
                                        null
                                    )
                                    runExtraction(webViewRef)
                                },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, NothingBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = NothingWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (scrollStep > 0) "LOAD MORE ($scrollStep)" else "SCROLL MORE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NothingWhite,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = {
                                    val ready = extractedPlaylist
                                    if (ready != null && ready.tracks.isNotEmpty()) {
                                        onImportPlaylist(ready)
                                    }
                                },
                                enabled = extractedCount > 0,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (extractedCount > 0) "IMPORT $extractedCount →" else "WAITING...",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // WebView Area
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    loadsImagesAutomatically = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    userAgentString =
                                        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                                }
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        isLoading = true
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        runExtraction(view)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val nextUrl = request?.url?.toString().orEmpty()
                                        // Keep http/https inside WebView; ignore intent:// app redirects so user stays inside extractor
                                        return !(nextUrl.startsWith("https://") || nextUrl.startsWith("http://"))
                                    }
                                }
                                loadUrl(initialUrl)
                                webViewRef = this
                            }
                        }
                    )

                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clip(CircleShape)
                                .background(NothingSurface)
                                .border(1.dp, NothingBorder, CircleShape)
                                .padding(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = NothingRed
                            )
                        }
                    }
                }
            }
        }
    }
}
