package fr.pdfl.tv.data

import java.util.Locale

/**
 * Règle de la maison pour les pistes (même règle que la fiche web et pdfl-pistes) :
 * audio en français (VFF avant VFQ, jamais commentaire / audiodescription) ;
 * sous-titres : audio français → SRT français FORCÉ (sinon aucun) ; autre langue → SRT français COMPLET.
 */
object Pistes {
    private val tag = Regex("\\[([a-z]{2,3}(?:-[a-z0-9]{2,4})?)\\]", RegexOption.IGNORE_CASE)
    /** Mots entre crochets qui ne sont pas des langues (« [FR] : [SRT] [FULL] », « EN : PGS SDH »). */
    private val pasLangue = setOf("pgs", "srt", "sdh", "full", "forced", "force", "cc", "ass", "ssa", "sup", "vff", "vfq", "vfi", "vf", "vf2",
        "vo", "vost", "vostfr", "dts", "ac3", "eac3", "aac", "hdr", "dv", "sub", "subs", "ad", "fil", "les", "des", "une")
    private val prefixe = Regex("^\\s*\\[?([a-z]{2,3}(?:-[a-z0-9]{2,4})?)\\]?\\s*:", RegexOption.IGNORE_CASE)
    private fun code(p: Piste): String {
        val t = "${p.Title ?: ""} ${p.DisplayTitle ?: ""}"
        tag.findAll(t).map { it.groupValues[1].lowercase(Locale.ROOT) }.firstOrNull { it.substringBefore('-') !in pasLangue }?.let { return it }
        prefixe.find(p.Title ?: "")?.groupValues?.get(1)?.lowercase(Locale.ROOT)?.takeIf { it.substringBefore('-') !in pasLangue }?.let { return it }
        // langue écrite en toutes lettres dans le nom de la piste (« Français VFF DTS-HD MA 7.1 ») : plus fiable
        // que l'étiquette du fichier, parfois fausse (Divergente 3 : toutes les pistes étiquetées « div »)
        val nom = (p.Title ?: "").lowercase(Locale.ROOT)
        motsLangue.firstOrNull { (re, _) -> re.containsMatchIn(nom) }?.let { return it.second }
        return (p.Language ?: "").lowercase(Locale.ROOT)
    }

    private val motsLangue: List<Pair<Regex, String>> = listOf(
        "\\b(vfq|qu[ée]b[ée]cois|canadien)" to "fr-ca",
        "\\b(fran[çc]ais|french|truefrench|vff|vfi|vf2?)\\b" to "fr",
        "\\b(anglais|english)\\b" to "en",
        "\\b(allemand|german|deutsch)\\b" to "de",
        "\\b(espagnol|spanish|espa[ñn]ol|castellano|castillan)\\b" to "es",
        "\\b(italien|italian|italiano)\\b" to "it",
        "\\b(japonais|japanese)\\b" to "ja",
        "\\b(portugais|portuguese|portugu[êe]s)\\b" to "pt",
        "\\b(n[ée]erlandais|dutch|flamand)\\b" to "nl",
        "\\b(russe|russian)\\b" to "ru",
        "\\b(chinois|chinese|mandarin|cantonais|cantonese)\\b" to "zh",
        "\\b(cor[ée]en|korean)\\b" to "ko",
        "\\b(arabe|arabic)\\b" to "ar",
    ).map { (motif, code) -> Regex(motif) to code }
    fun estFr(p: Piste) = Regex("^(fr|fre|fra)(-|$)").containsMatchIn(code(p))
    fun vfq(p: Piste) = Regex("^(fr|fre|fra)-ca$").matches(code(p)) || Regex("\\bVFQ\\b|qu[ée]b", RegexOption.IGNORE_CASE).containsMatchIn(p.Title ?: "")
    private fun titre(p: Piste) = "${p.Title ?: ""} ${p.DisplayTitle ?: ""}"
    fun force(p: Piste) = if (p.Role != null) p.Role == "force" else forceNom(p)
    fun sdh(p: Piste) = if (p.Role != null) p.Role == "sdh" else sdhNom(p)
    private fun forceNom(p: Piste) = p.IsForced || Regex("forced|forcé", RegexOption.IGNORE_CASE).containsMatchIn(titre(p))
    private fun sdhNom(p: Piste) = p.IsHearingImpaired || Regex("\\bsdh\\b", RegexOption.IGNORE_CASE).containsMatchIn(titre(p))

