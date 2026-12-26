package com.example.garden.musicplayer

import android.view.TextureView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.example.garden.ui.utils.dynamicPadding

private const val DEFAULT_ASPECT = 16f / 9f

/** Видео в своей пропорции, вписанное в выданные границы по центру (остальное чёрное — фон снаружи). */
@Composable
fun MusicVideoSurface(player: ExoPlayer, modifier: Modifier = Modifier, bannerPadding: () -> Float) {
    var aspect by remember(player) { mutableFloatStateOf(player.videoSize.aspectOrNull() ?: DEFAULT_ASPECT) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoSize.aspectOrNull()?.let { aspect = it }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val boxAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else aspect
        val fit = if (aspect >= boxAspect) {
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
        } else {
            Modifier
                .fillMaxHeight()
                .aspectRatio(aspect)
        }
        AndroidView(
            modifier = fit
                .dynamicPadding(bannerPadding),
            factory = { context -> TextureView(context) },
            update = { view -> player.setVideoTextureView(view) },
            onRelease = { view -> runCatching { player.clearVideoTextureView(view) } }
        )
    }
}

private fun VideoSize.aspectOrNull(): Float? =
    if (width > 0 && height > 0) width * pixelWidthHeightRatio / height else null