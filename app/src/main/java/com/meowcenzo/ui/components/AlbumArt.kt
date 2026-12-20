package com.meowcenzo.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meowcenzo.ui.theme.Accent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun loadAlbumArt(path: String): Bitmap? {
    val mmr = MediaMetadataRetriever()
    return try {
        mmr.setDataSource(path)
        val pic = mmr.embeddedPicture ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(pic, 0, pic.size, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sample > 800) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(pic, 0, pic.size, opts)
    } catch (_: Exception) {
        null
    } finally {
        try { mmr.release() } catch (_: Exception) {}
    }
}

private fun loadCustomCoverFile(filePath: String): Bitmap? {
    return try {
        val f = File(filePath)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sample > 800) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(filePath, opts)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun AlbumArt(
    path: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 0.dp,
    iconSize: Dp = 90.dp,
    largeGradient: Boolean = false,
    customCoverPath: String? = null,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, customCoverPath) {
        value = withContext(Dispatchers.IO) {
            if (!customCoverPath.isNullOrBlank()) {
                val custom = loadCustomCoverFile(customCoverPath)
                if (custom != null) return@withContext custom
            }
            if (path != null) loadAlbumArt(path) else null
        }
    }

    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius))
            .background(
                if (largeGradient) {
                    Brush.linearGradient(listOf(Color(0xFF282C48), Color(0xFF151624)))
                } else {
                    Brush.linearGradient(listOf(Color(0xFF202234), Color(0xFF181A28)))
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Album Art",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Accent.copy(alpha = 0.55f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}