    /**
     * Pistes de sous-titres mal nommées (Divergente 3 : « Forcés » contient les complets, « Complets » le SDH,
     * « SDH » les forcés) : le nombre de sous-titres décide. Par langue : la piste qui en a beaucoup moins
     * que les autres = forcée ; s'il y a une piste SDH, c'est celle qui en a le plus ; les autres = complètes.
     */
    fun corriger(pistes: List<Piste>): List<Piste> {
        val st = pistes.filter { it.Type == "Subtitle" && !annexe(it) }
        if (st.size < 2 || st.any { (it.Images ?: 0) <= 0 }) return pistes
        val roles = mutableMapOf<Int, String>()
        // par langue, VFF / VFQ à part, et images (PGS) à part du texte (SRT) : leurs nombres ne se comparent pas
        st.groupBy { Triple(langue(it), vfq(it), srt(it)) }.values.filter { it.size >= 2 }.forEach { g ->
            val max = g.maxOf { it.Images!! }
            val forcees = g.filter { it.Images!! < max * 0.35 || forceNom(it) && it.Images!! < max * 0.6 }
            val autres = (g - forcees.toSet()).sortedByDescending { it.Images!! }
            forcees.forEach { roles[it.Index] = "force" }
            val avecSdh = g.count { sdhNom(it) } == 1 && autres.size >= 2 && autres[0].Images!! > autres[1].Images!! * 1.03
            autres.forEachIndexed { k, p -> roles[p.Index] = if (avecSdh && k == 0) "sdh" else if (!avecSdh && sdhNom(p) && !forceNom(p)) "sdh" else "complet" }
        }
        if (roles.isEmpty()) return pistes
        return pistes.map { p -> roles[p.Index]?.let { p.copy(Role = it) } ?: p }
    }
    fun srt(p: Piste) = Regex("subrip|srt", RegexOption.IGNORE_CASE).containsMatchIn(p.Codec ?: "")
    /** « Commentary by director Peter Jackson and Fran Walsh » → « Peter Jackson, Fran Walsh » ; « Staff #1 » → « équipe 1 ». */
    fun qui(p: Piste): String {
        var t = Regex("(?i).*?\\b(by|par|de|with|avec)\\s+").replaceFirst(p.Title ?: "", "")
        if (t == (p.Title ?: "") || !(p.Title ?: "").contains("comment", true)) return ""
        t = t.replace(Regex("(?i)\\b(the\\s+)?(director|co-?writers?|writers?|producers?|réalisateur|scénaristes?|composer)\\b[/ ,]*"), "")
            .replace(Regex("(?i)\\bactors\\b|\\bcast\\b"), "acteurs").replace(Regex("(?i)\\bstaff\\s*#?\\s*(\\d+)"), "équipe $1")
            .replace(Regex("(?i)\\bstaff\\b|\\bcrew\\b"), "équipe").replace(Regex("(?i)\\s+(and|et|&)\\s+"), ", ")
            .replace(Regex("\\s+"), " ").trim(' ', ',', '/')
        return if (t.length > 46) t.take(44).trimEnd(' ', ',') + "…" else t
    }
    private fun annexe(p: Piste) = Regex("comment|\\bAD\\b|audio ?descr|descripti", RegexOption.IGNORE_CASE).containsMatchIn(p.Title ?: "")

    fun audioParDefaut(p: List<Piste>): Piste? {
        val au = p.filter { it.Type == "Audio" }.sortedBy { it.Index }
        val utiles = au.filterNot { annexe(it) }
        val fr = utiles.filter { estFr(it) }
        return fr.firstOrNull { !vfq(it) } ?: fr.firstOrNull() ?: utiles.firstOrNull() ?: au.firstOrNull()
    }

