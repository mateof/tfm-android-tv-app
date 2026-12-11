package com.mateof.tfmtv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mateof.tfmtv.data.prefs.ServerPreferences
import androidx.compose.ui.platform.LocalContext
import com.mateof.tfmtv.data.repo.MediaUrls
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaUrlsEntryPoint {
    fun mediaUrls(): MediaUrls
    fun preferences(): ServerPreferences
    fun offlineDownloads(): com.mateof.tfmtv.offline.OfflineDownloads
    fun serverFeatures(): com.mateof.tfmtv.data.repo.ServerFeatures
}

@Composable
fun rememberPreferences(): ServerPreferences {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        EntryPointAccessors.fromApplication(context, MediaUrlsEntryPoint::class.java).preferences()
    }
}

@Composable
fun rememberThumbnailsEnabled(): Boolean {
    val enabled by rememberPreferences().thumbnails.collectAsStateWithLifecycle()
    return enabled
}

/** URL building is needed inside cards, where a ViewModel would be overkill. */
@Composable
fun rememberMediaUrls(): MediaUrls {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        EntryPointAccessors.fromApplication(context, MediaUrlsEntryPoint::class.java).mediaUrls()
    }
}

@Composable
fun rememberOfflineDownloads(): com.mateof.tfmtv.offline.OfflineDownloads {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        EntryPointAccessors.fromApplication(context, MediaUrlsEntryPoint::class.java).offlineDownloads()
    }
}

/** This user may keep titles on the device, and the server supports it (`library.offline`). */
@Composable
fun rememberCanDownload(): Boolean {
    val context = LocalContext.current.applicationContext
    val features = remember(context) {
        EntryPointAccessors.fromApplication(context, MediaUrlsEntryPoint::class.java).serverFeatures()
    }
    val capabilities by features.capabilities.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(features) { features.load() }
    val user = com.mateof.tfmtv.ui.LocalSessionUser.current
    return user.canDownload && com.mateof.tfmtv.data.repo.Feature.LIBRARY_OFFLINE in capabilities.features
}
