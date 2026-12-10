package fr.pdfl.mobile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.pdfl.mobile.data.MiseAJour
import fr.pdfl.mobile.data.Nouveaute
import kotlinx.coroutines.launch

/** Au lancement (et au retour dans l'appli) : nouvelle version sur GitHub ? → « Installer ». */
@Composable
fun FenetreMiseAJour() {
    val ctx = LocalContext.current
    val portee = rememberCoroutineScope()
    var nouveaute by remember { mutableStateOf<Nouveaute?>(null) }
    var plusTard by remember { mutableStateOf(false) }
    var progression by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf("") }
    var verifie by remember { mutableLongStateOf(0L) }
    LifecycleResumeEffect(Unit) {
        if (System.currentTimeMillis() - verifie > 30 * 60_000 && progression == null) {
            verifie = System.currentTimeMillis()
            portee.launch { MiseAJour.verifier()?.let { nouveaute = it; plusTard = false } }
        }
        onPauseOrDispose { }
    }
    val n = nouveaute ?: return
    if (plusTard) return
    AlertDialog(
        onDismissRequest = { if (progression == null) plusTard = true },
        title = { Text("Nouvelle version de PDFL") },
        text = {
            Column {
                Text("Version 0.${n.numero} (tu as la 0.${MiseAJour.versionActuelle})", color = Couleurs.gris)
                if (n.notes.isNotBlank()) Text(n.notes, modifier = Modifier.padding(top = 8.dp))
                progression?.let { p ->
                    Text("Téléchargement… ${(p * 100).toInt()} %", modifier = Modifier.padding(top = 12.dp))
                    LinearProgressIndicator({ p }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Couleurs.rose)
                }
                if (message.isNotEmpty()) Text(message, color = Couleurs.rose, modifier = Modifier.padding(top = 10.dp))
            }
        },
        confirmButton = {
            if (progression == null) TextButton({
                if (!MiseAJour.peutInstaller(ctx)) {
                    message = "Autorise PDFL à installer des applis, reviens dans PDFL, puis Installer."
                    MiseAJour.demanderAutorisation(ctx)
                } else {
                    message = ""; progression = 0f
                    portee.launch {
                        runCatching { MiseAJour.installer(ctx, n) { progression = it } }.onFailure { message = "Échec : ${it.message}" }
                        progression = null
                    }
                }
            }) { Text("Installer") }
        },
        dismissButton = { if (progression == null) TextButton({ plusTard = true }) { Text("Plus tard") } },
    )
}
