package fr.pdfl.mobile.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import fr.pdfl.mobile.App

/** Bande-annonce gardée sur le serveur PDFL (/api/bandes-annonces/<id>), en grand avec le son. */
@OptIn(UnstableApi::class)
@Composable
fun BandeAnnonceNas(id: String, fermer: () -> Unit) {
    val ctx = LocalContext.current
    val s = App.serveur
    val lecteur = remember(id) {
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(
            OkHttpDataSource.Factory(s.http).setDefaultRequestProperties(mapOf("Authorization" to (s.entete() ?: ""))))).build().apply {
            setMediaItem(MediaItem.fromUri(s.url("/api/bandes-annonces/$id").toString())); prepare(); play()
        }
    }
    DisposableEffect(id) { onDispose { lecteur.release() } }
    Dialog(fermer, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView({ PlayerView(it).apply { player = lecteur; useController = true } }, Modifier.fillMaxSize())
        }
    }
}
