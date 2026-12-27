package com.bdavidgm.notasrec.ui.detail

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.webkit.WebViewAssetLoader
import com.bdavidgm.notasrec.R
import com.bdavidgm.notasrec.data.local.NoteWebPageEntity
import com.bdavidgm.notasrec.data.resolveInside
import com.bdavidgm.notasrec.ui.theme.Celeste
import com.bdavidgm.notasrec.ui.theme.CelesteOscuro
import com.bdavidgm.notasrec.ui.theme.NegroTexto
import com.bdavidgm.notasrec.ui.util.parseNoteLinkUid
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

private const val ASSET_HOST = "appassets.androidplatform.net"
private const val ASSET_ORIGIN = "https://$ASSET_HOST"

/** Altura del CSS sin margen inferior del body: el WebView crece con el contenido. */
private const val REPORT_HEIGHT_SCRIPT = """
(function () {
  function report() {
    var h = Math.ceil(document.body.getBoundingClientRect().bottom + 12);
    if (window.NotasBridge) NotasBridge.reportHeight(h);
  }
  report();
  window.addEventListener('load', report);
  if (window.ResizeObserver) new ResizeObserver(report).observe(document.body);
})();
"""

/**
 * Al editar una página importada sus scripts no se ejecutan: si lo hicieran,
 * lo que añaden al DOM acabaría guardado y se duplicaría al volver a abrirla.
 */
private const val EDIT_CSP_ID = "notas-edit-csp"
private const val EDIT_CSP_META =
    "<meta id=\"$EDIT_CSP_ID\" http-equiv=\"Content-Security-Policy\" content=\"script-src 'none'; object-src 'none'\">"

/**
 * Activa la edición y guarda (con retardo) el HTML completo en cada cambio.
 * Al serializar se quita la CSP de edición y el documento se declara UTF-8,
 * que es como se escribe en disco.
 */
private const val EDIT_SETUP_SCRIPT = """
(function () {
  if (window.__notasEdit) return;
  window.__notasEdit = true;
  document.designMode = 'on';
  var timer = null;
  var dirty = false;
  function serialize() {
    var root = document.documentElement.cloneNode(true);
    var csp = root.querySelector('#notas-edit-csp');
    if (csp) csp.parentNode.removeChild(csp);
    var metas = root.querySelectorAll('meta[charset], meta[http-equiv]');
    for (var i = 0; i < metas.length; i++) {
      var m = metas[i];
      var eq = (m.getAttribute('http-equiv') || '').toLowerCase();
      if (m.hasAttribute('charset') || eq === 'content-type') m.parentNode.removeChild(m);
    }
    var head = root.querySelector('head');
    if (head) {
      var meta = document.createElement('meta');
      meta.setAttribute('charset', 'utf-8');
      head.insertBefore(meta, head.firstChild);
    }
    var doctype = document.doctype ? new XMLSerializer().serializeToString(document.doctype) + '\n' : '';
    return doctype + root.outerHTML;
  }
  function save() {
    if (timer) { clearTimeout(timer); timer = null; }
    if (!dirty) return;
    dirty = false;
    NotasEditor.save(serialize());
  }
  window.__notasChanged = function () {
    dirty = true;
    if (timer) clearTimeout(timer);
    timer = setTimeout(save, 800);
  };
  window.__notasFlush = save;
  document.addEventListener('input', window.__notasChanged, true);
  var lastState = '';
  function reportFormat() {
    var b = document.queryCommandState('bold');
    var i = document.queryCommandState('italic');
    var s = document.queryCommandState('strikeThrough');
    var key = '' + b + i + s;
    if (key === lastState) return;
    lastState = key;
    NotasEditor.formatState(b, i, s);
  }
  window.__notasReportFormat = reportFormat;
  document.addEventListener('selectionchange', reportFormat);
  document.addEventListener('input', reportFormat, true);
})();
"""

private fun encodePath(relative: String): String =
    relative.split('/').joinToString("/") { Uri.encode(it) }

