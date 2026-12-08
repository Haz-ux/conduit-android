package io.github.hasid111.conduit.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Conduit's fixed-geometry photo mosaic:
 * - 1 photo: single tile (4:3, max width 300.dp)
 * - 2 photos: 2 columns side-by-side (5:3)
 * - 3 photos: 1 full-width top + 2 bottom tiles
 * - 4+ photos: 2x2 grid with `+{N}` scrim overlay on the 4th tile
 */
@Composable
fun ConduitPhotoMosaic(
    imagePaths: List<String>,
    loadImageBytes: suspend (String) -> ByteArray?,
    modifier: Modifier = Modifier,
) {
    if (imagePaths.isEmpty()) return
    var lightboxBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val outerShape = RoundedCornerShape(ConduitRadii.MosaicOuter)
    val gap = 2.dp

    Box(
        modifier = modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .clip(outerShape),
    ) {
        when (imagePaths.size) {
            1 -> {
                HostImageTile(
                    path = imagePaths[0],
                    loadImageBytes = loadImageBytes,
                    onClick = { lightboxBitmap = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f),
                )
            }

            2 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(5f / 3f),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    HostImageTile(
                        path = imagePaths[0],
                        loadImageBytes = loadImageBytes,
                        onClick = { lightboxBitmap = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                    )
                    HostImageTile(
                        path = imagePaths[1],
                        loadImageBytes = loadImageBytes,
                        onClick = { lightboxBitmap = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                    )
                }
            }

            3 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    HostImageTile(
                        path = imagePaths[0],
                        loadImageBytes = loadImageBytes,
                        onClick = { lightboxBitmap = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(3f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(2f),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        HostImageTile(
                            path = imagePaths[1],
                            loadImageBytes = loadImageBytes,
                            onClick = { lightboxBitmap = it },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        )
                        HostImageTile(
                            path = imagePaths[2],
                            loadImageBytes = loadImageBytes,
                            onClick = { lightboxBitmap = it },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        )
                    }
                }
            }

            else -> {
                val extraCount = imagePaths.size - 3
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        HostImageTile(
                            path = imagePaths[0],
                            loadImageBytes = loadImageBytes,
                            onClick = { lightboxBitmap = it },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        )
                        HostImageTile(
                            path = imagePaths[1],
                            loadImageBytes = loadImageBytes,
                            onClick = { lightboxBitmap = it },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        HostImageTile(
                            path = imagePaths[2],
                            loadImageBytes = loadImageBytes,
                            onClick = { lightboxBitmap = it },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        ) {
                            HostImageTile(
                                path = imagePaths[3],
                                loadImageBytes = loadImageBytes,
                                onClick = { lightboxBitmap = it },
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (extraCount > 1) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.48f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "+$extraCount",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 22.sp,
                                        ),
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    lightboxBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { lightboxBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { lightboxBitmap = null },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Full screen image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                )
                IconButton(
                    onClick = { lightboxBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(20.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close preview",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun HostImageTile(
    path: String,
    loadImageBytes: suspend (String) -> ByteArray?,
    onClick: (ImageBitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(path) { mutableStateOf(false) }

    LaunchedEffect(path) {
        failed = false
        val bytes = runCatching { loadImageBytes(path) }.getOrNull()
        val decoded = if (bytes != null) {
            withContext(Dispatchers.Default) {
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
            }
        } else {
            null
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            failed = true
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ConduitRadii.MosaicInner))
            .background(palette.cardSurface)
            .let { mod ->
                val bmp = bitmap
                if (bmp != null) mod.clickable { onClick(bmp) } else mod
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = path.substringAfterLast('/'),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            failed -> {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = "Image unavailable",
                    tint = palette.textQuaternary,
                )
            }

            else -> {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                    color = palette.accent,
                )
            }
        }
    }
}

@Composable
fun FileAttachmentChips(
    filePaths: List<String>,
    modifier: Modifier = Modifier,
) {
    if (filePaths.isEmpty()) return
    val palette = LocalConduitPalette.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        filePaths.forEach { path ->
            val name = path.substringAfterLast('/')
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(ConduitRadii.Chip))
                    .background(palette.cardSurface)
                    .border(1.dp, palette.line, RoundedCornerShape(ConduitRadii.Chip))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
