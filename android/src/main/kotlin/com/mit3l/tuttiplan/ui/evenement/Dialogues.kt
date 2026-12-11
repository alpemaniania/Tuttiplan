package com.mit3l.tuttiplan.ui.evenement

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.edition.Portee
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

/** Message à afficher pour une erreur du formulaire. */
fun messageErreur(e: ErreurValidation): Int = when (e) {
    ErreurValidation.TITRE_VIDE -> R.string.erreur_titre_vide
    ErreurValidation.TITRE_TROP_LONG -> R.string.erreur_titre_trop_long
    ErreurValidation.LIEU_TROP_LONG -> R.string.erreur_lieu_trop_long
    ErreurValidation.DESCRIPTION_TROP_LONGUE -> R.string.erreur_description_trop_longue
    ErreurValidation.FIN_AVANT_DEBUT -> R.string.erreur_fin_avant_debut
    ErreurValidation.FIN_REPETITION_AVANT_DEBUT -> R.string.erreur_fin_repetition
    ErreurValidation.AUCUN_JOUR_DE_REPETITION -> R.string.erreur_aucun_jour
    ErreurValidation.TROP_DE_RAPPELS -> R.string.erreur_trop_de_rappels
    // Erreurs que le formulaire ne peut pas produire : message générique.
    else -> R.string.enregistrement_impossible
}

/** Calendrier du mois ; la date est échangée en minuit UTC, comme le veut le composant. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueDate(initiale: LocalDate, choisir: (LocalDate) -> Unit, annuler: () -> Unit) {
    val etat = rememberDatePickerState(initialSelectedDateMillis = initiale.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = annuler,
        confirmButton = {
            TextButton(onClick = {
                val millis = etat.selectedDateMillis
                if (millis == null) annuler() else choisir(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.action_annuler)) } },
    ) {
        DatePicker(etat)
    }
}

/** Cadran des heures, en 12 h ou 24 h selon le réglage du téléphone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueHeure(initiale: LocalTime, choisir: (LocalTime) -> Unit, annuler: () -> Unit) {
    val etat = rememberTimePickerState(initiale.hour, initiale.minute, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(stringResource(R.string.choisir_heure)) },
        text = { TimePicker(etat) },
        confirmButton = { TextButton(onClick = { choisir(LocalTime.of(etat.hour, etat.minute)) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.action_annuler)) } },
    )
}

/** Liste des fuseaux horaires, avec recherche (« paris », « new york », « tokyo »…). */
@Composable
fun DialogueFuseau(actuel: ZoneId, instant: Instant, libelles: Libelles, choisir: (ZoneId) -> Unit, annuler: () -> Unit) {
    var recherche by rememberSaveable { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    // Fuseaux « Continent/Ville » ; les anciens noms (Etc/GMT+3, SystemV/…) sont écartés.
    val tous = remember {
        ZoneId.getAvailableZoneIds()
            .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .sorted()
            .map(ZoneId::of)
    }
    val liste = remember(recherche) {
        val texte = recherche.trim()
        if (texte.isEmpty()) {
            listOf(actuel) + tous.filter { it != actuel }
        } else {
            tous.filter { z ->
                listOf(z.id.replace('_', ' '), TimeZone.getTimeZone(z).getDisplayName(locale)).any { it.contains(texte, ignoreCase = true) }
            }
        }
    }
    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(stringResource(R.string.champ_fuseau)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = recherche,
                    onValueChange = { recherche = it },
                    label = { Text(stringResource(R.string.fuseau_rechercher)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (liste.isEmpty()) Text(stringResource(R.string.fuseau_aucun_resultat))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(liste, key = { it.id }) { z ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { choisir(z) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(libelles.fuseau(z, instant), style = MaterialTheme.typography.bodyLarge)
                                Text(z.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (z == actuel) Icon(Icons.Default.Check, contentDescription = null)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.action_annuler)) } },
    )
}

@Composable
fun nomPortee(p: Portee): String = stringResource(
    when (p) {
        Portee.CETTE_OCCURRENCE -> R.string.portee_cette_occurrence
        Portee.CETTE_ET_LES_SUIVANTES -> R.string.portee_suivantes
        Portee.TOUTE_LA_SERIE -> R.string.portee_toute_la_serie
    },
)

/** « Cet événement / cet événement et les suivants / tous les événements ». */
@Composable
fun DialoguePortee(titre: String, portees: List<Portee>, choisir: (Portee) -> Unit, annuler: () -> Unit) {
    var choix by rememberSaveable(portees) { mutableStateOf(portees.first()) }
    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(titre) },
        text = {
            Column(Modifier.selectableGroup()) {
                portees.forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = p == choix, onClick = { choix = p }, role = Role.RadioButton)
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = p == choix, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(nomPortee(p), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choisir(choix) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.action_annuler)) } },
    )
}
