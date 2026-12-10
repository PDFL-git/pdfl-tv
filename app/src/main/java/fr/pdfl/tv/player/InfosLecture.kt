package fr.pdfl.tv.player

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.concurrent.atomic.AtomicLong
import androidx.tv.material3.Text
import fr.pdfl.tv.data.Version
import kotlinx.coroutines.delay
import java.util.Locale

/** Infos techniques pendant la lecture (bouton « i » du lecteur), comme la touche I de l'appli PC. */
object InfosLecture {
    /** Panneau affiché ou non (gardé d'un film à l'autre tant que l'appli est ouverte). */
    var affiche = false
}

/** Ce que le lecteur nous dit pendant la lecture : décodeurs, images perdues, octets reçus du serveur. */
@UnstableApi
class Mesures : AnalyticsListener, TransferListener {
    var decodeurVideo: String? = null
    var decodeurAudio: String? = null
    var imagesPerdues = 0
    /** Octets reçus du serveur depuis le début (compteur en direct ; l'estimation d'ExoPlayer ne bouge
     *  qu'à la fin d'un chargement, soit presque jamais pour un fichier lu d'une traite). */
    val octetsRecus = AtomicLong(0)

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) { octetsRecus.addAndGet(bytesTransferred.toLong()) }
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}

    override fun onVideoDecoderInitialized(t: AnalyticsListener.EventTime, nom: String, initialise: Long, duree: Long) { decodeurVideo = nom }
    override fun onAudioDecoderInitialized(t: AnalyticsListener.EventTime, nom: String, initialise: Long, duree: Long) { decodeurAudio = nom }
    override fun onAudioInputFormatChanged(t: AnalyticsListener.EventTime, f: Format, e: DecoderReuseEvaluation?) { decodeurAudio = null }
    override fun onDroppedVideoFrames(t: AnalyticsListener.EventTime, n: Int, ms: Long) { imagesPerdues += n }
}

@UnstableApi
@Composable
fun PanneauInfos(activite: Activity, lecteur: ExoPlayer, mesures: Mesures, version: Version?, modifier: Modifier = Modifier, converti: Boolean = false) {
    // relu une fois par seconde
    var tic by remember { mutableIntStateOf(0) }
    // débit reçu : moyenne glissante sur les 5 dernières secondes (le lecteur charge par à-coups)
    val releves = remember { ArrayDeque<Pair<Long, Long>>() }
    var debitRecu by remember { mutableStateOf(-1L) }
    LaunchedEffect(Unit) {
        while (true) {
            val t = System.currentTimeMillis(); releves.addLast(t to mesures.octetsRecus.get())
            while (releves.size > 6) releves.removeFirst()
            val (t0, o0) = releves.first()
            if (t > t0) debitRecu = (releves.last().second - o0) * 8000 / (t - t0)
            delay(1000); tic++
        }
    }
    tic.let { }

    val v = lecteur.videoFormat
    val a = lecteur.audioFormat
    val lignes = mutableListOf<Pair<String, String>>()
    if (version != null) {
        lignes += "Fichier" to version.nom
        val d = (version.duree ?: 0).toLong()
        lignes += "Taille" to "%.1f Go".format(Locale.FRANCE, version.taille / 1e9) + if (version.taille > 0 && d > 0) " · ${debit(version.taille * 8 / d)} en moyenne" else ""
        lignes += "Lecture" to if (converti) "convertie par le NAS en 1080p (cet appareil ne lit pas le fichier)" else "directe (fichier tel quel)"
    }
    if (v != null) {
        lignes += "Vidéo" to listOfNotNull(
            codecVideo(v), if (v.width > 0) "${v.width}×${v.height}" else null,
            if (v.frameRate > 0) "%.3f i/s".format(Locale.FRANCE, v.frameRate).replace(",000", "") else null,
            if (v.bitrate > 0) debit(v.bitrate.toLong()) else null,
        ).joinToString(" · ")
        lignes += "Image" to plage(v, if (converti) "SDR" else version?.pistes?.firstOrNull { it.Type == "Video" }?.VideoRangeType, mesures.decodeurVideo)
        lignes += "Décodeur" to (mesures.decodeurVideo?.let { nomDecodeur(it) } ?: "—")
    }
    if (a != null) {
        lignes += "Audio" to listOfNotNull(
            codecAudio(a), canaux(a.channelCount), a.language?.let { langue(it) }, a.label,
            if (a.sampleRate > 0) "${a.sampleRate / 1000.0} kHz".replace(".0 ", " ") else null,
            if (a.bitrate > 0) debit(a.bitrate.toLong()) else null,
        ).joinToString(" · ")
        // pas de décodeur audio = son envoyé tel quel à l'ampli
        lignes += "Son" to (mesures.decodeurAudio?.let { "décodé par la Shield (${nomDecodeur(it)})" } ?: if (a.sampleMimeType == MimeTypes.AUDIO_RAW) "PCM" else "envoyé tel quel à l'ampli")
    }
    val st = lecteur.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
        ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
    lignes += "Sous-titres" to (st?.let { f ->
        listOfNotNull(f.language?.let { langue(it) }, f.label, when (f.sampleMimeType ?: f.codecs) {
            MimeTypes.APPLICATION_PGS -> "PGS (image)"; MimeTypes.APPLICATION_SUBRIP -> "SRT (texte)"; MimeTypes.TEXT_SSA -> "ASS"; else -> f.sampleMimeType
        }).joinToString(" · ")
    } ?: "aucun")
    val ecran = runCatching {
        @Suppress("DEPRECATION") val m = activite.windowManager.defaultDisplay.mode
        "${m.physicalWidth}×${m.physicalHeight} à %.3f Hz".format(Locale.FRANCE, m.refreshRate).replace(",000", "")
    }.getOrNull()
    if (ecran != null) lignes += "Écran" to ecran
    lignes += "Réseau" to listOfNotNull(
        if (debitRecu >= 0) "reçu ${debit(debitRecu)}" + if (debitRecu == 0L && lecteur.totalBufferedDuration > 20_000) " (réserve pleine)" else "" else null,
        "réserve ${"%.0f".format(Locale.FRANCE, lecteur.totalBufferedDuration / 1000.0)} s d'avance",
    ).joinToString(" · ")
    lignes += "Images perdues" to mesures.imagesPerdues.toString()

    Column(modifier.widthIn(max = 620.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xD9000000)).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text("Infos de lecture", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        lignes.forEach { (n, x) ->
            Row(Modifier.padding(vertical = 1.dp)) {
                Text(n, color = Color(0xFFA1A1AA), fontSize = 13.sp, modifier = Modifier.width(118.dp))
                Text(x, color = Color.White, fontSize = 13.sp, maxLines = 2)
            }
        }
    }
}

