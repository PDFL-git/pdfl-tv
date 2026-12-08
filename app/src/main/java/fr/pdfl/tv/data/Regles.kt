package fr.pdfl.tv.data

import java.util.Locale

/** Badges d'un film (mêmes règles que l'interface web PDFL : résolution, source, HDR, son). */
object Badges {
    data class Badge(val texte: String, val type: Type)
    enum class Type { RESOLUTION, SOURCE, AUTRE }

    fun de(e: Element): List<Badge> {
        if (e.MediaSources.size > 1) return commun(e.MediaSources.map { un(it.MediaStreams, it.Path, it.VideoType) })
        val s = e.MediaSources.firstOrNull()
        return un(if (e.MediaStreams.isNotEmpty()) e.MediaStreams else s?.MediaStreams ?: emptyList(), e.Path ?: s?.Path, e.VideoType ?: s?.VideoType)
    }

    fun deSource(s: Source) = un(s.MediaStreams, s.Path, s.VideoType)

    private fun remuxProbable(p: List<Piste>): Boolean {
        val v = p.firstOrNull { it.Type == "Video" } ?: return false
        if ((v.VideoRangeType ?: "").contains("WithEL", true)) return true
        val sansPerte = p.any { it.Type == "Audio" && (Regex("truehd|flac|pcm", RegexOption.IGNORE_CASE).containsMatchIn(it.Codec ?: "") ||
            ((it.Codec ?: "").contains("dts", true) && Regex("ma|master", RegexOption.IGNORE_CASE).containsMatchIn("${it.Profile} ${it.DisplayTitle}"))) }
        val k4 = (v.Width ?: 0) >= 3200 || (v.Height ?: 0) >= 2000
        return sansPerte && (v.BitRate ?: 0) >= (if (k4) 35_000_000 else 18_000_000)
    }

    private fun un(p: List<Piste>, chemin: String?, videoType: String?): List<Badge> {
        val out = mutableListOf<Badge>()
        val v = p.firstOrNull { it.Type == "Video" }
        if (v != null) {
            val w = v.Width ?: 0; val h = v.Height ?: 0
            when {
                w >= 3200 || h >= 2000 -> out += Badge("4K", Type.RESOLUTION)
                w >= 1800 || h >= 1000 -> out += Badge("1080p", Type.RESOLUTION)
                w >= 1200 || h >= 700 -> out += Badge("720p", Type.RESOLUTION)
            }
            val r = v.VideoRangeType ?: ""
            if (r.contains("DOVI", true)) out += Badge("DV", Type.AUTRE)
            val baseHdr10 = r.contains("DOVI", true) && (v.DvBlSignalCompatibilityId in listOf(1, 6) || (v.ColorTransfer ?: "").contains("smpte2084", true))
            when {
                r.contains("HDR10Plus", true) -> out += Badge("HDR10+", Type.AUTRE)
                r.contains("HDR10", true) || baseHdr10 -> out += Badge("HDR10", Type.AUTRE)
                r.contains("HLG", true) -> out += Badge("HLG", Type.AUTRE)
                r.contains("HDR", true) -> out += Badge("HDR", Type.AUTRE)
            }
        }
        val a = p.filter { it.Type == "Audio" }
        val txt = a.joinToString(" | ") { "${it.Profile} ${it.DisplayTitle} ${it.Title}" }
        val codecs = a.map { "${it.Codec ?: ""} ${it.Profile ?: ""}".lowercase(Locale.ROOT) }
        var spatial = false
        if (txt.contains("atmos", true)) { out += Badge("ATMOS", Type.AUTRE); spatial = true }
        if (Regex("DTS[:\\- ]?X", RegexOption.IGNORE_CASE).containsMatchIn(txt)) { out += Badge("DTS:X", Type.AUTRE); spatial = true }
        if (!spatial) when {
            codecs.any { it.contains("truehd") } -> out += Badge("TRUEHD", Type.AUTRE)
            codecs.any { it.startsWith("dts") && Regex("ma|master").containsMatchIn(it) } -> out += Badge("DTS-HD MA", Type.AUTRE)
            codecs.any { it.startsWith("flac") } -> out += Badge("FLAC", Type.AUTRE)
            codecs.any { it.startsWith("pcm") } -> out += Badge("PCM", Type.AUTRE)
        }
        val c = chemin ?: ""
        val nom = c.substringAfterLast('/').substringAfterLast('\\')
        fun m(re: String) = Regex(re, RegexOption.IGNORE_CASE).containsMatchIn(nom)
        val bdmv = videoType == "BluRay" || videoType == "Iso" || Regex("[\\\\/]BDMV([\\\\/]|$)|\\.iso$", RegexOption.IGNORE_CASE).containsMatchIn(c)
        var src = when {
            bdmv -> "BDMV"
            m("custom") && m("x265") && m("pdfl") -> "UPSCALE"
            m("remux") -> "REMUX"
            m("web[ ._-]?dl") -> "WEB-DL"
            m("webrip") -> "WEBRIP"
            m("(^|[ ._-])web([ ._-]|$)") -> "WEB-DL"
            m("hdlight|4klight") -> "HDLIGHT"
            m("blu[ ._-]?ray|bdrip") && m("x26[45]|h[ ._-]?26[45]|hevc|avc") -> "HDLIGHT"
            m("blu[ ._-]?ray|bdrip") -> "BLURAY"
            else -> ""
        }
        if ((src.isEmpty() || src == "BLURAY") && remuxProbable(p)) src = "REMUX"
        if (src.isNotEmpty()) {
            val i = out.indexOfFirst { it.type == Type.RESOLUTION }
            out.add(i + 1, Badge(src, Type.SOURCE))
        }
        return out
    }

