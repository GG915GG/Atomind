package com.atomind.chat.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.exifinterface.media.ExifInterface
import com.atomind.chat.R
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Normalised crop window (0..1) inside the EXIF-oriented source image. */
data class AvatarCrop(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

private data class CropState(
    val bitmap: Bitmap? = null,
    val zoom: Float = 1f,
    val offset: Offset = Offset.Zero,
    val viewportPx: Float = 0f
)

private fun loadOrientedBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxDim && bounds.outHeight / (sample * 2) >= maxDim) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return raw
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
        if (it !== raw) raw.recycle()
    }
}

/**
 * Square crop dialog: drag to reposition, pinch or use the slider to zoom.
 * Returns the crop as normalised fractions so the ViewModel can apply it to the full-size image.
 */
@Composable
fun AvatarCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onApply: (AvatarCrop) -> Unit
) {
    val palette = LocalAtomindPalette.current
    val context = LocalContext.current
    val stateHolder = remember(uri) { mutableStateOf(CropState()) }
    val state = stateHolder.value

    LaunchedEffect(uri) {
        val loaded = withContext(Dispatchers.IO) { loadOrientedBitmap(context, uri) }
        stateHolder.value = stateHolder.value.copy(bitmap = loaded)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.sheetBackground,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_avatar_crop_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary
                )
                Text(
                    text = stringResource(R.string.settings_avatar_crop_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )

                val bmp = state.bitmap
                if (bmp == null) {
                    Box(
                        modifier = Modifier.size(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.settings_avatar),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textTertiary
                        )
                    }
                } else {
                    val viewport = state.viewportPx
                    val baseScale = if (viewport <= 0f) 1f else max(viewport / bmp.width, viewport / bmp.height)
                    val drawScale = baseScale * state.zoom

                    fun clampOffset(candidate: Offset, zoomValue: Float, base: Float): Offset {
                        val v = stateHolder.value.viewportPx
                        val s = base * zoomValue
                        val maxX = max(0f, (bmp.width * s - v) / 2f)
                        val maxY = max(0f, (bmp.height * s - v) / 2f)
                        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
                    }

                    Box(
                        modifier = Modifier
                            .size(260.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceSunken)
                            .onSizeChanged { stateHolder.value = stateHolder.value.copy(viewportPx = it.width.toFloat()) }
                            .pointerInput(bmp) {
                                detectTransformGestures { _, pan, zoomChange, _ ->
                                    val cur = stateHolder.value
                                    val v = cur.viewportPx
                                    val b = if (v <= 0f) 1f else max(v / bmp.width, v / bmp.height)
                                    val nextZoom = (cur.zoom * zoomChange).coerceIn(1f, 4f)
                                    stateHolder.value = cur.copy(
                                        zoom = nextZoom,
                                        offset = clampOffset(cur.offset + pan, nextZoom, b)
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val drawW = bmp.width * drawScale
                            val drawH = bmp.height * drawScale
                            val left = (size.width - drawW) / 2f + state.offset.x
                            val top = (size.height - drawH) / 2f + state.offset.y
                            drawImage(
                                image = bmp.asImageBitmap(),
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                            )
                        }
                    }

                    Slider(
                        value = state.zoom,
                        onValueChange = { next ->
                            val cur = stateHolder.value
                            val v = cur.viewportPx
                            val b = if (v <= 0f) 1f else max(v / bmp.width, v / bmp.height)
                            stateHolder.value = cur.copy(
                                zoom = next,
                                offset = clampOffset(cur.offset, next, b)
                            )
                        },
                        valueRange = 1f..4f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.border
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                color = palette.textSecondary
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        TextButton(
                            onClick = {
                                val v = viewport.coerceAtLeast(1f)
                                val s = drawScale.coerceAtLeast(0.0001f)
                                val drawW = bmp.width * s
                                val drawH = bmp.height * s
                                val left = (v - drawW) / 2f + state.offset.x
                                val top = (v - drawH) / 2f + state.offset.y
                                val cropLeft = ((-left) / s / bmp.width).coerceIn(0f, 1f)
                                val cropTop = ((-top) / s / bmp.height).coerceIn(0f, 1f)
                                val cropWidth = (v / s / bmp.width).coerceIn(0f, 1f - cropLeft)
                                val cropHeight = (v / s / bmp.height).coerceIn(0f, 1f - cropTop)
                                onApply(AvatarCrop(cropLeft, cropTop, cropWidth, cropHeight))
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.settings_avatar_crop_apply),
                                color = palette.accent,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
