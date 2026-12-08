package fr.pdfl.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import fr.pdfl.tv.data.MiseAJour
import fr.pdfl.tv.data.Nouveaute
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Au lancement (et au retour dans l'appli) : nouvelle version sur GitHub ? → « Installer » en un clic. */
@Composable
fun FenetreMiseAJour() {
    val ctx = LocalContext.current
    val portee = rememberCoroutineScope()
    var nouveaute by remember { mutableStateOf<Nouveaute?>(null) }
    var plusTard by remember { mutableStateOf(false) }
    var progression by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf("") }
    var verifie by remember { mutableStateOf(0L) }
    LifecycleResumeEffect(Unit) {
        if (System.currentTimeMillis() - verifie > 30 * 60_000 && progression == null) {
            verifie = System.currentTimeMillis()
            portee.launch { MiseAJour.verifier()?.let { nouveaute = it; plusTard = false } }
        }
        onPauseOrDispose { }
    }
    val n = nouveaute ?: return
    if (plusTard) return
    val premier = remember { FocusRequester() }
    Dialog(onDismissRequest = { if (progression == null) plusTard = true }) {
        Column(Modifier.width(620.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)).padding(28.dp)) {
            Text("Nouvelle version de PDFL", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Version 0.${n.numero} (tu as la 0.${MiseAJour.versionActuelle})", color = Couleurs.gris, fontSize = 16.sp)
            if (n.notes.isNotBlank()) Text(n.notes, color = Color(0xFFE5E5E5), fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(22.dp))
            val p = progression
            if (p != null) {
                Text("Téléchargement… ${(p * 100).toInt()} %", color = Color.White, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF))) {
                    Box(Modifier.fillMaxWidth(p).height(6.dp).background(Couleurs.rouge))
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Bouton("Installer", principal = true, modifier = Modifier.focusRequester(premier)) {
                    if (!MiseAJour.peutInstaller(ctx)) {
                        message = "Autorise PDFL à installer des applis (« Sources inconnues »), reviens avec Retour, puis Installer."
                        MiseAJour.demanderAutorisation(ctx)
                    } else {
                        message = ""; progression = 0f
                        portee.launch {
                            runCatching { MiseAJour.installer(ctx, n) { progression = it } }
                                .onFailure { message = "Échec : ${it.message}" }
                            progression = null
                        }
                    }
                }
                Bouton("Plus tard") { plusTard = true }
            }
            if (message.isNotEmpty()) Text(message, color = Couleurs.rouge, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
        }
    }
    LaunchedEffect(n.numero) { delay(200); runCatching { premier.requestFocus() } }
}
