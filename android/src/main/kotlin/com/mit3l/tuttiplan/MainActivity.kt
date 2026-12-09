package com.mit3l.tuttiplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.core.Projet
import com.mit3l.tuttiplan.ui.theme.TuttiplanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TuttiplanTheme {
                Accueil()
            }
        }
    }
}

/** Écran provisoire du jalon 0 : prouve que l'app, le thème et les traductions fonctionnent. */
@Composable
fun Accueil() {
    Scaffold(modifier = Modifier.fillMaxSize()) { marges ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(marges)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.accueil_titre, Projet.NOM),
                style = MaterialTheme.typography.headlineMedium,
                // Annoncé comme un titre par TalkBack.
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.accueil_sous_titre),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AccueilApercu() {
    TuttiplanTheme { Accueil() }
}
