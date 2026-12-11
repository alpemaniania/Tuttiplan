package com.mit3l.tuttiplan.ui.commun

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R

/** Barre du haut avec un bouton retour (flèche inversée automatiquement en arabe, hébreu…). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarreAvecRetour(titre: String, retour: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(titre) },
        navigationIcon = {
            IconButton(onClick = retour) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_retour))
            }
        },
        actions = actions,
    )
}

/** Écran pas encore construit (arrive dans une prochaine étape du jalon). */
@Composable
fun EcranBientot(titre: String, retour: () -> Unit) {
    Scaffold(topBar = { BarreAvecRetour(titre, retour) }) { marges ->
        Text(
            text = stringResource(R.string.bientot),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxSize().padding(marges).padding(24.dp),
        )
    }
}
