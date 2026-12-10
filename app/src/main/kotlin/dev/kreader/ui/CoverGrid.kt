package dev.kreader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * The one look for every list of things in the app: cover, title underneath.
 * [downloading] is 0..1 while a download runs; [readProgress] is 0..1 and draws a thin bar when above 0.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoverItem(
    title: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    dimmed: Boolean = false,
    downloaded: Boolean = false,
    readProgress: Float = 0f,
    downloading: Float? = null,
    /** Cover URLs to tile 2x2 behind the title, for things with no cover of their own (libraries). */
    collage: List<String> = emptyList(),
    subtitle: String? = null,
) {
    Column(modifier.alpha(if (dimmed) 0.4f else 1f).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Surface)) {
            if (collage.isEmpty()) {
                // Drawn behind the image: visible only when there is no cover or it fails to load.
                Text(
                    title,
                    color = Ink,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(12.dp),
                )
            }
            AsyncImage(
                model = coverUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (collage.isNotEmpty()) {
                // 2x2 of the first covers with thin gaps, a gradient along the bottom, name and count on it.
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (row in 0..1) {
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (col in 0..1) {
                                val url = collage.getOrNull(row * 2 + col)
                                if (url != null) {
                                    AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                                } else {
                                    Box(Modifier.weight(1f).fillMaxSize())
                                }
                            }
                        }
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xEE101114)),
                    ),
                )
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text(title, color = Ink, style = MaterialTheme.typography.titleLarge)
                    if (subtitle != null) Text(subtitle, color = InkDim, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (downloading != null) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { downloading.coerceIn(0.02f, 1f) }, color = Accent, modifier = Modifier.size(56.dp))
                }
            }
            if (downloaded) {
                Icon(
                    Icons.Filled.CheckCircle, "Downloaded", tint = Accent,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),
                )
            }
            if (readProgress > 0f) {
                LinearProgressIndicator(
                    progress = { readProgress.coerceIn(0f, 1f) },
                    color = Accent,
                    trackColor = Color.Transparent,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        // A collage tile already carries its name inside.
        if (collage.isEmpty()) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun CoverGrid(modifier: Modifier = Modifier, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier.fillMaxSize(),
        content = content,
    )
}
