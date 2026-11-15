package com.amdui.ui

import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.amdui.entity.MarkdownMedia
import com.amdui.entity.MarkdownMediaKind
import com.amdui.style.LocalMarkdownTheme

private fun isSafeMediaUrl(url: String): Boolean {
    val lower = url.trim().lowercase()
    return (lower.startsWith("https://") || lower.startsWith("http://")) &&
           !lower.startsWith("javascript:") &&
           !lower.startsWith("vbscript:") &&
           !lower.startsWith("data:") &&
           !lower.startsWith("file:")
}

private fun escapeHtmlAttribute(str: String): String {
    return str
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

/**
 * Rich media view for videos, audio tracks, and web/video embeds (ADR 012).
 */
@Composable
fun MarkdownMediaView(
    media: MarkdownMedia,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (media.kind) {
            MarkdownMediaKind.Video -> MarkdownVideoPlayer(media)
            MarkdownMediaKind.Audio -> MarkdownAudioPlayer(media)
            MarkdownMediaKind.Embed -> MarkdownEmbedPlayer(media)
        }

        if (!media.title.isNullOrEmpty() && media.kind != MarkdownMediaKind.Audio) {
            Text(
                text = media.title,
                style = MaterialTheme.typography.bodySmall,
                color = theme.colors.onSurfaceSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun MarkdownVideoPlayer(
    media: MarkdownMedia,
    modifier: Modifier = Modifier
) {
    val ratio = (media.aspectRatio ?: (16.0 / 9.0)).toFloat()
    val shape = RoundedCornerShape(12.dp)
    val theme = LocalMarkdownTheme.current
    var isPlaying by remember { mutableStateOf(media.autoplay) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(shape)
            .border(1.dp, theme.colors.border, shape)
            .background(Color.Black)
    ) {
        if (isPlaying) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    VideoView(context).apply {
                        setVideoPath(media.url)
                        val mc = MediaController(context)
                        mc.setAnchorView(this)
                        setMediaController(mc)
                        setOnPreparedListener { mp ->
                            if (media.muted) mp.setVolume(0f, 0f)
                            mp.isLooping = media.loop
                            start()
                        }
                    }
                }
            )
        } else {
            if (!media.posterUrl.isNullOrEmpty() && isSafeMediaUrl(media.posterUrl)) {
                AsyncImage(
                    model = media.posterUrl,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
            )
            IconButton(
                onClick = { isPlaying = true },
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}

@Composable
private fun MarkdownEmbedPlayer(
    media: MarkdownMedia,
    modifier: Modifier = Modifier
) {
    val rawUrl = media.resolvedEmbedUrl ?: media.url
    val isSafe = isSafeMediaUrl(rawUrl)
    val safeEmbedUrl = if (isSafe) escapeHtmlAttribute(rawUrl) else "about:blank"
    val ratio = (media.aspectRatio ?: (16.0 / 9.0)).toFloat()
    val shape = RoundedCornerShape(12.dp)
    val theme = LocalMarkdownTheme.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(shape)
            .border(1.dp, theme.colors.border, shape)
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    setBackgroundColor(android.graphics.Color.BLACK)
                    webViewClient = WebViewClient()

                    val html = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                    <style>
                    * { margin: 0; padding: 0; box-sizing: border-box; }
                    html, body { width: 100%; height: 100%; overflow: hidden; background-color: #000; }
                    iframe { position: absolute; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
                    </style>
                    </head>
                    <body>
                    <iframe src="$safeEmbedUrl" frameborder="0" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture" allowfullscreen></iframe>
                    </body>
                    </html>
                    """.trimIndent()
                    loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "utf-8", null)
                }
            }
        )
    }
}

@Composable
private fun MarkdownAudioPlayer(
    media: MarkdownMedia,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current
    val shape = RoundedCornerShape(14.dp)
    var isPlaying by remember { mutableStateOf(media.autoplay) }
    var currentProgress by remember { mutableFloatStateOf(0f) }

    val mediaPlayer = remember(media.url) {
        try {
            android.media.MediaPlayer().apply {
                setDataSource(media.url)
                prepareAsync()
                setOnPreparedListener { mp ->
                    if (media.muted) mp.setVolume(0f, 0f)
                    mp.isLooping = media.loop
                    if (isPlaying) mp.start()
                }
                setOnCompletionListener {
                    isPlaying = false
                    currentProgress = 0f
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    DisposableEffect(mediaPlayer) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            kotlinx.coroutines.delay(500)
            mediaPlayer?.let { mp ->
                try {
                    if (mp.isPlaying && mp.duration > 0) {
                        currentProgress = mp.currentPosition.toFloat() / mp.duration.toFloat()
                    }
                } catch (_: Exception) {}
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, theme.colors.neutralBorder, shape)
            .background(theme.colors.neutralBackground)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Artwork / Icon (44x44)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(theme.colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (!media.posterUrl.isNullOrEmpty() && isSafeMediaUrl(media.posterUrl)) {
                    AsyncImage(
                        model = media.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = theme.colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Title, Artist, Scrubber
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = media.title ?: "Audio Track",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = theme.colors.onSurface,
                    maxLines = 1
                )
                if (!media.artist.isNullOrEmpty()) {
                    Text(
                        text = media.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.colors.onSurfaceSecondary,
                        maxLines = 1
                    )
                }
                // Scrubber line
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.Gray.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(currentProgress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(theme.colors.primary)
                    )
                }
            }

            // Play / Pause Button
            IconButton(
                onClick = {
                    mediaPlayer?.let { mp ->
                        if (isPlaying) {
                            try { mp.pause() } catch (_: Exception) {}
                            isPlaying = false
                        } else {
                            try { mp.start() } catch (_: Exception) {}
                            isPlaying = true
                        }
                    } ?: run {
                        isPlaying = !isPlaying
                    }
                },
                modifier = Modifier
                    .size(36.dp)
                    .background(theme.colors.primary, CircleShape)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
