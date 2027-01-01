package com.atomind.chat.ui.chat

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.atomind.chat.R
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class GalleryMediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val dateModifiedSec: Long,
    val durationMs: Long = 0L
) {
    val cacheKey: String get() = (if (isVideo) "v:" else "i:") + id
}

internal enum class GalleryFilter { ALL, PHOTOS, VIDEOS }

private val galleryThumbCache = object : LruCache<String, Bitmap>(28 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

internal fun mediaPermissionsToRequest(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

internal fun hasInlineGalleryPermission(context: Context): Boolean {
    fun granted(p: String) =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            granted(Manifest.permission.READ_MEDIA_IMAGES) ||
                granted(Manifest.permission.READ_MEDIA_VIDEO) ||
                granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            granted(Manifest.permission.READ_MEDIA_IMAGES) ||
                granted(Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun isPartialMediaAccess(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    val full = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_MEDIA_IMAGES
    ) == PackageManager.PERMISSION_GRANTED
    val partial = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    ) == PackageManager.PERMISSION_GRANTED
    return !full && partial
}

private suspend fun queryRecentMedia(
    context: Context,
    filter: GalleryFilter,
    limit: Int = 240
): List<GalleryMediaItem> = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val result = ArrayList<GalleryMediaItem>(limit)

    if (filter == GalleryFilter.ALL || filter == GalleryFilter.PHOTOS) {
        val proj = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                proj,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                var count = 0
                while (c.moveToNext() && count < limit) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "photo_$id.jpg"
                    val date = c.getLong(dateCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    result.add(GalleryMediaItem(id, uri, name, isVideo = false, dateModifiedSec = date))
                    count++
                }
            }
        }
    }

    if (filter == GalleryFilter.ALL || filter == GalleryFilter.VIDEOS) {
        val proj = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DURATION
        )
        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                proj,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                var count = 0
                while (c.moveToNext() && count < limit) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "video_$id.mp4"
                    val date = c.getLong(dateCol)
                    val dur = c.getLong(durCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    result.add(GalleryMediaItem(id, uri, name, isVideo = true, dateModifiedSec = date, durationMs = dur))
                    count++
                }
            }
        }
    }

    result.sortByDescending { it.dateModifiedSec }
    if (result.size > limit) result.subList(0, limit).toList() else result
}

@Suppress("DEPRECATION")
private suspend fun loadMediaThumbnail(context: Context, item: GalleryMediaItem): Bitmap? {
    galleryThumbCache.get(item.cacheKey)?.let { return it }
    return withContext(Dispatchers.IO) {
        val bmp = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(item.uri, Size(280, 280), null)
            } else if (item.isVideo) {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver, item.id, MediaStore.Video.Thumbnails.MINI_KIND, null
                )
            } else {
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.contentResolver, item.id, MediaStore.Images.Thumbnails.MINI_KIND, null
                )
            }
        }.getOrNull()
        if (bmp != null) galleryThumbCache.put(item.cacheKey, bmp)
        bmp
    }
}

private fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSec = durationMs / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

/**
 * Inline media picker anchored in the IME slot directly below the composer.
 * Matches the Claude reference recording: close X, centered title, animated white
 * "Add N photos" pill, 4-column recent grid with numbered selection badges, and
 * a floating bottom filter pill that can also hand off to the system picker.
 */