private fun debit(b: Long): String = when {
    b >= 1_000_000 -> "%.1f Mb/s".format(Locale.FRANCE, b / 1e6)
    b >= 1000 -> "${b / 1000} kb/s"
    else -> "$b b/s"
}

private fun codecVideo(f: Format): String {
    val m = f.sampleMimeType ?: ""
    return when {
        m == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision" + (f.codecs?.let { c -> Regex("""\.(\d\d)\.""").find(c)?.groupValues?.get(1)?.toIntOrNull()?.let { " profil $it" } } ?: "")
        m == MimeTypes.VIDEO_H265 -> "HEVC"
        m == MimeTypes.VIDEO_H264 -> "H.264"
        m == MimeTypes.VIDEO_AV1 -> "AV1"
        m == MimeTypes.VIDEO_VP9 -> "VP9"
        else -> m.removePrefix("video/")
    }
}

/** Plage dynamique : celle du fichier (lue par le serveur avec ffprobe, fiable) et ce que la Shield en fait.
 *  ExoPlayer ne donne souvent aucune info de couleur pour un MKV : on ne s'y fie qu'en complément. */
private fun plage(f: Format, rangeServeur: String?, decodeur: String?): String {
    val fichier = when (rangeServeur) {
        "HDR10" -> "HDR10"; "HDR10Plus" -> "HDR10+"; "HLG" -> "HLG"; "SDR" -> "SDR"
        "DOVIWithHDR10" -> "Dolby Vision + HDR10"; "DOVIWithHDR10Plus" -> "Dolby Vision + HDR10+"
        "DOVIWithEL" -> "Dolby Vision profil 7 (couche EL)"; "DOVI" -> "Dolby Vision"
        null -> null; else -> rangeServeur
    }
    val c = f.colorInfo
    val hdrLecteur = when (c?.colorTransfer) { C.COLOR_TRANSFER_ST2084 -> "HDR (PQ)"; C.COLOR_TRANSFER_HLG -> "HDR (HLG)"; else -> null }
    val dvLu = f.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || decodeur?.contains("dolby", true) == true || decodeur?.contains("dvhe", true) == true
    val lu = when {
        rangeServeur?.startsWith("DOVI") == true -> if (dvLu) "lu en Dolby Vision" else "lu en HDR10 (couche de base, sans Dolby Vision)"
        else -> null
    }
    val esp = when (c?.colorSpace) { C.COLOR_SPACE_BT2020 -> "BT.2020"; C.COLOR_SPACE_BT709 -> "BT.709"; C.COLOR_SPACE_BT601 -> "BT.601"; else -> null }
    val bits = c?.lumaBitdepth?.takeIf { it > 0 }?.let { "$it bits" }
    return listOfNotNull(fichier ?: hdrLecteur ?: "inconnue", lu, esp, bits).joinToString(" · ")
}

private fun codecAudio(f: Format): String = when (f.sampleMimeType) {
    MimeTypes.AUDIO_TRUEHD -> "Dolby TrueHD"
    MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Digital+ Atmos"
    MimeTypes.AUDIO_E_AC3 -> "Dolby Digital+"
    MimeTypes.AUDIO_AC3 -> "Dolby Digital"
    MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
    MimeTypes.AUDIO_DTS_X -> "DTS:X"
    MimeTypes.AUDIO_DTS_EXPRESS -> "DTS Express"
    MimeTypes.AUDIO_DTS -> "DTS"
    MimeTypes.AUDIO_AAC -> "AAC"
    MimeTypes.AUDIO_FLAC -> "FLAC"
    MimeTypes.AUDIO_OPUS -> "Opus"
    MimeTypes.AUDIO_RAW -> "PCM"
    else -> f.sampleMimeType?.removePrefix("audio/") ?: "?"
}

private fun canaux(n: Int) = when (n) { 1 -> "mono"; 2 -> "stéréo"; 6 -> "5.1"; 8 -> "7.1"; 7 -> "6.1"; else -> if (n > 0) "$n canaux" else null }

private fun langue(code: String): String = runCatching { Locale.forLanguageTag(code).getDisplayLanguage(Locale.FRENCH).ifEmpty { code } }.getOrDefault(code)

/** « c2.android.hevc.decoder » / « OMX.Nvidia.h265.decode » → nom lisible avec « matériel » / « logiciel ». */
private fun nomDecodeur(n: String): String {
    val logiciel = n.startsWith("c2.android.") || n.startsWith("OMX.google.") || n.contains("ffmpeg", true)
    return "$n (${if (logiciel) "logiciel" else "matériel"})"
}
