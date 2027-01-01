package com.atomind.chat.ui.chat

import android.graphics.Color as AndroidColor
import android.util.Base64
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.atomind.chat.R
import com.atomind.chat.data.files.FileSubmission
import kotlinx.coroutines.launch
import java.io.File

private fun isSvgFile(file: File): Boolean =
    file.extension.equals("svg", ignoreCase = true) ||
        file.name.endsWith(".svgz", ignoreCase = true)

/**
 * Full-screen image viewer with pinch-to-zoom and pan.
 *
 * Raster images are drawn with Coil and can be pinch-zoomed/panned here. SVG files are rendered
 * by an embedded WebView instead: Coil has no SVG decoder in this app, and the system WebView
 * renders full SVG (gradients, filters, masks) faithfully while providing its own pinch zoom.
 * A download button in the top-right copies the file into the public Download folder.
 */
@Composable
fun ZoomableImageDialog(file: File, onDismiss: () -> Unit, downloadName: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val name = downloadName?.takeIf { it.isNotBlank() } ?: file.name
    val svg = remember(file) { isSvgFile(file) }

    fun download() {
        scope.launch {
            val result = FileSubmission.saveToDownload(context, file, name)
            val message = if (result.saved) {
                context.getString(R.string.file_saved_download, result.displayPath.orEmpty())
            } else {
                context.getString(R.string.file_save_failed, result.error ?: "未知错误")
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (svg) {
                SvgViewer(file)
            } else {
                RasterViewer(file)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                IconButton(
                    onClick = { download() },
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = stringResource(R.string.file_download),
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun RasterViewer(file: File) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 8f)
                    if (next <= 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        // Keep the image covering the viewport instead of letting it drift
                        // completely off screen when the user pans while zoomed.
                        val maxX = (boxSize.width * (next - 1f)) / 2f
                        val maxY = (boxSize.height * (next - 1f)) / 2f
                        offset = Offset(
                            (offset.x + pan.x).coerceIn(-maxX, maxX),
                            (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                        scale = next
                    }
                }
            }
    ) {
        AsyncImage(
            model = file,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

/**
 * Renders an SVG through the system WebView. The SVG is inlined as a base64 data URL inside a
 * minimal HTML page, so no file access or JavaScript is required and gradients/filters render
 * exactly as authored. WebView's built-in zoom handles pinch gestures.
 */
@Composable
private fun SvgViewer(file: File) {
    val html = remember(file) {
        val svg = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        val b64 = Base64.encodeToString(svg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}" +
            "body{display:flex;align-items:center;justify-content:center;}" +
            "img{max-width:100vw;max-height:100vh;width:auto;height:auto;display:block;}</style></head>" +
            "<body><img src=\"data:image/svg+xml;base64,$b64\" alt=\"\"></body></html>"
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(AndroidColor.BLACK)
                settings.javaScriptEnabled = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.setSupportZoom(true)
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        update = { webView ->
            // Only reload if the content changed (e.g. another SVG opened in the same dialog).
            if (webView.tag != html) {
                webView.tag = html
                webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        }
    )
}