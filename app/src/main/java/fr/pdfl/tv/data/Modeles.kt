@file:Suppress("PropertyName")

package fr.pdfl.tv.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Objets renvoyés par le serveur Jellyfin (noms identiques à l'API, champs inconnus ignorés).

val JSON = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true; isLenient = true }

@Serializable
data class Utilisateur(
    val Id: String = "",
    val Name: String = "",
    val HasPassword: Boolean = true,
    val PrimaryImageTag: String? = null,
    val Policy: Politique? = null,
)

@Serializable
data class Politique(val IsAdministrator: Boolean = false)

@Serializable
data class Authentification(val AccessToken: String = "", val User: Utilisateur? = null)

@Serializable
data class ConnexionRapide(val Secret: String = "", val Code: String = "", val Authenticated: Boolean = false)

@Serializable
data class Resultat(val Items: List<Element> = emptyList(), val TotalRecordCount: Int = 0)

@Serializable
data class Element(
    val Id: String = "",
    val Name: String = "",
    val OriginalTitle: String? = null,
    val Type: String = "",
    val Overview: String? = null,
    val Taglines: List<String> = emptyList(),
    val ProductionYear: Int? = null,
    val PremiereDate: String? = null,
    val EndDate: String? = null,
    val Status: String? = null,
    val RunTimeTicks: Long? = null,
    val OfficialRating: String? = null,
    val CommunityRating: Float? = null,
    val CriticRating: Float? = null,
    val Genres: List<String> = emptyList(),
    val ImageTags: Map<String, String> = emptyMap(),
    val BackdropImageTags: List<String> = emptyList(),
    val ParentBackdropImageTags: List<String> = emptyList(),
    val ParentBackdropItemId: String? = null,
    val ParentLogoItemId: String? = null,
    val ParentLogoImageTag: String? = null,
    val ParentThumbItemId: String? = null,
    val ParentThumbImageTag: String? = null,
    val SeriesId: String? = null,
    val SeriesName: String? = null,
    val SeasonId: String? = null,
    val IndexNumber: Int? = null,
    val ParentIndexNumber: Int? = null,
    val ChildCount: Int? = null,
    val RecursiveItemCount: Int? = null,
    val UserData: DonneesUtilisateur? = null,
    val MediaSources: List<Source> = emptyList(),
    val MediaStreams: List<Piste> = emptyList(),
    val Path: String? = null,
    val VideoType: String? = null,
    val RemoteTrailers: List<BandeAnnonce> = emptyList(),
    val ProviderIds: Map<String, String> = emptyMap(),
    val People: List<Personne> = emptyList(),
) {
    val estSerie get() = Type == "Series"
    val estSaga get() = Type == "BoxSet"
    val estEpisode get() = Type == "Episode"
    val vu get() = UserData?.Played == true
    val position get() = UserData?.PlaybackPositionTicks ?: 0L
    val progression: Float
        get() {
            val d = RunTimeTicks ?: return 0f
            if (d <= 0) return 0f
            return (position.toFloat() / d).coerceIn(0f, 1f)
        }
}

@Serializable
data class DonneesUtilisateur(
    val Played: Boolean = false,
    val PlaybackPositionTicks: Long = 0,
    val Likes: Boolean? = null,
    val Rating: Double? = null,
    val IsFavorite: Boolean = false,
    val UnplayedItemCount: Int? = null,
)

@Serializable
data class Source(
    val Id: String = "",
    val Name: String? = null,
    val Path: String? = null,
    val VideoType: String? = null,
    val Container: String? = null,
    val Bitrate: Long? = null,
    val RunTimeTicks: Long? = null,
    val MediaStreams: List<Piste> = emptyList(),
)

@Serializable
data class Piste(
    val Type: String = "",
    val Index: Int = 0,
    val Codec: String? = null,
    val Language: String? = null,
    val Title: String? = null,
    val DisplayTitle: String? = null,
    val Profile: String? = null,
    val IsForced: Boolean = false,
    val IsDefault: Boolean = false,
    val IsHearingImpaired: Boolean = false,
    val IsExternal: Boolean = false,
    val Channels: Int? = null,
    val Width: Int? = null,
    val Height: Int? = null,
    val BitRate: Long? = null,
    val VideoRangeType: String? = null,
    val ColorTransfer: String? = null,
    val DvBlSignalCompatibilityId: Int? = null,
    val RealFrameRate: Float? = null,
    val AverageFrameRate: Float? = null,
)

@Serializable
data class BandeAnnonce(val Url: String? = null, val Name: String? = null)

@Serializable
data class Personne(
    val Id: String = "",
    val Name: String = "",
    val Role: String? = null,
    val Type: String? = null,
    val PrimaryImageTag: String? = null,
)

@Serializable
data class PreferencesAffichage(
    val Id: String? = null,
    val Client: String? = null,
    val CustomPrefs: Map<String, String?> = emptyMap(),
    val SortBy: String? = null,
    val SortOrder: String? = null,
    val RememberIndexing: Boolean = false,
    val RememberSorting: Boolean = false,
    val ScrollDirection: String? = null,
    val ShowBackdrop: Boolean = true,
    val ShowSidebar: Boolean = false,
    val PrimaryImageHeight: Int = 250,
    val PrimaryImageWidth: Int = 250,
    val IndexBy: String? = null,
    val ViewType: String? = null,
)

