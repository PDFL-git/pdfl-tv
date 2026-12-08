package fr.pdfl.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import fr.pdfl.tv.ui.AppPdfl
import fr.pdfl.tv.ui.ThemePdfl

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.preparer(this)
        setContent { ThemePdfl { AppPdfl() } }
    }
}
