package com.atomind.chat.ui.chat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.atomind.chat.R
import com.atomind.chat.data.files.FileSubmission
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.launch
import java.io.File

/**
 * DSH-style presented file cards for assistant replies.
 *
 * Each submitted file renders as a compact rounded card: format glyph (DshFileTypeIcon), file name
 * and an `EXT · size` subtitle. Tapping opens the file: images in the in-app zoomable viewer,
 * everything else through a read-granted FileProvider Intent. Files are already saved to the
 * public Download folder by [FileSubmission], so the card is a presentation affordance, not the
 * storage location.
 */
@Composable
fun PresentedFileCards(
    attachments: List<Attachment>,
    modifier: Modifier = Modifier
) {
    if (attachments.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var viewer by remember { mutableStateOf<Attachment?>(null) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        attachments.forEach { attachment ->
            PresentedFileCard(
                attachment = attachment,
                onClick = {
                    val file = File(attachment.path)
                    if (!file.exists()) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.file_card_missing, attachment.name),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else if (isImageAttachment(attachment)) {
                        viewer = attachment
                    } else {
                        openWithSystem(context, attachment, file)
                    }
                },
                onDownload = {
                    val file = File(attachment.path)
                    if (!file.exists()) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.file_card_missing, attachment.name),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        scope.launch {
                            val result = FileSubmission.saveToDownload(context, file, attachment.name)
                            val message = if (result.saved) {
                                context.getString(R.string.file_saved_download, result.displayPath.orEmpty())
                            } else {
                                context.getString(R.string.file_save_failed, result.error ?: "未知错误")
                            }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        }
    }
    viewer?.let { attachment ->
        ZoomableImageDialog(
            file = File(attachment.path),
            onDismiss = { viewer = null },
            downloadName = attachment.name
        )
    }
}

private fun isImageAttachment(attachment: Attachment): Boolean =
    attachment.kind == "image" || attachment.mimeType.startsWith("image/")

private fun openWithSystem(context: android.content.Context, attachment: Attachment, file: File) {
    val mime = attachment.mimeType.ifBlank { "application/octet-stream" }
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        Toast.makeText(
            context,
            context.getString(R.string.file_card_no_app, attachment.name, attachment.path),
            Toast.LENGTH_LONG
        ).show()
    } catch (error: Exception) {
        Toast.makeText(
            context,
            context.getString(R.string.file_card_no_app, attachment.name, attachment.path),
            Toast.LENGTH_LONG
        ).show()
    }
}

/** One compact card: icon on the left, filename + `EXT · size` on the right. */
@Composable
fun PresentedFileCard(
    attachment: Attachment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDownload: (() -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .widthIn(min = 168.dp, max = 214.dp)
            .clip(shape)
            .background(palette.surface)
            .border(1.dp, palette.border, shape)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DshFileTypeIcon(name = attachment.name, size = 28.dp)
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = FileSubmission.attachmentLabel(attachment),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onDownload != null) {
            IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = stringResource(R.string.file_download),
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
