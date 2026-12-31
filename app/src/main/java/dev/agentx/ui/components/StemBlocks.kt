package dev.agentx.ui.components

import dev.agentx.data.clipboard.SafeClipboard
import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.agentx.data.render.RenderBundle
import dev.agentx.data.render.RenderComponent
import dev.agentx.theme.ClaudeTerracotta
import dev.agentx.theme.QuotaGreen
import dev.agentx.theme.isAppInDarkTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import dev.agentx.i18n.L

/**
 * A STEM block in the chat: Diagram / Code tabs, copy, fullscreen (and restart for simulations). When its part is
 * switched off, the bundle isn't installed, or the block is still streaming, it is an ordinary code block.
 */
@Composable
fun StemBlockView(kind: StemKind, code: String, modifier: Modifier = Modifier, complete: Boolean = true) {
    val context = LocalContext.current
    remember { RenderBundle.init(context) }
    val active by RenderBundle.active.collectAsState()
    if (!complete || kind.component !in active) {
        CodeBlock(code = code, language = kind.lang, modifier = modifier)
        return
    }
    val isDark = isAppInDarkTheme()
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val fgHex = remember(onSurfaceColor) {
        "#%06X".format(0xFFFFFF and onSurfaceColor.toArgb())
    }
    val mutedHex = remember(onSurfaceVariantColor) {
        "#%06X".format(0xFFFFFF and onSurfaceVariantColor.toArgb())
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isCopied by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var restartKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2500)
            isCopied = false
        }
    }
    val copy = {
        if (SafeClipboard.copy(context, kind.label, code)) {
            isCopied = true
            Toast.makeText(context, L.components.stemBlocks.codeCopied, Toast.LENGTH_SHORT).show()
        }
    }
    val installed by RenderBundle.installed.collectAsState()
    val useOnline = !installed && kind.component.supportsOnlineCdn
    // TikZ: the compiled SVG once known (fullscreen shows it without compiling again)
    var tikzSvg by remember(code) { mutableStateOf<String?>(null) }

    if (kind == StemKind.SMILES) {
        val html = remember(code, isDark, useOnline, fgHex, mutedHex) {
            StemHtml.page(kind, code, isDark, fullscreen = false, useOnline = useOnline, fgColor = fgHex, mutedColor = mutedHex)
        }
        // Flat, borderless, transparent molecule right inside the chat bubble (like \ce{...} formulas).
        // Uses software layer so Android 15 Vulkan WebViewFunctor::drawVk never crashes inside layerBackdrop
        // and glass blur continues smoothly behind bars near molecules. Tap opens fullscreen.
        StemWebView(
            html = html,
            modifier = modifier.fillMaxWidth().blockMargin(4.dp),
            reloadKey = restartKey,
            interactive = false,
            allowCdn = useOnline,
            initialHeightDp = 96,
            useSoftwareLayer = true,
            onTap = { isFullscreen = true }
        )
    } else {
        val panel = messageInk()
        Surface(
            modifier = modifier.fillMaxWidth().blockMargin(6.dp),
            shape = RoundedCornerShape(12.dp),
            color = if (panel != null) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = if (panel != null) BorderStroke(.5.dp, panel.border) else BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 34.dp)
                        .background(panel?.codeHeader ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(start = 14.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Science, null, tint = ClaudeTerracotta, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(kind.label, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = panel?.secondary ?: ClaudeTerracotta)
                    Spacer(Modifier.weight(1f))
                    StemTabs(selectedTab) { selectedTab = it }
                    Spacer(Modifier.width(4.dp))
                    if (kind == StemKind.MATTER && selectedTab == 0) {
                        StemIconButton(Icons.Outlined.RestartAlt, L.common.restart) { restartKey++ }
                    }
                    StemIconButton(if (isCopied) Icons.Default.Check else Icons.Outlined.ContentCopy, L.common.copy, if (isCopied) QuotaGreen else null) { copy() }
                    StemIconButton(Icons.Outlined.OpenInFull, L.components.codeBlock.fullscreen) { isFullscreen = true }
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                if (selectedTab == 0) {
                    if (kind == StemKind.TIKZ) {
                        TikzBody(code = code, isDark = isDark, onSvg = { tikzSvg = it })
                    } else {
                        val html = remember(kind, code, isDark, useOnline) {
                            StemHtml.page(kind, code, isDark, fullscreen = false, useOnline = useOnline)
                        }
                        StemWebView(html = html, reloadKey = restartKey, interactive = kind.interactive, allowCdn = useOnline)
                    }
                } else {
                    CodeBlock(code = code, language = kind.lang)
                }
            }
        }
    }

    if (isFullscreen) {
        val html = remember(kind, code, isDark, tikzSvg, useOnline, fgHex, mutedHex) {
            if (kind == StemKind.TIKZ) tikzSvg?.let { StemHtml.tikzSvgPage(it, isDark) }
            else StemHtml.page(kind, code, isDark, fullscreen = true, useOnline = useOnline, fgColor = fgHex, mutedColor = mutedHex)
        }
        StemFullscreenDialog(kind = kind, code = code, html = html, allowCdn = useOnline, onCopy = copy, onDismiss = { isFullscreen = false })
    }
}

