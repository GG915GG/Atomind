package com.atomind.chat.ui.chat

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.atomind.chat.R
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import java.io.File
import java.util.Locale

/** Shared media helpers for pending and sent attachments (video / audio previews). */

/** Formats a media duration as m:ss (or h:mm:ss for long clips); empty when unknown. */
fun formatMediaDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSeconds = ms / 1000L
    val seconds = totalSeconds % 60L
    val minutes = (totalSeconds / 60L) % 60L
    val hours = totalSeconds / 3600L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun Attachment.isVideoAttachment(): Boolean = kind == "video" || mimeType.startsWith("video/")

fun Attachment.isAudioAttachment(): Boolean = kind == "audio" || mimeType.startsWith("audio/")

/** Opens an attachment in whatever system app handles its mime type (player / viewer). */
fun openAttachmentWithSystem(context: Context, attachment: Attachment) {
    val file = File(attachment.path)
    if (!file.exists()) return
    val mime = attachment.mimeType.ifBlank { MediaTypes.fromName(attachment.name) }.ifBlank { "*/*" }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val chooser = Intent.createChooser(view, attachment.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(chooser)
    }
}

/**
 * Square video thumbnail: poster frame if extracted, dark card + movie glyph otherwise,
 * with a centered play badge and a duration pill in the bottom-right corner.
 */
@Composable
internal fun VideoAttachmentThumb(
    attachment: Attachment,
    sizeDp: Int,
    cornerDp: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val thumbFile = remember(attachment.thumbnailPath) {
        attachment.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }
    val shape = RoundedCornerShape(cornerDp.dp)
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(if (palette.isDark) Color(0xFF26282D) else Color(0xFF1C1F26))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (thumbFile != null) {
            AsyncImage(
                model = thumbFile,
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Movie,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size((sizeDp * 0.42f).dp)
            )
        }
        Box(
            modifier = Modifier
                .size((sizeDp * 0.42f).dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size((sizeDp * 0.28f).dp)
            )
        }
        val duration = formatMediaDuration(attachment.durationMs)
        if (duration.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = duration,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

/** Capsule chip for an audio attachment: music glyph + file name + duration, tap to open. */
@Composable
internal fun AudioAttachmentChip(
    attachment: Attachment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.surfaceElevated,
        border = BorderStroke(AtomindDimens.hairline, palette.border)
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(
                    start = 8.dp,
                    end = if (onRemove != null) 4.dp else 12.dp,
                    top = 6.dp,
                    bottom = 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.widthIn(max = 150.dp)) {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val duration = formatMediaDuration(attachment.durationMs)
                if (duration.isNotEmpty()) {
                    Text(
                        text = duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }
            }
            if (onRemove != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = palette.textTertiary,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove)
                        .padding(3.dp)
                )
            }
        }
    }
}
