package fr.pdfl.bureau

import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data

/** Image du serveur (PNG, JPEG ou GIF animé), images décodées gardées en mémoire par adresse. */
object ImagesAnimees {
    class Anim(val images: List<ImageBitmap>, val durees: List<Int>)
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Anim>()

    suspend fun charger(url: String): Anim? = cache[url] ?: withContext(Dispatchers.IO) {
        runCatching {
            val req = okhttp3.Request.Builder().url(url).build()
            val octets = App.serveur.http.newCall(req).execute().use { r -> if (!r.isSuccessful) null else r.body?.bytes() } ?: return@runCatching null
            decoder(octets)
        }.onFailure { Journal.ecrire("image animée : ${it.message}") }.getOrNull()?.also { cache[url] = it }
    }

    /** Toutes les images d'un GIF (chacune complète, en tenant compte de celle dont elle dépend). */
    private fun decoder(octets: ByteArray): Anim {
        val codec = Codec.makeFromData(Data.makeFromBytes(octets))
        val info = codec.imageInfo
        val n = maxOf(1, codec.frameCount)
        val infos = if (n > 1) codec.framesInfo else emptyArray()
        val images = ArrayList<ImageBitmap>(); val durees = ArrayList<Int>()
        val decodees = ArrayList<Bitmap>()
        for (i in 0 until n) {
            val b = Bitmap(); b.allocPixels(info)
            val dep = if (n > 1) infos[i].requiredFrame else -1
            if (dep >= 0) decodees[dep].readPixels()?.let { b.installPixels(info, it, info.minRowBytes) }
            codec.readPixels(b, i)
            b.setImmutable()
            decodees.add(b)
            images.add(b.asComposeImageBitmap())
            durees.add(if (n > 1) infos[i].duration.coerceAtLeast(20) else 0)
        }
        return Anim(images, durees)
    }
}

/** Affiche une image du serveur ; un GIF animé est joué en boucle. */
@Composable
fun ImageAnimee(url: String?, description: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    if (url == null) return
    val anim by produceState<ImagesAnimees.Anim?>(null, url) { value = ImagesAnimees.charger(url) }
    val a = anim ?: return
    var i by remember(a) { mutableIntStateOf(0) }
    if (a.images.size > 1) LaunchedEffect(a) {
        while (true) { delay(a.durees[i].toLong()); i = (i + 1) % a.images.size }
    }
    Image(a.images[i.coerceIn(0, a.images.size - 1)], description, modifier, contentScale = contentScale)
}

/** Couleurs des prez PDFL : violet → rose. */
val DegradePdfl = Brush.horizontalGradient(listOf(Color(0xFFC084FC), Color(0xFFF472B6), Color(0xFFFF1493)))

/** Logo de l'appli : image choisie par l'administrateur (GIF animé possible) + « PDFL » en dégradé violet / rose. */
@Composable
fun LogoPdfl(taille: Dp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(taille * 0.25f)) {
        // version du logo relue sur le serveur à l'affichage (un logo changé ailleurs apparaît sans relancer l'appli)
        val version by androidx.compose.runtime.produceState(App.serveur.logo) { value = runCatching { App.serveur.rafraichirLogo() }.getOrDefault(App.serveur.logo) }
        if (version != null) App.serveur.urlLogo()?.let { ImageAnimee(it, "logo", Modifier.size(taille * 1.25f).clip(RoundedCornerShape(taille * 0.2f))) }
        BasicText(androidx.compose.ui.text.buildAnnotatedString {
            // « PDFL TV » : même taille, espace resserrée
            append("PDFL")
            withStyle(androidx.compose.ui.text.SpanStyle(fontSize = (taille.value * 0.5f).sp)) { append(" ") }
            append("TV")
        }, style = TextStyle(brush = DegradePdfl, fontSize = (taille.value).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    }
}