@Composable
private fun StemTabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp)
            .selectableGroup()
    ) {
        listOf(L.components.stemBlocks.diagram, L.common.code).forEachIndexed { i, label ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected == i) ClaudeTerracotta else Color.Transparent)
                    // selectable: TalkBack says which tab is on (same tap and ripple as clickable)
                    .selectable(selected = selected == i, role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    color = if (selected == i) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun StemIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(28.dp)) {
        Icon(icon, label, tint = tint ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
    }
}

// ---------------------------------------------------------------------------------------------- WebView

/** What a block's page tells the app: its height, and for TikZ the SVG or the TeX log of a failure. */
private class StemBridge {
    private val main = Handler(Looper.getMainLooper())
    var onHeight: ((Int) -> Unit)? = null
    var onSvg: ((String) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onTap: (() -> Unit)? = null

    @JavascriptInterface fun height(px: Int) { main.post { onHeight?.invoke(px) } }
    @JavascriptInterface fun svg(markup: String) { main.post { onSvg?.invoke(markup) } }
    @JavascriptInterface fun error(log: String) { main.post { onError?.invoke(log) } }
    @JavascriptInterface fun tap() { main.post { onTap?.invoke() } }
}

/** A block's web view with its bridge, so a view kept by [ChatWebViewCache] can be bound to the block again. */
private class StemPageView(context: Context) : WebView(context) {
    val bridge = StemBridge()
    var allowCdn: Boolean? = null
}

/**
 * A WebView for one block page, loaded on https://appassets.androidplatform.net/render/ so the bundle's files load
 * offline; when [allowCdn] is true (bundle not installed), only [RenderBundle.CDN_HOSTS] may be fetched over HTTPS.
 * Its height follows the page unless [fill]. In a chat it is kept alive while the chat is open ([KeptWebView])
 * unless [keep] is false (fullscreen pages are never kept).
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun StemWebView(
    html: String,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0,
    interactive: Boolean = false,
    fill: Boolean = false,
    keep: Boolean = true,
    allowCdn: Boolean = false,
    initialHeightDp: Int = 200,
    useSoftwareLayer: Boolean = false,
    onSvg: ((String) -> Unit)? = null,
    onError: ((String) -> Unit)? = null,
    onTap: (() -> Unit)? = null
) {
    val kept = keep && !fill
    val cache = LocalChatWebViewCache.current
    val slot = if (kept) keptWebViewSlot("stem") else null
    // a kept page comes back at its last height instead of the default
    var heightDp by remember(slot) { mutableIntStateOf(slot?.let { cache?.height(it) } ?: initialHeightDp) }
    ChatWebViewCache.dlog("StemWebView compose slot=${slot} heightDp=${heightDp} kept=${kept}")
    val onHeight: (Int) -> Unit = { px ->
        ChatWebViewCache.dlog("AG.height slot=${slot} px=${px} (was ${heightDp})")
        heightDp = px.coerceIn(48, 1200)
        if (slot != null) cache?.setHeight(slot, heightDp)
    }
    KeptWebView(
        part = "stem",
        keep = kept,
        trackNativeSlot = !useSoftwareLayer,
        factory = { ctx ->
            StemPageView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                if (useSoftwareLayer) {
                    setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                }
                isVerticalScrollBarEnabled = fill
                isHorizontalScrollBarEnabled = fill
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                if (fill) {
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                }
                webViewClient = RenderBundle.webViewClient(
                    allowNetwork = allowCdn,
                    navigate = false,
                    allowedHosts = if (allowCdn) RenderBundle.CDN_HOSTS else null
                )
                // WebRTC does not go through the request interceptor or CSP: gone in every frame before any code runs
                if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    androidx.webkit.WebViewCompat.addDocumentStartJavaScript(this, NO_WEBRTC, setOf("*"))
                }
                addJavascriptInterface(this.bridge, "AG")
                if (interactive && !fill) {
                    // dragging a point / body moves it instead of scrolling the chat
                    setOnTouchListener { v, ev ->
                        if (ev.actionMasked == MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true)
                        false
                    }
                }
            }
        },
        update = { wv ->
            val spv = wv as? StemPageView
            spv?.bridge?.let {
                it.onHeight = onHeight
                it.onSvg = onSvg
                it.onError = onError
                it.onTap = onTap
            }
            if (spv != null && spv.allowCdn != allowCdn) {
                spv.allowCdn = allowCdn
                spv.webViewClient = RenderBundle.webViewClient(
                    allowNetwork = allowCdn,
                    navigate = false,
                    allowedHosts = if (allowCdn) RenderBundle.CDN_HOSTS else null
                )
            }
            val key = "$reloadKey:${if (allowCdn) 1 else 0}:${html.hashCode()}:${html.length}"
            ChatWebViewCache.dlog("Stem update slot=${slot} load=${wv.tag != key} ${ChatWebViewCache.wvInfo(wv)}")
            if (wv.tag != key) {
                wv.tag = key
                wv.loadDataWithBaseURL(RenderBundle.BASE_URL, html, "text/html", "UTF-8", null)
            } else {
                // a kept page handed back: it reports its real height again (the saved one may be stale)
                wv.evaluateJavascript("try{__h()}catch(e){}", null)
            }
        },
        modifier = if (fill) modifier.fillMaxSize() else modifier.fillMaxWidth().height(heightDp.dp)
    )
}

// ---------------------------------------------------------------------------------------------- TikZ

/** One TeX run at a time: each one loads the whole TeX engine (~6 MB core) into memory. */
private object TikzQueue {
    val mutex = Mutex()
}

/** A TikZ block: the cached SVG when there is one, else compiled (queued) and then cached. */
@Composable
private fun TikzBody(code: String, isDark: Boolean, onSvg: (String) -> Unit) {
    val prepared = remember(code) { TikzSource.prepare(code) }
    val cacheFile = remember(prepared) { File(RenderBundle.tikzCacheDir(), "${prepared.key}.svg") }
    var svg by remember(prepared) { mutableStateOf<String?>(null) }
    var phase by remember(prepared) { mutableStateOf("loading") } // loading, queued, compiling, done, error
    var errorLog by remember(prepared) { mutableStateOf("") }
    var retry by remember(prepared) { mutableIntStateOf(0) }
    val result = remember(prepared, retry) { CompletableDeferred<Result<String>>() }

    LaunchedEffect(prepared, retry) {
        val cached = withContext(Dispatchers.IO) { cacheFile.takeIf { it.isFile }?.readText() }
        if (cached != null) {
            svg = cached
            onSvg(cached)
            phase = "done"
            return@LaunchedEffect
        }
        phase = "queued"
        TikzQueue.mutex.withLock {
            phase = "compiling"
            val r = withTimeoutOrNull(180_000) { result.await() }
                ?: Result.failure(IllegalStateException("TeX took longer than 3 minutes. Simplify the picture (fewer samples / loops) and retry."))
            r.onSuccess { markup ->
                withContext(Dispatchers.IO) { runCatching { cacheFile.parentFile?.mkdirs(); cacheFile.writeText(markup) } }
                svg = markup
                onSvg(markup)
                phase = "done"
            }.onFailure {
                errorLog = it.message.orEmpty()
                phase = "error"
            }
        }
    }

    when (phase) {
        "done" -> {
            val html = remember(svg, isDark) { StemHtml.tikzSvgPage(svg.orEmpty(), isDark) }
            StemWebView(html = html)
        }
        "compiling" -> Box(Modifier.fillMaxWidth()) {
            val html = remember(prepared, isDark) { StemHtml.tikzCompilePage(prepared, isDark) }
            StemWebView(
                html = html,
                keep = false, // the TeX engine is heavy; only the finished picture is kept
                onSvg = { result.complete(Result.success(it)) },
                onError = { result.complete(Result.failure(IllegalStateException(it.ifBlank { L.components.stemBlocks.texFailedWithoutALog }))) }
            )
            StemStatus(L.components.stemBlocks.compilingWithTexFirstTimeTakes, Modifier.align(Alignment.BottomCenter))
        }
        "error" -> Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Text(L.components.stemBlocks.couldntCompileThisTikzPicture, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(6.dp))
            SelectionContainer {
                Text(
                    errorLog.lines().takeLast(25).joinToString("\n"),
                    fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .horizontalScroll(rememberScrollState())
                        .padding(8.dp)
                )
            }
            TextButton(onClick = { retry++ }) { Text(L.common.retry) }
        }
        "queued" -> StemStatus(L.components.stemBlocks.waitingForAnotherTikzPictureTo, Modifier.padding(16.dp))
        else -> Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun StemStatus(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = ClaudeTerracotta)
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A TikZ block made ready for TikZJax: preamble lines turned into its data attributes, used packages added. */
internal object TikzSource {
    data class Prepared(val body: String, val packages: Map<String, String>, val libraries: List<String>, val preamble: String) {
        val key: String by lazy {
            val raw = body + "\u0000" + packages + "\u0000" + libraries + "\u0000" + preamble + "\u0000" + RenderBundle.BUNDLE_TAG
            MessageDigest.getInstance("SHA-1").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }

    // TikZJax loads tikz and xcolor (svgnames) itself: asking again (other options) would clash
    private val builtIn = setOf("tikz", "xcolor", "pgf")
    // Android's regex engine (ICU) needs } and ] escaped even outside a character class
    private val usePackage = Regex("""^\\usepackage\s*(?:\[([^\]]*)\])?\s*\{([^\}]*)\}""")
    private val useLibrary = Regex("""^\\usetikzlibrary\s*\{([^\}]*)\}""")

    fun prepare(code: String): Prepared {
        val packages = LinkedHashMap<String, String>()
        val libraries = LinkedHashSet<String>()
        val preamble = StringBuilder()
        val body = StringBuilder()
        for (raw in code.lines()) {
            val line = raw.trim()
            val up = usePackage.find(line)
            val lib = useLibrary.find(line)
            when {
                up != null -> up.groupValues[2].split(',').map { it.trim() }.filter { it.isNotEmpty() && it !in builtIn }
                    .forEach { packages[it] = up.groupValues[1].trim() }
                lib != null -> lib.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { libraries += it }
                line.startsWith("\\documentclass") || line == "\\begin{document}" || line == "\\end{document}" -> Unit
                line.startsWith("\\pgfplotsset") || line.startsWith("\\definecolor") || line.startsWith("\\newcommand") ||
                    line.startsWith("\\renewcommand") || line.startsWith("\\ctikzset") -> preamble.append(raw).append('\n')
                else -> body.append(raw).append('\n')
            }
        }
        val all = body.toString() + preamble
        fun need(pkg: String, vararg marks: String) {
            if (marks.any { all.contains(it) }) packages.putIfAbsent(pkg, "")
        }
        need("circuitikz", "circuitikz", "\\ctikzset", "to[R", "to[C", "to[L", "to[battery", "to[V", "to[I")
        need("pgfplots", "\\begin{axis}", "\\addplot", "\\pgfplotsset", "\\begin{semilogxaxis}", "\\begin{loglogaxis}", "\\begin{polaraxis}")
        need("chemfig", "\\chemfig", "\\setchemfig", "\\schemestart")
        need("tikz-cd", "\\begin{tikzcd}")
        need("tikz-3dplot", "\\tdplot")
        need("amsmath", "\\text{", "\\dfrac", "\\tfrac", "\\boxed", "\\begin{align", "\\binom", "\\operatorname")
        need("amssymb", "\\mathbb", "\\therefore", "\\because", "\\checkmark")
        if ("pgfplots" in packages && !preamble.contains("compat=")) preamble.insert(0, "\\pgfplotsset{compat=1.18}\n")
        return Prepared(body.toString().trim(), packages, libraries.toList(), preamble.toString().trim())
    }
}

// ---------------------------------------------------------------------------------------------- pages

internal object StemHtml {

    /** A JS string literal that is safe inside <script>. */
    private fun js(s: String): String = JSONObject.quote(s)
        .replace("</", "<\\/")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    private fun attr(s: String): String = s.replace("&", "&amp;").replace("\"", "&quot;").replace("'", "&#39;")
        .replace("<", "&lt;").replace(">", "&gt;")

    private fun shell(isDark: Boolean, head: String, body: String, script: String, allowCdn: Boolean = false): String {
        val fg = if (isDark) "#ECECF1" else "#1A1A1A"
        val connectSrc = if (allowCdn) "'self' https://cdn.jsdelivr.net" else "'self'"
        // connect-src: a block's code (run with new Function) can't fetch or open a WebSocket to anywhere outside
        // the render bundle (or pinned jsDelivr CDN when the offline bundle isn't installed).
        return """<!DOCTYPE html><html><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="connect-src $connectSrc">
<meta name="viewport" content="width=device-width, initial-scale=1">
<script>try{localStorage.clear();sessionStorage.clear()}catch(e){}${NO_WEBRTC}</script>
<style>
html,body{margin:0;padding:0;background:transparent;color:$fg;font:14px system-ui,-apple-system,sans-serif;overflow-x:hidden}
#err{display:none;white-space:pre-wrap;color:#e5534b;font:12px/1.4 monospace;padding:8px 10px;margin:0}
.paper{background:#fff;border-radius:10px}
</style>
$head
</head><body>
$body
<pre id="err"></pre>
<script>
var __lastH=-1;
function __h(){try{var h=Math.ceil(document.body.getBoundingClientRect().height);if(h>0&&Math.abs(h-__lastH)>=2){__lastH=h;AG.height(h);}}catch(e){}}
function __fail(m){var e=document.getElementById('err');e.style.display='block';e.textContent=String(m&&m.message?m.message:m);__h();}
window.addEventListener('error',function(ev){__fail(ev.message||'Script error')});
window.addEventListener('load',__h);
try{new ResizeObserver(__h).observe(document.body)}catch(e){}
var CODE=${'$'}CODE;var DARK=$isDark;var FULL=${'$'}FULL;
function __height(def){var m=CODE.match(/^\s*\/\/\s*height\s*[:=]\s*(\d+)/m);if(FULL)return Math.max(200,window.innerHeight-16);return m?Math.min(+m[1],900):def;}
</script>
$script
</body></html>"""
    }

    fun page(
        kind: StemKind,
        code: String,
        isDark: Boolean,
        fullscreen: Boolean,
        useOnline: Boolean = false,
        fgColor: String? = null,
        mutedColor: String? = null
    ): String {
        val smilesSrc = if (useOnline) RenderBundle.SMILES_CDN else "smiles/smiles-drawer.min.js"
        val functionPlotSrc = if (useOnline) RenderBundle.FUNCTION_PLOT_CDN else "functionplot/function-plot.js"
        val jsxCssSrc = if (useOnline) RenderBundle.JSXGRAPH_CSS_CDN else "jsxgraph/jsxgraph.css"
        val jsxJsSrc = if (useOnline) RenderBundle.JSXGRAPH_JS_CDN else "jsxgraph/jsxgraphcore.js"
        val matterSrc = if (useOnline) RenderBundle.MATTER_CDN else "matter/matter.min.js"
        val fg = fgColor ?: if (isDark) "#ECECF1" else "#1A1A1A"
        val muted = mutedColor ?: if (isDark) "#A1A1AA" else "#52525B"
        val html = when (kind) {
            StemKind.SMILES -> shell(
                isDark,
                """<script src="$smilesSrc"></script>
<style>
html,body{background:transparent!important}
#wrap{display:flex;flex-wrap:wrap;gap:12px 16px;justify-content:flex-start;align-items:center;padding:2px 0;background:transparent}
figure{margin:0;text-align:center;background:transparent}
svg{display:block;background:transparent!important;overflow:visible}
figcaption{font-size:11.5px;color:$muted;margin-top:2px;line-height:1.2}
.bad{color:#e5534b;font:12px monospace;padding:4px 0}
</style>""",
                """<div id="wrap"></div>""",
                """<script>
(function(){
 var lines=CODE.split('\n').map(function(s){return s.trim()}).filter(function(s){return s&&s.indexOf('//')!==0});
 var FG=${js(fg)},MUTED=${js(muted)};
 var maxW=Math.max(120,window.innerWidth-8);
 var W=FULL?Math.min(maxW,520):Math.min(maxW,lines.length>1?170:260);
 var H=FULL?Math.round(W*0.75):Math.round(W*0.85);
 var wrap=document.getElementById('wrap');
 if(FULL){wrap.style.justifyContent='center';wrap.style.padding='16px';wrap.style.minHeight=(window.innerHeight-32)+'px';}
 else{wrap.addEventListener('click',function(){try{AG.tap()}catch(e){}});}
 var theme={
  C:FG,FOREGROUND:FG,H:MUTED,BACKGROUND:'transparent',
  O:'#e74c3c',N:'#3498db',F:'#27ae60',CL:'#16a085',BR:'#d35400',I:'#8e44ad',P:'#d35400',S:DARK?'#f1c40f':'#c28e00',B:'#e67e22',SI:'#e67e22'
 };
 var drawer=new SmilesDrawer.SvgDrawer({width:W,height:H,compactDrawing:true,themes:{dark:theme,light:theme}});
 function fitSvg(svg){
  try{
   var bg=svg.querySelector('rect');
   if(bg){var fill=(bg.getAttribute('fill')||'').toLowerCase();if(fill==='transparent'||fill==='#141414'||fill==='#ffffff'||fill==='#fff'||fill==='none')bg.remove();}
   // SmilesDrawer writes inline style.width/style.height which overrides SVG attributes and squishes rings.
   svg.style.width='';svg.style.height='';
   svg.setAttribute('preserveAspectRatio','xMidYMid meet');
   var bb=svg.getBBox();
   if(bb&&bb.width>0&&bb.height>0){
    var pad=6;
    var vx=bb.x-pad,vy=bb.y-pad,vw=bb.width+pad*2,vh=bb.height+pad*2;
    svg.setAttribute('viewBox',vx+' '+vy+' '+vw+' '+vh);
    var targetW=FULL?Math.min(maxW,Math.max(vw*1.6,280)):Math.min(vw,W);
    var targetH=Math.round(targetW*(vh/vw));
    var capH=FULL?Math.max(240,window.innerHeight-96):(lines.length>1?130:170);
    if(targetH>capH){targetH=capH;targetW=Math.round(targetH*(vw/vh));}
    var fw=Math.max(48,Math.round(targetW)),fh=Math.max(36,Math.round(targetH));
    svg.setAttribute('width',fw);
    svg.setAttribute('height',fh);
    svg.style.width=fw+'px';
    svg.style.height=fh+'px';
   }
  }catch(e){}
 }
 lines.forEach(function(line){
  var sp=line.search(/\s/),smi=sp<0?line:line.slice(0,sp),cap=sp<0?'':line.slice(sp).trim();
  var fig=document.createElement('figure');
  var svg=document.createElementNS('http://www.w3.org/2000/svg','svg');
  svg.setAttribute('width',W);svg.setAttribute('height',H);
  fig.appendChild(svg);
  if(cap){var c=document.createElement('figcaption');c.textContent=cap;fig.appendChild(c);}
  wrap.appendChild(fig);
  try{
   SmilesDrawer.parse(smi,function(tree){
    try{drawer.draw(tree,svg,DARK?'dark':'light');fitSvg(svg);}catch(e){bad(e)}
    requestAnimationFrame(__h);
   },bad);
  }catch(e){bad(e)}
  function bad(err){svg.remove();var p=document.createElement('div');p.className='bad';p.textContent='Invalid SMILES "'+smi+'": '+(err&&err.message?err.message:err);fig.insertBefore(p,fig.firstChild);__h();}
 });
 __h();
})();
</script>""",
                allowCdn = useOnline
            )
            StemKind.FUNCTION_PLOT -> {
                val ink = if (isDark) "#c9c9d1" else "#333"
                val grid = if (isDark) "rgba(255,255,255,.12)" else "rgba(0,0,0,.08)"
                shell(
                    isDark,
                    """<script src="$functionPlotSrc"></script>
<style>#plot{padding:6px 4px}
.function-plot text{fill:$ink!important}
.function-plot .domain,.function-plot .tick line{stroke:$ink!important}
.function-plot .grid .tick line{stroke:$grid!important}
.function-plot .title{fill:$ink!important}</style>""",
                    """<div id="plot"></div>""",
                    """<script>
(function(){
 var o;
 try{o=JSON.parse(CODE)}catch(e){try{o=(new Function('return ('+CODE+')'))()}catch(e2){__fail('Not valid JSON: '+e.message);return;}}
 if(Array.isArray(o))o={data:o};
 if(!o.data&&(o.fn||o.fnType))o={data:[o]};
 var W=window.innerWidth-12;
 o.target='#plot';o.width=W;
 if(FULL)o.height=Math.max(220,window.innerHeight-24);else if(!o.height)o.height=Math.round(Math.min(W*0.75,360));
 if(o.grid===undefined)o.grid=true;
 try{functionPlot(o)}catch(e){__fail(e)}
 __h();
})();
</script>""",
                    allowCdn = useOnline
                )
            }
            StemKind.JSXGRAPH -> shell(
                isDark,
                """<link rel="stylesheet" href="$jsxCssSrc"><script src="$jsxJsSrc"></script>
<style>#box{margin:6px auto;border:none}</style>""",
                """<div id="box" class="jxgbox paper"></div>""",
                """<script>
(function(){
 var W=window.innerWidth-12,H=__height(Math.min(W,380));
 var box=document.getElementById('box');box.style.width=W+'px';box.style.height=H+'px';
 var board=null;
 if(!/initBoard\s*\(/.test(CODE)){
  board=JXG.JSXGraph.initBoard('box',{boundingbox:[-6,6,6,-6],axis:true,keepAspectRatio:true,showCopyright:false,showNavigation:true,
   pan:{enabled:true,needTwoFingers:true,needShift:false},zoom:{enabled:true,wheel:true,needShift:false,pinch:true}});
 }
 // a block of its own: the code may declare its own `board`
 try{(new Function('JXG','board','{\n'+CODE+'\n}'))(JXG,board)}catch(e){__fail(e)}
 __h();
})();
</script>""",
                allowCdn = useOnline
            )
            StemKind.MATTER -> shell(
                isDark,
                """<script src="$matterSrc"></script><style>#stage{display:flex;justify-content:center;padding:6px}canvas{border-radius:10px;touch-action:none}</style>""",
                """<div id="stage"></div>""",
                """<script>
(function(){
 var W=window.innerWidth-12,H=__height(Math.round(Math.min(W*0.8,360)));
 var stage=document.getElementById('stage');
 if(/Engine\.create\s*\(/.test(CODE)){
  // the code sets up its own engine and renderer: give it the size and the element, and let it run itself
  try{(new Function('Matter','width','height','element','{\n'+CODE+'\n}'))(Matter,W,H,stage)}catch(e){__fail(e)}
  __h();return;
 }
 var engine=Matter.Engine.create(),world=engine.world;
 var render=Matter.Render.create({element:stage,engine:engine,
  options:{width:W,height:H,wireframes:false,background:DARK?'#16161a':'#fafafa',pixelRatio:window.devicePixelRatio||1}});
 var runner=Matter.Runner.create();
 var mouse=Matter.Mouse.create(render.canvas);
 Matter.Composite.add(world,Matter.MouseConstraint.create(engine,{mouse:mouse,constraint:{stiffness:0.2,render:{visible:false}}}));
 render.mouse=mouse;
 try{(new Function('Matter','engine','world','render','runner','width','height','{\n'+CODE+'\n}'))(Matter,engine,world,render,runner,W,H)}catch(e){__fail(e)}
 Matter.Render.run(render);Matter.Runner.run(runner,engine);
 __h();
})();
</script>""",
                allowCdn = useOnline
            )
            StemKind.TIKZ -> tikzCompilePage(TikzSource.prepare(code), isDark)
        }
        return html.replace("\$CODE", js(code)).replace("\$FULL", fullscreen.toString())
    }

    private fun tikzStyle(isDark: Boolean) = """<link rel="stylesheet" href="tikzjax/fonts.css">
<style>#out{display:flex;justify-content:center;padding:10px;overflow-x:auto}#out svg{max-width:100%;height:auto}
${if (isDark) "#out svg{filter:invert(.88) hue-rotate(180deg)}" else ""}</style>"""

    /** Runs TeX on the block (TikZJax) and reports the SVG, or the end of the TeX log when it fails. */
    fun tikzCompilePage(p: TikzSource.Prepared, isDark: Boolean): String {
        val packages = JSONObject().apply { p.packages.forEach { (k, v) -> put(k, v) } }.toString()
        val body = p.body.replace("</script", "<\\/script", ignoreCase = true)
        return shell(
            isDark,
            tikzStyle(isDark) + """
<script>var __log=[];console.log=function(){try{__log.push(Array.prototype.join.call(arguments,' '));if(__log.length>300)__log.shift();}catch(e){}};</script>
<script src="tikzjax/tikzjax.js"></script>""",
            """<div id="out"><script type="text/tikz" data-show-console="true" data-disable-cache="true"""" +
                (if (p.packages.isNotEmpty()) """ data-tex-packages="${attr(packages)}"""" else "") +
                (if (p.libraries.isNotEmpty()) """ data-tikz-libraries="${attr(p.libraries.joinToString(","))}"""" else "") +
                (if (p.preamble.isNotEmpty()) """ data-add-to-preamble="${attr(p.preamble)}"""" else "") +
                ">\n$body\n</script></div>",
            """<script>
document.addEventListener('tikzjax-load-finished',function(ev){var t=ev.target;if(t&&t.tagName&&t.tagName.toLowerCase()==='svg'){try{AG.svg(t.outerHTML)}catch(e){}}__h();});
new MutationObserver(function(){if(document.querySelector('#out img')){try{AG.error(__log.slice(-60).join('\n'))}catch(e){}}}).observe(document.getElementById('out'),{childList:true,subtree:true});
</script>"""
        ).replace("\$CODE", js(p.body)).replace("\$FULL", "false")
    }

    /** A compiled TikZ picture: only its SVG and the TeX fonts (no TeX engine). */
    fun tikzSvgPage(svg: String, isDark: Boolean): String =
        shell(isDark, tikzStyle(isDark), """<div id="out">${safeSvg(svg)}</div>""", "")
            .replace("\$CODE", "\"\"").replace("\$FULL", "false")

    /**
     * The cached SVG is inlined into the page as markup: anything in it that could run (scripts, event handlers,
     * javascript: links, foreignObject's HTML) is taken out first. A TikZ picture needs none of it.
     */
    private fun safeSvg(svg: String): String = svg
        .replace(Regex("(?is)<script\\b.*?</script\\s*>"), "")
        .replace(Regex("(?is)<script\\b[^>]*/?>"), "")
        .replace(Regex("(?is)<foreignObject\\b.*?</foreignObject\\s*>"), "")
        .replace(Regex("(?is)<foreignObject\\b[^>]*/?>"), "")
        .replace(Regex("(?i)\\son[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)"), "")
        .replace(Regex("(?i)(href\\s*=\\s*[\"']?)\\s*javascript:"), "$1#")
}

// ---------------------------------------------------------------------------------------------- fullscreen

@Composable
private fun StemFullscreenDialog(kind: StemKind, code: String, html: String?, allowCdn: Boolean, onCopy: () -> Unit, onDismiss: () -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var restartKey by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(36.dp)) { Icon(Icons.Default.Close, L.common.close) }
                    Spacer(Modifier.width(6.dp))
                    Text(kind.component.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    StemTabs(selectedTab) { selectedTab = it }
                    Spacer(Modifier.width(4.dp))
                    if (selectedTab == 0) StemIconButton(Icons.Outlined.RestartAlt, L.common.reload) { restartKey++ }
                    StemIconButton(Icons.Outlined.ContentCopy, L.common.copy) { onCopy() }
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                if (selectedTab == 0) {
                    if (html != null) {
                        StemWebView(
                            html = html,
                            reloadKey = restartKey,
                            interactive = kind.interactive,
                            fill = true,
                            allowCdn = allowCdn,
                            useSoftwareLayer = kind == StemKind.SMILES
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(L.components.stemBlocks.thePictureIsStillCompiling, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize().padding(12.dp)) { CodeBlock(code = code, language = kind.lang, modifier = Modifier.fillMaxSize()) }
                }
            }
        }
    }
}

/** Removes WebRTC from a render page (render blocks run code: a peer connection could send data out). */
internal const val NO_WEBRTC = "(function(){var n=['RTCPeerConnection','webkitRTCPeerConnection','RTCDataChannel','RTCSessionDescription','RTCIceCandidate'];for(var i=0;i<n.length;i++){try{Object.defineProperty(window,n[i],{value:undefined,writable:false,configurable:false})}catch(e){}}})();"
