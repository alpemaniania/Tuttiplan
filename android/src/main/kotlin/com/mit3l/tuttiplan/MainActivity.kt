package com.mit3l.tuttiplan

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mit3l.tuttiplan.ui.AppTuttiplan

/** Seule activité de l'app : tous les écrans sont en Compose, dans [AppTuttiplan]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val conteneur = (application as TuttiplanApp).conteneur
        setContent {
            AppTuttiplan(conteneur) { sombre ->
                // Thème choisi dans les réglages, qui peut différer de celui du téléphone.
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { sombre },
                    navigationBarStyle = SystemBarStyle.auto(VOILE_CLAIR, VOILE_SOMBRE) { sombre },
                )
            }
        }
    }

    private companion object {
        // Voiles derrière la barre de navigation à 3 boutons (valeurs par défaut d'AndroidX).
        val VOILE_CLAIR = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val VOILE_SOMBRE = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
