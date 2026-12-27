package com.example.cyberpunktcg.ui.components

import android.net.Uri
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.COLLECTION_ASSET_DIRECTORY
import java.io.File

// Load card art from the app. Show a placeholder if the image is missing or cannot open.
@Composable
internal fun CardArtwork(path: String?, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(path, context) {
        val local = path?.let { File(context.filesDir, it) }
        val assetUri = local?.let {
            Uri.fromFile(if (it.isFile) it else File("/android_asset/$COLLECTION_ASSET_DIRECTORY/$path"))
        }
        // The date changes the key when a catalog update replaces the file.
        val cacheKey = assetUri?.let { "$it:${local.lastModified()}" }
        // A tile already has this art in memory. Show that copy while a larger one loads.
        ImageRequest.Builder(context)
            .data(assetUri)
            .memoryCacheKey(cacheKey)
            .placeholderMemoryCacheKey(cacheKey)
            .placeholder(R.drawable.card_art_placeholder)
            .error(R.drawable.card_art_placeholder)
            .fallback(R.drawable.card_art_placeholder)
            .build()
    }
    val artworkPainter = rememberAsyncImagePainter(model = request, contentScale = ContentScale.Fit)
    val state = artworkPainter.state
    val hasArt = state is AsyncImagePainter.State.Success ||
        (state is AsyncImagePainter.State.Loading && state.painter is BitmapPainter)
    Image(
        painter = artworkPainter,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        colorFilter = if (hasArt) null else ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
    )
}

// Use a dash for a missing stat so a real zero stays visible.
internal fun Int?.cardStat(): String = this?.toString() ?: "—"