    /** Formats que tout appareil sait décoder lui-même (sans les envoyer tels quels à l'ampli). */
    private val DECODABLES = listOf("eac3", "ac3", "aac", "opus", "mp3", "flac", "vorbis")
    fun decodable(p: Piste) = (p.Codec ?: "").lowercase(Locale.ROOT).let { c -> c in DECODABLES || c.startsWith("pcm") }

    /** Repli quand l'appareil n'arrive pas à jouer le son (TrueHD, DTS-HD… refusés) : même langue, format décodable
     *  (E-AC-3 > AC-3 > AAC…), sinon n'importe quelle langue décodable. */
    fun audioCompatible(p: List<Piste>, actuelle: Piste?): Piste? {
        val au = p.filter { it.Type == "Audio" && decodable(it) && !annexe(it) }
        val rang = { x: Piste -> DECODABLES.indexOf((x.Codec ?: "").lowercase(Locale.ROOT)).let { if (it < 0) 9 else it } }
        val memeLangue = au.filter { actuelle == null || estFr(it) == estFr(actuelle) && (estFr(it) || code(it) == code(actuelle)) }
        return (memeLangue.ifEmpty { au.filter { estFr(it) } }.ifEmpty { au })
            .sortedWith(compareBy<Piste>({ vfq(it) }, { rang(it) }, { -(it.Channels ?: 0) }, { it.Index })).firstOrNull()
    }

    /** Index Jellyfin du sous-titre à afficher selon la langue de l'audio ; null = aucun. */
    fun sousTitreSelon(p: List<Piste>, audio: Piste?): Piste? {
        val audioFr = audio?.let { estFr(it) } ?: true
        val st = p.filter { it.Type == "Subtitle" && estFr(it) && !annexe(it) }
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
        val extra = if (annexe(p)) (if ((p.Title ?: "").contains("comment", true)) " · commentaire" + qui(p).let { if (it.isEmpty()) "" else " ($it)" } else " · audiodescription") else ""
        return "${langue(p)} ($f${if (ch.isNotEmpty()) " $ch" else ""})$extra"
    }

    fun nomSousTitre(p: Piste): String {
        val c = (p.Codec ?: "").lowercase(Locale.ROOT)
        val f = when { c.contains("pgs") -> "PGS"; c == "subrip" || c == "srt" -> "SRT"; c.contains("ass") || c.contains("ssa") -> "ASS"; else -> c.uppercase(Locale.ROOT) }
        if (annexe(p)) return langue(p) + (if ((p.Title ?: "").contains("comment", true)) " · commentaire" + qui(p).let { if (it.isEmpty()) "" else " ($it)" } else " · audiodescription")
        return langue(p) + (if (force(p)) " forcé" else if (sdh(p)) " SDH" else " complet") + " ($f)"
    }
}

/**
 * Associe nos pistes (numéros du serveur) à celles du lecteur (mpv ou ExoPlayer) d'un même type :
 * d'abord par le nom de la piste (unique), sinon par l'ordre dans le fichier.
 * Évite les décalages quand le lecteur ne voit pas les pistes comme ffprobe (2e piste vidéo Dolby Vision…).
 */
object Correspondance {
    private fun norme(t: String?) = (t ?: "").trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    fun <T> associer(nos: List<Piste>, leurs: List<T>, nom: (T) -> String?): Map<Int, T> {
        val r = mutableMapOf<Int, T>()
        val pris = mutableSetOf<Int>()
        nos.forEach { p ->
            val n = norme(p.Title)
            if (n.isEmpty()) return@forEach
            val memes = leurs.indices.filter { norme(nom(leurs[it])) == n }
            if (memes.size == 1 && nos.count { norme(it.Title) == n } == 1) { r[p.Index] = leurs[memes[0]]; pris += memes[0] }
        }
        nos.forEachIndexed { k, p ->
            if (p.Index in r) return@forEachIndexed
            val i = if (k in leurs.indices && k !in pris) k else leurs.indices.firstOrNull { it !in pris } ?: return@forEachIndexed
            r[p.Index] = leurs[i]; pris += i
        }
        return r
    }
}

