package com.mit3l.tuttiplan

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mit3l.tuttiplan.rappels.NotifieurAndroid
import com.mit3l.tuttiplan.ui.AppTuttiplan
import com.mit3l.tuttiplan.ui.EcranEvenement
import kotlinx.coroutines.flow.MutableStateFlow

/** Seule activité de l'app : tous les écrans sont en Compose, dans [AppTuttiplan]. */
class MainActivity : ComponentActivity() {

    /** Événement à ouvrir (notification de rappel touchée), en attente d'affichage. */
    private val aOuvrir = MutableStateFlow<EcranEvenement?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Après une rotation, l'écran ouvert est déjà restauré : on ne le rouvre pas.
        if (savedInstanceState == null) aOuvrir.value = evenementDe(intent)
        val conteneur = (application as TuttiplanApp).conteneur
        setContent {
            AppTuttiplan(
                conteneur = conteneur,
                aOuvrir = aOuvrir,
                barresSysteme = { sombre ->
                    // Thème choisi dans les réglages, qui peut différer de celui du téléphone.
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { sombre },
                        navigationBarStyle = SystemBarStyle.auto(VOILE_CLAIR, VOILE_SOMBRE) { sombre },
                    )
                },
            )
        }
    }

    /** Notification touchée alors que l'app est déjà ouverte. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        evenementDe(intent)?.let { aOuvrir.value = it }
    }

    private fun evenementDe(intent: Intent?): EcranEvenement? {
        if (intent?.action != NotifieurAndroid.ACTION_OUVRIR) return null
        val id = intent.getStringExtra(NotifieurAndroid.EXTRA_ID) ?: return null
        val debut = intent.getStringExtra(NotifieurAndroid.EXTRA_DEBUT) ?: return null
        val fin = intent.getStringExtra(NotifieurAndroid.EXTRA_FIN) ?: return null
        val origine = intent.getStringExtra(NotifieurAndroid.EXTRA_ORIGINE) ?: return null
        return EcranEvenement(id, debut, fin, origine)
    }

    private companion object {
        // Voiles derrière la barre de navigation à 3 boutons (valeurs par défaut d'AndroidX).
        val VOILE_CLAIR = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val VOILE_SOMBRE = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
