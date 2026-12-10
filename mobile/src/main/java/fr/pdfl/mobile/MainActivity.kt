package fr.pdfl.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import fr.pdfl.mobile.ui.AppPdfl
import fr.pdfl.mobile.ui.ThemePdfl

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#141414")))
        super.onCreate(savedInstanceState)
        App.preparer(this)
        fr.pdfl.mobile.data.Alertes.programmer(this)
        fr.pdfl.mobile.ui.OuvertureNotif.lire(intent)
        setContent { ThemePdfl { AppPdfl() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        fr.pdfl.mobile.ui.OuvertureNotif.lire(intent)
    }
}