    /** Badges réunis (film en plusieurs versions, saga) : « 4K/1080p », « BDMV/REMUX », HDR et son communs. */
    fun commun(listes: List<List<Badge>>): List<Badge> {
        if (listes.isEmpty()) return emptyList()
        val out = mutableListOf<Badge>()
        val ordreRes = listOf("4K", "1080p", "720p")
        val res = listes.flatMap { l -> l.filter { it.type == Type.RESOLUTION }.flatMap { it.texte.split("/") } }.distinct()
            .sortedBy { ordreRes.indexOf(it).let { i -> if (i < 0) 9 else i } }
        if (res.isNotEmpty()) out += Badge(res.joinToString("/"), Type.RESOLUTION)
        val ordreSrc = listOf("BDMV", "REMUX", "WEB-DL", "WEBRIP", "UPSCALE", "HDLIGHT", "BLURAY")
        val srcs = listes.flatMap { l -> l.filter { it.type == Type.SOURCE }.flatMap { it.texte.split("/") } }.distinct()
            .sortedBy { ordreSrc.indexOf(it).let { i -> if (i < 0) 9 else i } }
        if (srcs.isNotEmpty()) out += Badge(srcs.joinToString("/"), Type.SOURCE)
        // HDR / son : seulement ce que toutes les versions ont
        val autres = listes.map { l -> l.filter { it.type == Type.AUTRE }.map { it.texte }.toSet() }
        autres.reduce { a, b -> a intersect b }.forEach { out += Badge(it, Type.AUTRE) }
        return out
    }
}

/**
 * Règle de la maison pour les pistes (même règle que la fiche web et pdfl-pistes) :
 * audio en français (VFF avant VFQ, jamais commentaire / audiodescription) ;
 * sous-titres : audio français → SRT français FORCÉ (sinon aucun) ; autre langue → SRT français COMPLET.
 */
object Pistes {
    private val tag = Regex("\\[([a-z]{2,3}(?:-[a-z0-9]{2,4})?)\\]", RegexOption.IGNORE_CASE)
    private fun code(p: Piste): String {
        val t = "${p.Title ?: ""} ${p.DisplayTitle ?: ""}"
        return (tag.find(t)?.groupValues?.get(1) ?: p.Language ?: "").lowercase(Locale.ROOT)
    }
    fun estFr(p: Piste) = Regex("^(fr|fre|fra)(-|$)").containsMatchIn(code(p))
    fun vfq(p: Piste) = Regex("^(fr|fre|fra)-ca$").matches(code(p)) || Regex("\\bVFQ\\b|qu[ée]b", RegexOption.IGNORE_CASE).containsMatchIn(p.Title ?: "")
    private fun titre(p: Piste) = "${p.Title ?: ""} ${p.DisplayTitle ?: ""}"
    fun force(p: Piste) = p.IsForced || Regex("forced|forcé", RegexOption.IGNORE_CASE).containsMatchIn(titre(p))
    fun sdh(p: Piste) = p.IsHearingImpaired || Regex("\\bsdh\\b", RegexOption.IGNORE_CASE).containsMatchIn(titre(p))
    fun srt(p: Piste) = Regex("subrip|srt", RegexOption.IGNORE_CASE).containsMatchIn(p.Codec ?: "")
    private fun annexe(p: Piste) = Regex("comment|\\bAD\\b|audio ?descr|descripti", RegexOption.IGNORE_CASE).containsMatchIn(p.Title ?: "")