/**
 * Las fotos y audios de la nota se guardan con ruta absoluta; en el visor se
 * sirven desde el dominio interno, limitado a las carpetas de esta nota.
 */
internal fun noteAssetUrl(filesDir: File, noteId: Long, url: String): String {
    val path = url.removePrefix("file://")
    if (!path.startsWith("/")) return url
    val imagesDir = File(filesDir, "note_images/$noteId").absolutePath + "/"
    val audioDir = File(filesDir, "note_audio/$noteId").absolutePath + "/"
    val videoDir = File(filesDir, "note_video/$noteId").absolutePath + "/"
    return when {
        path.startsWith(imagesDir) -> "$ASSET_ORIGIN/images/" + encodePath(path.removePrefix(imagesDir))
        path.startsWith(audioDir) -> "$ASSET_ORIGIN/audio/" + encodePath(path.removePrefix(audioDir))
        path.startsWith(videoDir) -> "$ASSET_ORIGIN/video/" + encodePath(path.removePrefix(videoDir))
        else -> url
    }
}

/** Inserta la CSP de edición al principio del `<head>` sin tocar la codificación. */
internal fun injectEditCsp(bytes: ByteArray): ByteArray {
    val text = String(bytes, Charsets.ISO_8859_1)
    val head = Regex("""<head(\s[^>]*)?>""", RegexOption.IGNORE_CASE).find(text)
    val out = if (head != null) {
        text.substring(0, head.range.last + 1) + EDIT_CSP_META + text.substring(head.range.last + 1)
    } else {
        val html = Regex("""<html(\s[^>]*)?>""", RegexOption.IGNORE_CASE).find(text)
        if (html != null) {
            text.substring(0, html.range.last + 1) + "<head>$EDIT_CSP_META</head>" +
                text.substring(html.range.last + 1)
        } else {
            EDIT_CSP_META + text
        }
    }
    return out.toByteArray(Charsets.ISO_8859_1)
}

private fun buildAssetLoader(context: Context, noteId: Long): WebViewAssetLoader {
    val filesDir = context.filesDir
    return WebViewAssetLoader.Builder()
        .setDomain(ASSET_HOST)
        .addPathHandler(
            "/images/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(filesDir, "note_images/$noteId")),
        )
        .addPathHandler(
            "/audio/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(filesDir, "note_audio/$noteId")),
        )
        .addPathHandler(
            "/video/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(filesDir, "note_video/$noteId")),
        )
        .addPathHandler(
            "/web/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(filesDir, "note_web/$noteId")),
        )
        .build()
}

private fun openExternally(context: Context, uri: Uri) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private class NotasWebViewClient(
    private val loader: WebViewAssetLoader,
    private val onNoteLink: (String) -> Unit,
    private val onFinished: (WebView) -> Unit = {},
) : WebViewClient() {

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? = loader.shouldInterceptRequest(request.url)

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        parseNoteLinkUid(uri.toString())?.let { uid ->
            onNoteLink(uid)
            return true
        }
        if (!request.isForMainFrame) return false
        if (uri.host == ASSET_HOST || uri.scheme in setOf("file", "about", "data", "blob")) return false
        openExternally(view.context, uri)
        return true
    }

    override fun onPageFinished(view: WebView, url: String?) {
        onFinished(view)
    }
}

/** Editor de página importada: sirve el HTML principal con la CSP de edición y no navega. */
private class EditingWebViewClient(
    private val loader: WebViewAssetLoader,
    private val entryPath: String,
) : WebViewClient() {

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        val response = loader.shouldInterceptRequest(request.url) ?: return null
        if (!request.isForMainFrame || request.url.path != "/web/$entryPath") return response
        val bytes = response.data?.use { it.readBytes() } ?: return response
        return WebResourceResponse("text/html", null, ByteArrayInputStream(injectEditCsp(bytes)))
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

    override fun onPageFinished(view: WebView, url: String?) {
        view.evaluateJavascript(EDIT_SETUP_SCRIPT, null)
    }
}

