package com.atomind.chat.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Mermaid fence renderer, ported from chat-demo's `MermaidDiagram`:
 *
 *  - the source is re-rendered at most every 120 ms while streaming;
 *  - if a partial source does not parse, the last successfully rendered diagram stays on screen;
 *  - a failed parse retries the prefix up to the last newline before giving up.
 *
 * The bundle is inlined into the page (`assets/mermaid/mermaid.min.js`) instead of being loaded as a
 * sibling file: `loadDataWithBaseURL` on `file:///android_asset/` is blocked on several OEM WebViews.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun MermaidBlock(code: String, dark: Boolean, streaming: Boolean) {
    val palette = LocalAtomindPalette.current
    val context = LocalContext.current
    var showCode by remember { mutableStateOf(false) }
    var heightPx by remember { mutableStateOf(0) }
    var ratio by remember { mutableStateOf(0f) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var engine by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(code) }
    val density = LocalDensity.current

    LaunchedEffect(Unit) {
        engine = MermaidAssets.bundle(context)
    }

    LaunchedEffect(code, streaming) {
        if (!streaming) {
            shown = code
        } else {
            delay(120)
            shown = code
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(palette.codeBackground, RoundedCornerShape(12.dp))
    ) {
        Column(Modifier.padding(10.dp)) {
            Row {
                Text(
                    text = if (showCode) "mermaid" else "mermaid · 图",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showCode = !showCode }
                )
                Text(
                    text = if (showCode) "看图" else "看代码",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    modifier = Modifier.clickable { showCode = !showCode }
                )
            }
            if (showCode) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    color = palette.codeText,
                    modifier = Modifier.padding(top = 6.dp)
                )
            } else {
                val bundle = engine
                if (bundle == null) {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        ),
                        color = palette.codeText,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(AndroidColor.TRANSPARENT)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                addJavascriptInterface(
                                    HeightBridge(
                                        onHeight = { h -> heightPx = h },
                                        onRatio = { r -> if (r > 0f) ratio = r }
                                    ),
                                    "AtomindMermaid"
                                )
                                loadDataWithBaseURL(
                                    null,
                                    mermaidHtml(dark, bundle),
                                    "text/html",
                                    "utf-8",
                                    null
                                )
                                webView = this
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .then(
                                if (ratio > 0f) Modifier.aspectRatio(1f / ratio)
                                else Modifier.height(if (heightPx > 0) with(density) { heightPx.toDp() } else 160.dp)
                            )
                    )
                }
            }
        }
    }

    LaunchedEffect(shown, dark, engine, webView) {
        val view = webView ?: return@LaunchedEffect
        if (engine == null) return@LaunchedEffect
        // Mermaid itself needs a moment; the payload is queued in JS until then, so just push it and
        // nudge once the engine reports ready.
        repeat(12) {
            view.evaluateJavascript("window.atomindRender(${JSONObject.quote(shown)});", null)
            delay(250)
        }
    }
}

private object MermaidAssets {
    @Volatile
    private var cached: String? = null

    fun bundle(context: Context): String {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching {
                context.assets.open("mermaid/mermaid.min.js").use { it.readBytes().decodeToString() }
            }.getOrNull()?.also { cached = it } ?: ""
        }
    }
}

private class HeightBridge(
    private val onHeight: (Int) -> Unit,
    private val onRatio: (Float) -> Unit
) {
    @JavascriptInterface
    fun setHeight(px: Int) {
        onHeight(px)
    }

    @JavascriptInterface
    fun setRatio(value: Double) {
        onRatio(value.toFloat())
    }
}

private fun mermaidHtml(dark: Boolean, bundle: String): String {
    val theme = if (dark) "dark" else "default"
    val safeBundle = bundle.replace("</script", "<\\/script")
    return """
<!doctype html>
<html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
  html,body{margin:0;padding:0;background:transparent;overflow:hidden}
  #c{width:100%}
  #c svg{max-width:100%;height:auto;display:block;margin:0 auto}
  .err{color:#e5484d;font-size:12px;padding:6px 2px;font-family:sans-serif;align:center}
</style>
<script>$safeBundle</script>
</head><body><div id="c"></div><script>
let ready = false, pending = null, lastSvg = null, seq = 0;
function post(h){ try { AtomindMermaid.setHeight(Math.ceil(h)); } catch(e){} }
function fit(){
  const svg = document.querySelector('#c svg');
  const w = document.body.clientWidth || window.innerWidth || 320;
  if (!svg) { post(0); return; }
  const vb = svg.viewBox && svg.viewBox.baseVal;
  let h;
  if (vb && vb.width > 0 && vb.height > 0) {
    svg.setAttribute('width', '100%');
    svg.removeAttribute('height');
    svg.style.width = '100%';
    svg.style.height = 'auto';
    h = w * vb.height / vb.width;
  } else {
    h = svg.getBoundingClientRect().height;
  }
  post(Math.max(40, h + 6));
  try { AtomindMermaid.setRatio(h / w); } catch(e) {}
}
function showErr(msg){
  document.getElementById('c').innerHTML = '<div class="err">' + msg + '</div>';
  post(26);
}
window.atomindRender = function(text){ pending = text; if (ready) run(); };
window.addEventListener('resize', function(){ fit(); });
async function run(){
  if (!ready || !pending) return;
  const src = pending, q = ++seq;
  try {
    if (typeof mermaid === 'undefined') { showErr('mermaid 未加载'); return; }
    mermaid.initialize({startOnLoad:false, securityLevel:'strict', suppressErrorRendering:true, theme:'$theme'});
    const out = await mermaid.render('m' + q, src);
    if (q !== seq) return;
    lastSvg = out.svg;
    document.getElementById('c').innerHTML = lastSvg;
    requestAnimationFrame(function(){ requestAnimationFrame(fit); });
  } catch (e) {
    const cut = src.lastIndexOf('\n');
    if (cut > 0) {
      try {
        const out2 = await mermaid.render('p' + q, src.slice(0, cut));
        if (q !== seq) return;
        lastSvg = out2.svg;
        document.getElementById('c').innerHTML = lastSvg;
        requestAnimationFrame(function(){ requestAnimationFrame(fit); });
        return;
      } catch (_) {}
    }
    if (lastSvg) {
      document.getElementById('c').innerHTML = lastSvg;
      requestAnimationFrame(function(){ requestAnimationFrame(fit); });
    } else {
      showErr('Mermaid 语法还没写完…');
    }
  }
}
ready = true;
if (pending) run();
</script></body></html>
""".trimIndent()
}
