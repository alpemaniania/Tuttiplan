package com.mit3l.tuttiplan.ui.commun

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R

/**
 * Ligne « bouton radio + texte », sélectionnable sur toute sa largeur (cible tactile large,
 * lue « Texte, bouton radio, sélectionné » par TalkBack).
 */
@Composable
fun LigneRadio(texte: String, choisi: Boolean, modifier: Modifier = Modifier, choisir: () -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = choisi, onClick = choisir, role = Role.RadioButton)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = choisi, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(texte, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Dialogue « un seul choix parmi plusieurs », validé par OK. */
@Composable
fun <T> DialogueChoix(
    titre: String,
    options: List<T>,
    initial: T,
    nom: @Composable (T) -> String,
    choisir: (T) -> Unit,
    annuler: () -> Unit,
) {
    var choix by remember(options) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(titre) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                options.forEach { o -> LigneRadio(nom(o), o == choix) { choix = o } }
            }
        },
        confirmButton = { TextButton(onClick = { choisir(choix) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.action_annuler)) } },
    )
}