/** Imagen mantenida pulsada en un visor web: qué mostrar y dónde abrir el menú (px del visor). */
private data class WebImageTarget(val model: Any, val x: Int, val y: Int)

/**
 * Lo que Coil puede cargar para una imagen del visor: las del dominio interno
 * se leen de su carpeta de la nota, las `data:` se decodifican y las remotas
 * se piden por red.
 */
private fun webImageModel(context: Context, noteId: Long, url: String): Any? {
    if (url.startsWith("data:", ignoreCase = true)) {
        val comma = url.indexOf(',')
        if (comma < 0 || !url.substring(0, comma).contains(";base64", ignoreCase = true)) return null
        return runCatching { android.util.Base64.decode(url.substring(comma + 1), android.util.Base64.DEFAULT) }
            .getOrNull()
    }
    val uri = Uri.parse(url)
    return when {
        uri.host == ASSET_HOST -> {
            val path = uri.path ?: return null
            val (prefix, dir) = when {
                path.startsWith("/images/") -> "/images/" to "note_images/$noteId"
                path.startsWith("/web/") -> "/web/" to "note_web/$noteId"
                else -> return null
            }
            runCatching { resolveInside(File(context.filesDir, dir), path.removePrefix(prefix)) }
                .getOrNull()
                ?.takeIf { it.isFile }
        }
        uri.scheme == "file" -> uri.path?.let(::File)?.takeIf { it.isFile }
        uri.scheme == "http" || uri.scheme == "https" -> url
        else -> null
    }
}

/**
 * Pulsación larga sobre una imagen: se resuelve aquí y no llega al WebView (que
 * si no abriría su selección de texto). El resto de pulsaciones largas sigue igual.
 */
private fun WebView.handleImageLongPress(
    noteId: Long,
    touchPoint: () -> Pair<Int, Int>,
    onImage: (WebImageTarget) -> Unit,
): Boolean {
    val hit = hitTestResult
    if (hit.type != WebView.HitTestResult.IMAGE_TYPE &&
        hit.type != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
    ) {
        return false
    }
    val (x, y) = touchPoint()
    fun deliver(url: String?) {
        val model = url?.takeIf { it.isNotBlank() }?.let { webImageModel(context, noteId, it) } ?: return
        onImage(WebImageTarget(model, x, y))
    }
    if (hit.type == WebView.HitTestResult.IMAGE_TYPE) {
        deliver(hit.extra)
    } else {
        // En una imagen enlazada `extra` puede ser el enlace; la imagen la da requestImageRef.
        val handler = Handler(Looper.getMainLooper()) { msg ->
            deliver(msg.data.getString("url") ?: hit.extra)
            true
        }
        requestImageRef(handler.obtainMessage())
    }
    return true
}

/** Menú "Ampliar" junto al dedo y, al elegirlo, la foto a pantalla completa. */
@Composable
private fun WebImageMenu(target: WebImageTarget?, onDismiss: () -> Unit) {
    var fullscreen by remember { mutableStateOf<Any?>(null) }
    if (target != null) {
        Popup(
            alignment = Alignment.TopStart,
            offset = IntOffset(target.x, target.y),
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true),
        ) {
            PhotoActionMenu(
                canDelete = false,
                onFullscreen = {
                    fullscreen = target.model
                    onDismiss()
                },
                onDelete = {},
            )
        }
    }
    fullscreen?.let { model ->
        FullscreenPhotoDialog(
            imageModel = model,
            contentDescription = null,
            onDismiss = { fullscreen = null },
        )
    }
}

/** Puente del HTML generado de la nota. Las páginas importadas nunca lo reciben. */
private class NoteHtmlBridge(
    private val onHeight: (Int) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun reportHeight(cssPx: Int) {
        main.post { onHeight(cssPx) }
    }
}

/** Formato en el cursor del editor de páginas importadas, para iluminar la barra. */
private data class WebFormatState(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
)

