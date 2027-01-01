package com.atomind.chat.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.atomind.chat.ui.theme.LocalAtomindPalette
import java.io.File

/**
 * Circular local user avatar.
 *
 * [path] is the app-private copy saved by AppViewModel.setUserAvatar (or any absolute local path).
 * It is display-only and never touches prompts or network requests. When the path is blank or the
 * file is missing, falls back to the first character of [name] on the accent-soft disc.
 */
@Composable
fun UserAvatar(
    path: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val file = remember(path) { path?.takeIf { it.isNotBlank() }?.let { File(it) } }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.accentSoft),
        contentAlignment = Alignment.Center
    ) {
        if (file != null && file.exists()) {
            AsyncImage(
                model = file,
                contentDescription = name.trim().ifEmpty { null },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent
            )
        }
    }
}
