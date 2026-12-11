package com.mit3l.tuttiplan.ui.evenement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.edition.FinRepetition
import com.mit3l.tuttiplan.core.edition.Frequence
import com.mit3l.tuttiplan.core.edition.Repetition
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields

/** Les choix du haut du dialogue. */
private sealed interface Choix {
    data object Aucune : Choix
    data object Personnalisee : Choix
    data class Reguliere(val frequence: Frequence) : Choix
}

private enum class TypeFin { JAMAIS, DATE, FOIS }

/**
 * Réglage de la répétition. Une règle venue d'un autre agenda (« personnalisée ») reste
 * proposée telle quelle tant qu'on ne choisit pas autre chose.
 */
@Composable
fun DialogueRepetition(
    initiale: Repetition,
    dateDebut: LocalDate,
    libelles: Libelles,
    choisir: (Repetition) -> Unit,
    annuler: () -> Unit,
) {
    val reguliere = initiale as? Repetition.Reguliere
    var choix by remember {
        mutableStateOf(
            when (initiale) {
                Repetition.Aucune -> Choix.Aucune
                is Repetition.Personnalisee -> Choix.Personnalisee
                is Repetition.Reguliere -> Choix.Reguliere(initiale.frequence)
            },
        )
    }
    var intervalle by remember { mutableStateOf((reguliere?.intervalle ?: 1).toString()) }
    var jours by remember { mutableStateOf(reguliere?.jours?.ifEmpty { null } ?: setOf(dateDebut.dayOfWeek)) }
    val finInitiale = reguliere?.fin
    var typeFin by remember {
        mutableStateOf(
            when (finInitiale) {
                is FinRepetition.Le -> TypeFin.DATE
                is FinRepetition.Apres -> TypeFin.FOIS
                else -> TypeFin.JAMAIS
            },
        )
    }
    var dateFin by remember { mutableStateOf((finInitiale as? FinRepetition.Le)?.date ?: dateDebut.plusMonths(1)) }
    var fois by remember { mutableStateOf(((finInitiale as? FinRepetition.Apres)?.fois ?: 10).toString()) }
    var choisirDateFin by remember { mutableStateOf(false) }

    val intervalleValide = intervalle.toIntOrNull()?.takeIf { it in 1..Repetition.INTERVALLE_MAX }
    val foisValide = fois.toIntOrNull()?.takeIf { it in 1..FinRepetition.MAX }
    val resultat: Repetition? = when (val c = choix) {
        Choix.Aucune -> Repetition.Aucune
        Choix.Personnalisee -> initiale
        is Choix.Reguliere -> {
            val fin = when (typeFin) {
                TypeFin.JAMAIS -> FinRepetition.Jamais
                TypeFin.DATE -> FinRepetition.Le(dateFin)
                TypeFin.FOIS -> foisValide?.let { FinRepetition.Apres(it) }
            }
            if (intervalleValide == null || fin == null) {
                null
            } else {
                Repetition.Reguliere(c.frequence, intervalleValide, if (c.frequence == Frequence.HEBDOMADAIRE) jours else emptySet(), fin)
            }
        }
    }

    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(stringResource(R.string.champ_repetition)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.selectableGroup()) {
                    val options = buildList {
                        add(Choix.Aucune)
                        Frequence.entries.forEach { add(Choix.Reguliere(it)) }
                        if (initiale is Repetition.Personnalisee) add(Choix.Personnalisee)
                    }
                    options.forEach { o ->
                        LigneRadio(
                            texte = when (o) {
                                Choix.Aucune -> stringResource(R.string.repetition_aucune)
                                Choix.Personnalisee -> stringResource(R.string.repetition_personnalisee)
                                is Choix.Reguliere -> libelles.repetition(Repetition.Reguliere(o.frequence))
                            },
                            choisi = o == choix,
                            choisir = { choix = o },
                        )
                    }
                }
                val c = choix
                if (c is Choix.Reguliere) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    OutlinedTextField(
                        value = intervalle,
                        onValueChange = { v -> intervalle = v.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.repetition_intervalle)) },
                        supportingText = { intervalleValide?.let { Text(libelles.repetition(Repetition.Reguliere(c.frequence, it))) } },
                        isError = intervalleValide == null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("repetition-intervalle"),
                    )
                    if (c.frequence == Frequence.HEBDOMADAIRE) {
                        Text(stringResource(R.string.repetition_jours), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                        JoursDeLaSemaine(jours, libelles) { jours = it }
                        if (jours.isEmpty()) Text(stringResource(R.string.erreur_aucun_jour), color = MaterialTheme.colorScheme.error)
                    }
                    Text(stringResource(R.string.repetition_fin), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    Column(Modifier.selectableGroup()) {
                        LigneRadio(stringResource(R.string.repetition_fin_jamais), typeFin == TypeFin.JAMAIS) { typeFin = TypeFin.JAMAIS }
                        LigneRadio(stringResource(R.string.repetition_fin_date), typeFin == TypeFin.DATE) { typeFin = TypeFin.DATE }
                        if (typeFin == TypeFin.DATE) {
                            ChampChoix(stringResource(R.string.repetition_fin_date), libelles.dateCourte(dateFin), Modifier.padding(start = 48.dp)) {
                                choisirDateFin = true
                            }
                        }
                        LigneRadio(stringResource(R.string.repetition_fin_fois), typeFin == TypeFin.FOIS) { typeFin = TypeFin.FOIS }
                        if (typeFin == TypeFin.FOIS) {
                            OutlinedTextField(
                                value = fois,
                                onValueChange = { v -> fois = v.filter(Char::isDigit).take(3) },
                                label = { Text(stringResource(R.string.repetition_nombre_de_fois)) },
                                isError = foisValide == null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { resultat?.let(choisir) }, enabled = resultat != null) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.action_annuler)) } },
    )

    if (choisirDateFin) {
        DialogueDate(dateFin, { dateFin = it; choisirDateFin = false }, { choisirDateFin = false })
    }
}

@Composable
private fun LigneRadio(texte: String, choisi: Boolean, choisir: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = choisi, onClick = choisir, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = choisi, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(texte, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Sept boutons ronds « L M M J V S D » à cocher, dans l'ordre de la semaine du pays (lundi en
 * France, dimanche aux États-Unis). TalkBack lit le nom complet du jour et s'il est coché.
 */
@Composable
private fun JoursDeLaSemaine(choisis: Set<DayOfWeek>, libelles: Libelles, changer: (Set<DayOfWeek>) -> Unit) {
    val premier = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
    Row(Modifier.fillMaxWidth()) {
        (0L until 7L).map { premier.plus(it) }.forEach { jour ->
            val coche = jour in choisis
            val nom = libelles.nomJour(jour)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (coche) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .toggleable(value = coche, role = Role.Checkbox, onValueChange = { changer(if (it) choisis + jour else choisis - jour) })
                    .semantics { contentDescription = nom },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    libelles.nomJourEtroit(jour),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (coche) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