/** Puente del editor de páginas importadas: el HTML a guardar y el formato del cursor. */
private class WebEditBridge(
    private val onSave: (String) -> Unit,
    private val onFormat: (WebFormatState) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun save(html: String) {
        main.post { onSave(html) }
    }

    @JavascriptInterface
    fun formatState(bold: Boolean, italic: Boolean, strike: Boolean) {
        main.post { onFormat(WebFormatState(bold, italic, strike)) }
    }
}

/**
 * HTML generado de una nota (texto, fotos, checklists y audios mezclados). Su
 * altura sigue al contenido, así que se desplaza con el resto de la nota.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
internal fun HtmlDocumentView(
    html: String,
    noteId: Long,
    onNoteLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val loader = remember(noteId) { buildAssetLoader(context, noteId) }
    var heightPx by remember { mutableIntStateOf(0) }
    val currentNoteLink by rememberUpdatedState(onNoteLink)
    var imageTarget by remember { mutableStateOf<WebImageTarget?>(null) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (heightPx > 0) heightPx.dp else 120.dp),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    isVerticalScrollBarEnabled = false
                    setBackgroundColor(android.graphics.Color.WHITE)
                    addJavascriptInterface(
                        NoteHtmlBridge(onHeight = { px -> if (px > 0) heightPx = px }),
                        "NotasBridge",
                    )
                    webViewClient = NotasWebViewClient(
                        loader = loader,
                        onNoteLink = { uid -> currentNoteLink(uid) },
                        onFinished = { view -> view.evaluateJavascript(REPORT_HEIGHT_SCRIPT, null) },
                    )
                    var touchX = 0
                    var touchY = 0
                    setOnTouchListener { _, event ->
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                            touchX = event.x.toInt()
                            touchY = event.y.toInt()
                        }
                        false
                    }
                    setOnLongClickListener {
                        handleImageLongPress(noteId, { touchX to touchY }) { imageTarget = it }
                    }
                }
            },
            update = { view ->
                if (view.tag != html) {
                    view.tag = html
                    view.loadDataWithBaseURL("$ASSET_ORIGIN/note/", html, "text/html", "utf-8", null)
                }
            },
            onRelease = { it.destroy() },
        )
        WebImageMenu(target = imageTarget, onDismiss = { imageTarget = null })
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun ImportedPageWebView(
    page: NoteWebPageEntity,
    revision: Int,
    onNoteLink: (String) -> Unit,
    embedded: Boolean,
    modifier: Modifier = Modifier,
    onWebView: (WebView?) -> Unit = {},
) {
    val context = LocalContext.current
    val loader = remember(page.noteId) { buildAssetLoader(context, page.noteId) }
    val currentNoteLink by rememberUpdatedState(onNoteLink)
    val loadKey = "${page.entryPath}@${page.importedAtMillis}#$revision"
    var imageTarget by remember { mutableStateOf<WebImageTarget?>(null) }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.allowContentAccess = false
                    // Tras editarla hay que ver la versión guardada, no la de la caché.
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    // Chromium solo abre MHTML desde file://; el resto va por el dominio interno.
                    settings.allowFileAccess = page.isMhtml
                    setBackgroundColor(android.graphics.Color.WHITE)
                    var touchX = 0
                    var touchY = 0
                    setOnTouchListener { view, event ->
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                            touchX = event.x.toInt()
                            touchY = event.y.toInt()
                            // Dentro de la nota con scroll: el gesto es de la página, no de la columna.
                            if (embedded) view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        false
                    }
                    setOnLongClickListener {
                        handleImageLongPress(page.noteId, { touchX to touchY }) { imageTarget = it }
                    }
                    webViewClient = NotasWebViewClient(
                        loader = loader,
                        onNoteLink = { uid -> currentNoteLink(uid) },
                    )
                    onWebView(this)
                }
            },
            update = { view ->
                if (view.tag != loadKey) {
                    view.tag = loadKey
                    view.settings.allowFileAccess = page.isMhtml
                    val url = if (page.isMhtml) {
                        Uri.fromFile(File(File(context.filesDir, page.rootDir), page.entryPath)).toString()
                    } else {
                        "$ASSET_ORIGIN/web/" + encodePath(page.entryPath)
                    }
                    view.loadUrl(url)
                }
            },
            onRelease = {
                onWebView(null)
                it.destroy()
            },
        )
        WebImageMenu(target = imageTarget, onDismiss = { imageTarget = null })
    }
}

/** Alto del visor/editor de la página dentro de la nota: casi toda la pantalla. */
@Composable
private fun pageViewportHeight() = (LocalConfiguration.current.screenHeightDp * 0.75f).dp