    fun audioParDefaut(p: List<Piste>): Piste? {
        val au = p.filter { it.Type == "Audio" }.sortedBy { it.Index }
        val utiles = au.filterNot { annexe(it) }
        val fr = utiles.filter { estFr(it) }
        return fr.firstOrNull { !vfq(it) } ?: fr.firstOrNull() ?: utiles.firstOrNull() ?: au.firstOrNull()
    }

    /** Index Jellyfin du sous-titre à afficher selon la langue de l'audio ; null = aucun. */
    fun sousTitreSelon(p: List<Piste>, audio: Piste?): Piste? {
        val audioFr = audio?.let { estFr(it) } ?: true
        val st = p.filter { it.Type == "Subtitle" && estFr(it) }
        fun pref(l: List<Piste>) = l.sortedWith(compareBy<Piste>({ vfq(it) }, { !srt(it) }, { it.Index })).firstOrNull()
        return if (audioFr) pref(st.filter { force(it) })
        else pref(st.filter { !force(it) && !sdh(it) }) ?: pref(st.filter { !force(it) })
    }

    private val noms = mapOf("fr" to "Français", "fre" to "Français", "fra" to "Français", "en" to "Anglais", "eng" to "Anglais",
        "de" to "Allemand", "ger" to "Allemand", "deu" to "Allemand", "es" to "Espagnol", "spa" to "Espagnol", "it" to "Italien", "ita" to "Italien",
        "ja" to "Japonais", "jpn" to "Japonais", "pt" to "Portugais", "por" to "Portugais", "nl" to "Néerlandais", "dut" to "Néerlandais", "nld" to "Néerlandais",
        "ru" to "Russe", "rus" to "Russe", "zh" to "Chinois", "chi" to "Chinois", "zho" to "Chinois", "ko" to "Coréen", "kor" to "Coréen")

    fun langue(p: Piste): String {
        val c = code(p)
        if (c.isEmpty() || c == "und") return "Inconnu"
        if (Regex("^(fr|fre|fra)-ca$").matches(c)) return "Français VFQ"
        val base = c.substringBefore('-')
        return noms[base] ?: runCatching { Locale(base).getDisplayLanguage(Locale.FRENCH).replaceFirstChar { it.uppercase() } }.getOrNull()?.takeIf { it.isNotBlank() && it.lowercase() != base } ?: c.uppercase()
    }

    fun nomAudio(p: Piste): String {
        val t = "${p.Profile} ${p.DisplayTitle} ${p.Title}"; val c = (p.Codec ?: "").lowercase(Locale.ROOT)
        var f = when {
            c == "truehd" -> "TrueHD"
            c.startsWith("dts") -> if (Regex("ma\\b|hd ma|master", RegexOption.IGNORE_CASE).containsMatchIn(t)) "DTS-HD MA" else if (Regex("hra|high res", RegexOption.IGNORE_CASE).containsMatchIn(t)) "DTS-HD HRA" else "DTS"
            c == "eac3" -> "Dolby Digital+"
            c == "ac3" -> "Dolby Digital"
            c == "flac" -> "FLAC"
            c.startsWith("pcm") -> "PCM"
            c == "aac" -> "AAC"
            else -> (p.Codec ?: "").uppercase(Locale.ROOT)
        }
        if (t.contains("atmos", true)) f += " Atmos" else if (Regex("DTS[:\\- ]?X", RegexOption.IGNORE_CASE).containsMatchIn(t)) f = "DTS:X"
        val ch = when (val n = p.Channels ?: 0) { 0 -> ""; in 8..99 -> "7.1"; 6, 7 -> "5.1"; 2 -> "2.0"; 1 -> "1.0"; else -> "$n canaux" }
        val extra = if (annexe(p)) (if ((p.Title ?: "").contains("comment", true)) " · commentaire" else " · audiodescription") else ""
        return "${langue(p)} ($f${if (ch.isNotEmpty()) " $ch" else ""})$extra"
    }

    fun nomSousTitre(p: Piste): String {
        val c = (p.Codec ?: "").lowercase(Locale.ROOT)
        val f = when { c.contains("pgs") -> "PGS"; c == "subrip" || c == "srt" -> "SRT"; c.contains("ass") || c.contains("ssa") -> "ASS"; else -> c.uppercase(Locale.ROOT) }
        return langue(p) + (if (force(p)) " forcé" else if (sdh(p)) " SDH" else "") + " ($f)"
    }
}
