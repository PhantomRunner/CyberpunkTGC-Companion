package com.example.cyberpunktcg.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.cyberpunktcg.BuildConfig
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.updateCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CatalogSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Int?>(null) }
    HorizontalDivider()
    if (BuildConfig.SAMPLE_CATALOG) {
        Text(stringResource(R.string.sample_build))
    } else {
        TextButton(onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://deckodex.com/developers"))) }
        }) { Text(stringResource(R.string.catalog_provider)) }
        Button(enabled = !busy, onClick = {
            busy = true
            result = null
            scope.launch {
                try {
                    result = updateCatalog(context.applicationContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    result = 0
                } finally {
                    busy = false
                }
            }
        }) { Text(stringResource(R.string.catalog_update)) }
        if (busy) LinearProgressIndicator()
        result?.let {
            Text(if (it == 0) stringResource(R.string.catalog_error) else stringResource(R.string.catalog_updated, it))
        }
    }
}