/**
 * Página web importada en lectura: tal cual se guardó (con su CSS y JS), con
 * opción de pantalla completa.
 */
@Composable
internal fun ImportedWebPageReader(
    page: NoteWebPageEntity,
    revision: Int,
    onNoteLink: (String) -> Unit,
) {
    var fullscreen by remember { mutableStateOf(false) }
    val height = pageViewportHeight()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Language,
                contentDescription = null,
                tint = CelesteOscuro,
            )
            Text(
                text = page.sourceName,
                style = MaterialTheme.typography.labelLarge,
                color = NegroTexto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
            IconButton(onClick = { fullscreen = true }) {
                Icon(
                    imageVector = Icons.Filled.Fullscreen,
                    contentDescription = stringResource(R.string.cd_web_page_fullscreen),
                    tint = NegroTexto,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, CelesteOscuro.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (!fullscreen) {
                ImportedPageWebView(
                    page = page,
                    revision = revision,
                    onNoteLink = onNoteLink,
                    embedded = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height),
                )
            } else {
                Box(Modifier.fillMaxWidth().height(height))
            }
        }
    }

    if (fullscreen) {
        FullscreenWebPageDialog(
            page = page,
            revision = revision,
            onNoteLink = { uid ->
                fullscreen = false
                onNoteLink(uid)
            },
            onDismiss = { fullscreen = false },
        )
    }
}

