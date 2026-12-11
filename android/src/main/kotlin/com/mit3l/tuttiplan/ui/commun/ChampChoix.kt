package com.mit3l.tuttiplan.ui.commun

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Champ qui ouvre un choix (date, heure, répétition…) : l'étiquette en petit, la valeur dessous.
 * TalkBack lit « Début, mer. 10 mars 2027, bouton ».
 */
@Composable
fun ChampChoix(etiquette: String, valeur: String, modifier: Modifier = Modifier, ouvrir: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = ouvrir)
            .padding(vertical = 8.dp, horizontal = 4.dp),
    ) {
        Text(etiquette, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valeur, style = MaterialTheme.typography.bodyLarge)
    }
}
