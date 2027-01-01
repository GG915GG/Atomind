package com.atomind.chat.ui.chat

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

/**
 * Paragraph text with LaTeX split out. The chat UI renders markdown itself, so equations used to
 * reach the screen as raw `$…$` source; messages that contain math are handed to KaTeX instead.
 */
internal sealed interface MathPart {
    data class Text(val text: String) : MathPart
    data class Formula(val latex: String, val display: Boolean) : MathPart
}

/** Detects `$$…$$`, `\[…\]` and `$…$` / `\(…\)` formulas; tolerates no math at all. */
internal fun splitMath(text: String): List<MathPart> {
    val parts = mutableListOf<MathPart>()
    val buffer = StringBuilder()
    var i = 0
    fun flush() {
        if (buffer.isNotEmpty()) {
            parts += MathPart.Text(buffer.toString())
            buffer.clear()
        }
    }
    while (i < text.length) {
        val pair = when {
            text.startsWith("$$", i) -> "$$" to true
            text.startsWith("\\[", i) -> "\\]" to true
            text.startsWith("\\(", i) -> "\\)" to false
            text[i] == '$' && (i == 0 || text[i - 1] != '\\') -> "$" to false
            else -> null
        }
        if (pair == null) {
            buffer.append(text[i])
            i++
            continue
        }
        val close = pair.first
        val end = text.indexOf(close, i + close.length)
        if (end <= i + close.length) {
            buffer.append(text[i])
            i++
            continue
        }
        val body = text.substring(i + close.length, end)
        // A lone "$5" or "$HOME" is money or a variable, not math: require a hint of syntax.
        val looksLikeMath = pair.second || body.any { it in "\\^_={}" }
        if (!looksLikeMath) {
            buffer.append(text[i])
            i++
            continue
        }
        flush()
        parts += MathPart.Formula(body.trim(), pair.second)
        i = end + close.length
    }
    flush()
    return parts
}

private class LatexHeightBridge(private val report: (Int) -> Unit) {
    @JavascriptInterface
    fun onHeight(cssPx: Int) {
        report(cssPx)
    }
}

/** Measurement cache: key -> height in dp, so revisiting a message never re-grows. */
private val heightCache = mutableMapOf<String, Int>()

/**
 * Renders a whole message (prose + formulas) in one KaTeX document.
 *
 * One WebView per message keeps inline formulas on the same line as their sentence, lets display
 * math keep its full height, and needs a single height measurement instead of one per formula.
 * Assets live in `assets/katex/`, so rendering works offline.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LatexMessage(text: String, color: Color, modifier: Modifier = Modifier) {
    val cssColor = String.format("#%08X", color.toArgb())
    val key = text + "|" + cssColor
    var measured by remember(key) { mutableIntStateOf(heightCache[key] ?: 0) }
    val height = if (measured > 0) (measured + 6).dp else 64.dp
    Box(modifier = modifier.fillMaxWidth().height(height)) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = true
                    settings.allowFileAccessFromFileURLs = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addJavascriptInterface(
                        LatexHeightBridge { px ->
                            Handler(Looper.getMainLooper()).post {
                                if (px > measured) {
                                    measured = px
                                    heightCache[key] = px
                                }
                            }
                        },
                        "AtomindLatexHeight"
                    )
                    loadDataWithBaseURL(
                        "file:///android_asset/katex/",
                        latexDocument(text, cssColor),
                        "text/html",
                        "utf-8",
                        null
                    )
                }
            },
            // No update/load here: reloading on every recomposition blanked the rendered maths.
            update = {},
            onRelease = { it.destroy() }
        )
    }
}

/** Builds the KaTeX document: text nodes keep newlines, formulas are rendered in place. */
private fun latexDocument(text: String, cssColor: String): String {
    // Trailing newlines in a pre-wrap document render as empty lines at the bottom.
    val parts = splitMath(text.trimEnd())
    val segments = parts.joinToString(",") { part ->
        when (part) {
            is MathPart.Text -> """{"t":${JSONObject.quote(part.text)}}"""
            is MathPart.Formula ->
                """{"m":${JSONObject.quote(part.latex)},"d":${part.display}}"""
        }
    }
    return """
        <!doctype html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
          <link rel="stylesheet" href="katex.min.css">
          <script src="katex.min.js"></script>
          <style>
            html, body { margin:0; padding:0; background:transparent; height:auto; overflow:visible; }
            body { overflow-x:hidden; }
            body { color:$cssColor; font-family: sans-serif; font-size:16px; line-height:1.55;
                   white-space:pre-wrap; word-break:break-word; }
            .katex { color:$cssColor; font-size:1.02em; }
            strong, b { font-weight:600; }
            em, i { font-style:italic; }
            code { font-family:monospace; font-size:0.92em; padding:1px 4px; border-radius:4px;
                   background:rgba(127,127,127,0.22); }
            a { color:$cssColor; }
            .katex-display { margin:4px 0; overflow-x:auto; overflow-y:visible; padding:2px 0; }
            .m { display:inline; }
            .d { display:block; text-align:center; }
          </style>
        </head>
        <body><div id="r"></div>
          <script>
            function esc(x) {
              return x.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
            }
            function md(x) {
              var s = esc(x);
              s = s.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
              s = s.replace(/__([^_]+)__/g, '<strong>$1</strong>');
              s = s.replace(/`([^`]+)`/g, '<code>$1</code>');
              s = s.replace(/(^|[^*])\*([^*\n]+)\*/g, '$1<em>$2</em>');
              s = s.replace(/(^|[^_])_([^_\n]+)_/g, '$1<em>$2</em>');
              s = s.replace(/\[([^\]]+)\]\((https?:[^)]+)\)/g, '<a href="$2">$1</a>');
              return s;
            }
            var segs = [$segments];
            var root = document.getElementById('r');
            for (var i = 0; i < segs.length; i++) {
              var s = segs[i];
              if (s.t !== undefined) {
                var span = document.createElement('span');
                span.innerHTML = md(s.t);
                root.appendChild(span);
              } else {
                var el = document.createElement(s.d ? 'div' : 'span');
                el.className = s.d ? 'd' : 'm';
                root.appendChild(el);
                try {
                  katex.render(s.m, el, {throwOnError: false, displayMode: !!s.d, output: 'html'});
                } catch (e) { el.textContent = s.m; }
              }
            }
            function report() {
              // Content height only: scrollHeight is viewport-dependent, and feeding it back into
              // the view height made the WebView ratchet taller every measure (blank band at the end).
              var h = Math.ceil(root.getBoundingClientRect().height) + 6;
              AtomindLatexHeight.onHeight(h);
            }
            requestAnimationFrame(function () { requestAnimationFrame(report); });
            window.addEventListener('load', report);
            if (document.fonts && document.fonts.ready) { document.fonts.ready.then(report); }
            setTimeout(report, 60);
            setTimeout(report, 250);
            setTimeout(report, 600);
            if (window.ResizeObserver) { new ResizeObserver(report).observe(root); }
          </script>
        </body>
        </html>
    """.trimIndent()
}