/**
 * Página web importada en edición: se edita sobre la propia página (la copia
 * de la app, nunca el archivo original) y cada cambio se entrega en [onSave].
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
internal fun ImportedWebPageEditor(
    page: NoteWebPageEntity,
    onSave: (String) -> Unit,
) {
    if (page.isMhtml) {
        Text(
            text = stringResource(R.string.web_page_not_editable),
            style = MaterialTheme.typography.bodyMedium,
            color = NegroTexto.copy(alpha = 0.75f),
        )
        return
    }
    val context = LocalContext.current
    val loader = remember(page.noteId) { buildAssetLoader(context, page.noteId) }
    val currentSave by rememberUpdatedState(onSave)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var showLinkDialog by remember { mutableStateOf(false) }
    val height = pageViewportHeight()

    var formatState by remember { mutableStateOf(WebFormatState()) }

    fun runEdit(script: String) {
        webView?.evaluateJavascript(
            "(function(){ $script; if (window.__notasChanged) window.__notasChanged();" +
                " if (window.__notasReportFormat) window.__notasReportFormat(); })();",
            null,
        )
    }

    fun command(name: String, value: String?) {
        val arg = value?.let(JSONObject::quote) ?: "null"
        runEdit("document.execCommand(${JSONObject.quote(name)}, false, $arg)")
    }

    WebEditToolbar(
        formatState = formatState,
        onCommand = ::command,
        onLink = { showLinkDialog = true },
    )
    Surface(
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, CelesteOscuro.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    setBackgroundColor(android.graphics.Color.WHITE)
                    setOnTouchListener { view, event ->
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        false
                    }
                    addJavascriptInterface(
                        WebEditBridge(
                            onSave = { html -> currentSave(html) },
                            onFormat = { formatState = it },
                        ),
                        "NotasEditor",
                    )
                    webViewClient = EditingWebViewClient(loader, page.entryPath)
                    loadUrl("$ASSET_ORIGIN/web/" + encodePath(page.entryPath))
                    webView = this
                }
            },
            onRelease = { view ->
                webView = null
                // Lo pendiente del retardo se guarda antes de destruir el WebView.
                var destroyed = false
                val destroy = {
                    if (!destroyed) {
                        destroyed = true
                        view.destroy()
                    }
                }
                view.evaluateJavascript("window.__notasFlush && window.__notasFlush();") { destroy() }
                Handler(Looper.getMainLooper()).postDelayed({ destroy() }, 2_000)
            },
        )
    }

    if (showLinkDialog) {
        LinkInsertDialog(
            initialText = "",
            onDismiss = { showLinkDialog = false },
            onConfirm = { text, url ->
                showLinkDialog = false
                val href = JSONObject.quote(url.ifBlank { "https://" })
                val label = JSONObject.quote(text.ifBlank { url })
                runEdit(
                    "var s = window.getSelection();" +
                        "if (s && !s.isCollapsed) { document.execCommand('createLink', false, $href); }" +
                        "else { var a = document.createElement('a'); a.href = $href; a.textContent = $label;" +
                        " document.execCommand('insertHTML', false, a.outerHTML); }",
                )
            },
        )
    }
}

@Composable
private fun WebEditToolbar(
    formatState: WebFormatState,
    onCommand: (String, String?) -> Unit,
    onLink: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Celeste.copy(alpha = 0.35f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
        ) {
            FormatIconButton(
                Icons.Filled.FormatBold,
                stringResource(R.string.cd_format_bold),
                { onCommand("bold", null) },
                selected = formatState.bold,
            )
            FormatIconButton(
                Icons.Filled.FormatItalic,
                stringResource(R.string.cd_format_italic),
                { onCommand("italic", null) },
                selected = formatState.italic,
            )
            FormatIconButton(
                Icons.Filled.FormatUnderlined,
                stringResource(R.string.cd_format_underline),
                { onCommand("underline", null) },
            )
            FormatIconButton(
                Icons.Filled.FormatStrikethrough,
                stringResource(R.string.cd_format_strikethrough),
                { onCommand("strikeThrough", null) },
                selected = formatState.strike,
            )
            WebBlockButton("H1") { onCommand("formatBlock", "<h1>") }
            WebBlockButton("H2") { onCommand("formatBlock", "<h2>") }
            WebBlockButton("H3") { onCommand("formatBlock", "<h3>") }
            WebBlockButton("¶") { onCommand("formatBlock", "<p>") }
            FormatIconButton(
                Icons.Filled.FormatQuote,
                stringResource(R.string.cd_format_quote),
                { onCommand("formatBlock", "<blockquote>") },
            )
            FormatIconButton(
                Icons.AutoMirrored.Filled.FormatListBulleted,
                stringResource(R.string.cd_format_bullet),
                { onCommand("insertUnorderedList", null) },
            )
            FormatIconButton(
                Icons.Filled.FormatListNumbered,
                stringResource(R.string.cd_format_numbered),
                { onCommand("insertOrderedList", null) },
            )
            FormatIconButton(Icons.Filled.Link, stringResource(R.string.cd_format_link), onLink)
            FormatIconButton(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.cd_undo), { onCommand("undo", null) })
            FormatIconButton(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.cd_redo), { onCommand("redo", null) })
        }
    }
}

@Composable
private fun WebBlockButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Text(text = label, color = NegroTexto, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FullscreenWebPageDialog(
    page: NoteWebPageEntity,
    revision: Int,
    onNoteLink: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler {
            val view = webView
            if (view != null && view.canGoBack()) view.goBack() else onDismiss()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White),
        ) {
            ImportedPageWebView(
                page = page,
                revision = revision,
                onNoteLink = onNoteLink,
                embedded = false,
                modifier = Modifier.fillMaxSize(),
                onWebView = { webView = it },
            )
            Surface(
                color = Celeste,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_web_page_fullscreen),
                        tint = NegroTexto,
                    )
                }
            }
        }
    }
}
