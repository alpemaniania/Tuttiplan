package com.mit3l.tuttiplan.ui.agendas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.edition.CouleurAgenda
import com.mit3l.tuttiplan.ui.commun.BarreAvecRetour
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.MessageErreur
import com.mit3l.tuttiplan.ui.evenement.messageErreur

const val TAG_CHAMP_NOM_AGENDA = "champ-nom-agenda"

/** Écran « Agendas » : chaque agenda avec sa couleur, et un interrupteur pour l'afficher ou non. */
@Composable
fun EcranAgendasUi(viewModel: AgendasViewModel, retour: () -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { BarreAvecRetour(stringResource(R.string.ecran_agendas), retour) },
        floatingActionButton = {
            FloatingActionButton(onClick = viewModel::nouveau) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_nouvel_agenda))
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            if (etat.chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (etat.echec) MessageErreur(stringResource(R.string.agenda_ecriture_impossible), Modifier.padding(16.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(etat.lignes, key = { it.calendrier.id }) { ligne ->
                    Ligne(ligne, modifier = { viewModel.modifier(ligne.calendrier) }, afficher = { viewModel.afficher(ligne.calendrier.id, it) })
                }
            }
        }
    }
    etat.edition?.let { DialogueAgenda(it, viewModel) }
    etat.suppression?.let { s ->
        AlertDialog(
            onDismissRequest = viewModel::annuler,
            title = { Text(stringResource(R.string.supprimer_agenda_titre, s.calendrier.nom)) },
            text = {
                Text(
                    if (s.nombreEvenements == 0) {
                        stringResource(R.string.supprimer_agenda_vide)
                    } else {
                        pluralStringResource(R.plurals.supprimer_agenda_evenements, s.nombreEvenements, s.nombreEvenements)
                    },
                )
            },
            confirmButton = { TextButton(onClick = viewModel::supprimer) { Text(stringResource(R.string.action_supprimer)) } },
            dismissButton = { TextButton(onClick = viewModel::annuler) { Text(stringResource(R.string.action_annuler)) } },
        )
    }
}

@Composable
private fun Ligne(ligne: LigneAgenda, modifier: () -> Unit, afficher: (Boolean) -> Unit) {
    val c = ligne.calendrier
    val couleur = nomCouleur(c.couleur)
    val parDefaut = stringResource(R.string.agenda_par_defaut_marque)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        // Partie gauche : ouvre la modification. TalkBack lit « Perso, bleu, par défaut, bouton ».
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_modifier), onClick = modifier)
                .semantics { contentDescription = listOfNotNull(c.nom, couleur, parDefaut.takeIf { ligne.parDefaut }).joinToString(", ") }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Couleurs.agenda(c.couleur)).clearAndSetSemantics {})
            Spacer(Modifier.width(16.dp))
            Column(Modifier.clearAndSetSemantics {}) {
                Text(c.nom, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (ligne.parDefaut) {
                    Text(parDefaut, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val description = stringResource(R.string.afficher_agenda, c.nom)
        Switch(
            checked = ligne.visible,
            onCheckedChange = afficher,
            modifier = Modifier.padding(end = 16.dp).semantics { contentDescription = description },
        )
    }
}

@Composable
private fun DialogueAgenda(edition: EditionAgenda, viewModel: AgendasViewModel) {
    val b = edition.brouillon
    val erreurs = if (edition.montrerErreurs) b.erreurs() else emptyList()
    AlertDialog(
        onDismissRequest = viewModel::annuler,
        title = { Text(stringResource(if (edition.calendrier == null) R.string.action_nouvel_agenda else R.string.agenda_modifier)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = b.nom,
                    onValueChange = { v -> viewModel.changer { it.copy(nom = v) } },
                    label = { Text(stringResource(R.string.champ_nom)) },
                    isError = erreurs.isNotEmpty(),
                    supportingText = erreurs.firstOrNull()?.let { e -> { Text(stringResource(messageErreur(e))) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag(TAG_CHAMP_NOM_AGENDA),
                )
                Text(stringResource(R.string.champ_couleur), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Palette(b.couleur) { hex -> viewModel.changer { it.copy(couleur = hex) } }
                if (edition.calendrier != null) {
                    if (edition.peutSupprimer) {
                        TextButton(onClick = viewModel::demanderSuppression) {
                            Text(stringResource(R.string.action_supprimer_agenda), color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Text(stringResource(R.string.dernier_agenda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::enregistrer) { Text(stringResource(R.string.action_enregistrer)) } },
        dismissButton = { TextButton(onClick = viewModel::annuler) { Text(stringResource(R.string.action_annuler)) } },
    )
}

/**
 * Les couleurs proposées, en ronds de 6 par ligne. Chacune est un bouton radio lu par son nom
 * (« rouge, sélectionné ») ; la couleur choisie porte une coche, pas seulement un contour.
 */
@Composable
private fun Palette(choisie: String, choisir: (String) -> Unit) {
    // Couleur venue d'ailleurs (agenda importé) : proposée en premier pour pouvoir la garder.
    val options = listOfNotNull(choisie.takeIf { CouleurAgenda.depuis(it) == null }) + CouleurAgenda.entries.map { it.hex }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.chunked(6).forEach { rangee ->
            Row(Modifier.fillMaxWidth()) {
                rangee.forEach { hex ->
                    val selectionnee = hex.equals(choisie, ignoreCase = true)
                    val fond = Couleurs.agenda(hex)
                    val nom = nomCouleur(hex)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(fond)
                            .then(if (selectionnee) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .selectable(selected = selectionnee, role = Role.RadioButton, onClick = { choisir(hex) })
                            .semantics { contentDescription = nom },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selectionnee) Icon(Icons.Default.Check, contentDescription = null, tint = Couleurs.texteSur(fond))
                    }
                }
                // Dernière rangée incomplète : les ronds gardent la même taille.
                repeat(6 - rangee.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Nom de la couleur, lu par TalkBack. */
@Composable
fun nomCouleur(hex: String): String = stringResource(
    when (CouleurAgenda.depuis(hex)) {
        CouleurAgenda.BLEU -> R.string.couleur_bleu
        CouleurAgenda.SARCELLE -> R.string.couleur_sarcelle
        CouleurAgenda.VERT -> R.string.couleur_vert
        CouleurAgenda.OLIVE -> R.string.couleur_olive
        CouleurAgenda.JAUNE -> R.string.couleur_jaune
        CouleurAgenda.ORANGE -> R.string.couleur_orange
        CouleurAgenda.ROUGE -> R.string.couleur_rouge
        CouleurAgenda.ROSE -> R.string.couleur_rose
        CouleurAgenda.VIOLET -> R.string.couleur_violet
        CouleurAgenda.INDIGO -> R.string.couleur_indigo
        CouleurAgenda.MARRON -> R.string.couleur_marron
        CouleurAgenda.GRIS -> R.string.couleur_gris
        null -> R.string.couleur_personnalisee
    },
)