@Composable
internal fun InlineMediaPicker(
    onDismiss: () -> Unit,
    onConfirm: (List<GalleryMediaItem>) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onManageAccess: () -> Unit,
    maxSelect: Int = 8,
    reloadKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val context = LocalContext.current
    var filter by remember { mutableStateOf(GalleryFilter.ALL) }
    var filterMenuOpen by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<GalleryMediaItem>() }
    var items by remember { mutableStateOf<List<GalleryMediaItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    val partialAccess = remember(reloadKey) { isPartialMediaAccess(context) }

    LaunchedEffect(filter, reloadKey) {
        loaded = false
        items = queryRecentMedia(context, filter)
        loaded = true
    }

    val photoCount = selected.count { !it.isVideo }
    val videoCount = selected.count { it.isVideo }
    val confirmLabel = when {
        selected.isEmpty() -> ""
        videoCount == 0 && photoCount == 1 -> stringResource(R.string.gallery_add_photo)
        videoCount == 0 -> stringResource(R.string.gallery_add_photos, photoCount)
        photoCount == 0 && videoCount == 1 -> stringResource(R.string.gallery_add_video)
        photoCount == 0 -> stringResource(R.string.gallery_add_videos, videoCount)
        else -> stringResource(R.string.gallery_add_items, selected.size)
    }
    val filterTitle = when (filter) {
        GalleryFilter.ALL -> stringResource(R.string.gallery_all)
        GalleryFilter.PHOTOS -> stringResource(R.string.gallery_photos)
        GalleryFilter.VIDEOS -> stringResource(R.string.gallery_videos)
    }

    val panelBg = if (palette.isDark) Color(0xFF141414) else palette.sheetBackground
    val badgeBlue = Color(0xFF1D6BF1)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(panelBg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header bar: X | title | animated confirm pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = filterTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp
                    ),
                    color = palette.textPrimary,
                    modifier = Modifier.align(Alignment.Center)
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected.isNotEmpty(),
                    enter = fadeIn(tween(170)) + scaleIn(AtomindMotion.spatialFast(), initialScale = 0.85f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                ) {
                    val pillBg = if (palette.isDark) Color(0xFFF3F3F3) else palette.textPrimary
                    val pillFg = if (palette.isDark) Color(0xFF141414) else palette.background
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .clickable { onConfirm(selected.toList()) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = confirmLabel,
                            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) },
                            label = "confirmLabel"
                        ) { label ->
                            Text(
                                text = label,
                                color = pillFg,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (loaded && items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.gallery_empty),
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 76.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(items, key = { it.cacheKey }) { item ->
                        val selIndex = selected.indexOfFirst { it.cacheKey == item.cacheKey }
                        val isSelected = selIndex >= 0
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 0.94f else 1f,
                            animationSpec = AtomindMotion.spatialFast(),
                            label = "thumbScale"
                        )
                        val bitmap by produceState<Bitmap?>(
                            initialValue = galleryThumbCache.get(item.cacheKey),
                            key1 = item.cacheKey
                        ) {
                            if (value == null) value = loadMediaThumbnail(context, item)
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(if (palette.isDark) Color(0xFF222222) else palette.surface)
                                .clickable {
                                    if (isSelected) {
                                        selected.removeAll { it.cacheKey == item.cacheKey }
                                    } else if (selected.size < maxSelect) {
                                        selected.add(item)
                                    }
                                }
                        ) {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap!!.asImageBitmap(),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scale(scale)
                                        .then(
                                            if (isSelected) Modifier.border(2.dp, badgeBlue)
                                            else Modifier
                                        )
                                )
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.14f))
                                )
                            }
                            if (item.isVideo) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Videocam,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = formatDuration(item.durationMs),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            // Top-right selection badge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) badgeBlue
                                        else Color.Black.copy(alpha = 0.28f)
                                    )
                                    .border(
                                        width = if (isSelected) 0.dp else 1.5.dp,
                                        color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.85f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Text(
                                        text = (selIndex + 1).toString(),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom floating filter pill matching reference recording
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
        ) {
            val pillBg = if (palette.isDark) Color(0xFF28282A).copy(alpha = 0.94f) else palette.surfaceElevated.copy(alpha = 0.96f)
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.75.dp, palette.border, CircleShape)
                    .clickable { filterMenuOpen = true }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = filterTitle,
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
            DropdownMenu(
                expanded = filterMenuOpen,
                onDismissRequest = { filterMenuOpen = false },
                containerColor = if (palette.isDark) Color(0xFF252525) else palette.sheetBackground
            ) {
                @Composable
                fun FilterRow(label: String, active: Boolean, onClick: () -> Unit) {
                    DropdownMenuItem(
                        text = {
                            Text(label, color = palette.textPrimary)
                        },
                        trailingIcon = if (active) {
                            {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = { filterMenuOpen = false; onClick() }
                    )
                }
                FilterRow(stringResource(R.string.gallery_all), filter == GalleryFilter.ALL) { filter = GalleryFilter.ALL }
                FilterRow(stringResource(R.string.gallery_photos), filter == GalleryFilter.PHOTOS) { filter = GalleryFilter.PHOTOS }
                FilterRow(stringResource(R.string.gallery_videos), filter == GalleryFilter.VIDEOS) { filter = GalleryFilter.VIDEOS }
                if (partialAccess) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_select_more), color = palette.accent) },
                        onClick = { filterMenuOpen = false; onManageAccess() }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.gallery_system), color = palette.textSecondary) },
                    onClick = { filterMenuOpen = false; onOpenSystemPicker() }
                )
            }
        }
    }
}
