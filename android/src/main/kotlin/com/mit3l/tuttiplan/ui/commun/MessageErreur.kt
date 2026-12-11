package com.mit3l.tuttiplan.ui.commun

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/** Message d'erreur en rouge, annoncé par TalkBack dès qu'il apparaît. */
@Composable
fun MessageErreur(texte: String, modifier: Modifier = Modifier) {
    Text(
        texte,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            error(texte)
        },
    )
}
