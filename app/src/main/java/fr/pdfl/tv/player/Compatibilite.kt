package fr.pdfl.tv.player

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import fr.pdfl.tv.data.Version

/**
 * Ce que l'appareil sait décoder (image), d'après ses décodeurs : une Fire TV Stick 3e génération s'arrête au 1080p
 * et n'a pas de VC-1 ; la Shield lit tout. Sert à choisir une version qui passe, ou à le dire clairement avant de lancer.
 */
object Compatibilite {
    private val decodeurs by lazy { runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder } }.getOrDefault(emptyList()) }

    private fun mime(codec: String?): String? = when (codec?.lowercase()) {
        "h264", "avc" -> "video/avc"; "hevc", "h265" -> "video/hevc"; "vc1" -> "video/wvc1"; "av1" -> "video/av01"
        "vp9" -> "video/x-vnd.on2.vp9"; "mpeg2video" -> "video/mpeg2"; "mpeg4" -> "video/mp4v-es"; else -> null
    }
    private fun nom(codec: String?) = when (codec?.lowercase()) { "h264" -> "H.264"; "hevc" -> "HEVC"; "vc1" -> "VC-1"; "av1" -> "AV1"; "mpeg2video" -> "MPEG-2"; else -> codec ?: "?" }

    /** null : l'appareil a un décodeur pour cette image ; sinon la raison, en clair. */
    fun raison(v: Version): String? {
        val p = v.pistes.firstOrNull { it.Type == "Video" } ?: return null
        val m = mime(p.Codec) ?: return null                       // codec inconnu ici : on laisse essayer
        if (decodeurs.isEmpty()) return null
        val w = p.Width ?: 0; val h = p.Height ?: 0
        val dix = (p.Profile ?: "").contains("10")                   // HEVC Main 10 (HDR)
        val avecType = decodeurs.filter { d -> d.supportedTypes.any { it.equals(m, true) } }
        if (avecType.isEmpty()) return "format d'image ${nom(p.Codec)} non pris en charge"
        val taille = avecType.any { d ->
            val c = runCatching { d.getCapabilitiesForType(m) }.getOrNull() ?: return@any false
            val vc = c.videoCapabilities ?: return@any true
            val fps = (p.RealFrameRate ?: 0f).toDouble()
            (w <= 0 || h <= 0 || (if (fps > 0) vc.areSizeAndRateSupported(w, h, fps) else vc.isSizeSupported(w, h))) &&
                // une 4K demande au décodeur le niveau 5 (HEVC) / 5.1 (H.264) : certains appareils 1080p annoncent la taille sans le niveau
                (w <= 1920 && h <= 1088 || when (m) {
                    "video/hevc" -> c.profileLevels.any { it.level >= MediaCodecInfo.CodecProfileLevel.HEVCMainTierLevel5 }
                    "video/avc" -> c.profileLevels.any { it.level >= MediaCodecInfo.CodecProfileLevel.AVCLevel51 }
                    else -> true
                }) &&
                (!dix || m != "video/hevc" || c.profileLevels.any { it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 || it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 || it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus })
        }
        if (!taille) return if (w > 1920 || h > 1088) "image en ${w}×${h} (4K) trop grande pour cet appareil" else "image ${nom(p.Codec)}${if (dix) " 10 bits" else ""} ${w}×${h} non prise en charge"
        return null
    }
}
