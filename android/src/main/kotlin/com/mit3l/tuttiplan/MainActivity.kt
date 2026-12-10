package com.mit3l.tuttiplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mit3l.tuttiplan.ui.AppTuttiplan

/** Seule activité de l'app : tous les écrans sont en Compose, dans [AppTuttiplan]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val conteneur = (application as TuttiplanApp).conteneur
        setContent { AppTuttiplan(conteneur) }
    }
}
