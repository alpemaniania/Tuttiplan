package com.mit3l.tuttiplan.ui.evenement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.edition.Repetitions
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.ui.commun.BarreAvecRetour
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.ZoneId

/**
 * Détail d'une occurrence : horaire, répétition, rappels, agenda… Boutons « Modifier » et
 * « Supprimer » (avec la question « cet événement / les suivants / tous » pour une série).
 */
@Composable
fun EcranEvenementUi(viewModel: EvenementViewModel, fuseau: ZoneId, retour: () -> Unit, modifier: () -> Unit, termine: () -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val libelles = Libelles(LocalContext.current)
    val pret = etat as? EtatDetail.Pret

    LaunchedEffect(pret?.termine) { if (pret?.termine == true) termine() }

    Scaffold(
        topBar = {
            BarreAvecRetour("", retour) {
                if (pret != null) {
                    IconButton(onClick = modifier) { Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_modifier)) }
                    IconButton(onClick = viewModel::demanderSuppression) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_supprimer))
                    }
                }
            }
        },
    ) { marges ->
        Column(
            modifier = Modifier.fillMaxSize().padding(marges).padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val e = etat) {
                EtatDetail.Chargement -> LinearProgressIndicator()
                EtatDetail.Introuvable -> Text(stringResource(R.string.evenement_introuvable), style = MaterialTheme.typography.bodyLarge)
                is EtatDetail.Pret -> Detail(e, fuseau, libelles)
            }
        }
    }

    if (pret != null && pret.portees.isNotEmpty()) {
        DialoguePortee(stringResource(R.string.portee_titre_supprimer), pret.portees, viewModel::supprimer, viewModel::annuler)
    }
    if (pret?.confirmerSuppression == true) {
        AlertDialog(
            onDismissRequest = viewModel::annuler,
            title = { Text(stringResource(R.string.supprimer_titre)) },
            text = { Text(pret.occurrence.evenement.titre) },
            confirmButton = { TextButton(onClick = { viewModel.supprimer(null) }) { Text(stringResource(R.string.action_supprimer)) } },
            dismissButton = { TextButton(onClick = viewModel::annuler) { Text(stringResource(R.string.action_annuler)) } },
        )
    }
}

@Composable
private fun Detail(etat: EtatDetail.Pret, fuseau: ZoneId, libelles: Libelles) {
    val o = etat.occurrence
    val e = o.evenement
    if (etat.echec) Text(stringResource(R.string.suppression_impossible), color = MaterialTheme.colorScheme.error)
    Text(e.titre, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    Text(libelles.jour(libelles.dateLocale(o.debut, fuseau)), style = MaterialTheme.typography.bodyLarge)
    Text(libelles.horaire(o.debut, o.fin, fuseau), style = MaterialTheme.typography.bodyLarge)
    // Événement prévu dans un autre fuseau : son heure locale, pour éviter les surprises en voyage.
    val debut = o.debut
    if (debut is Moment.Horaire && debut.fuseau.normalized() != fuseau.normalized()) {
        Text(
            "${libelles.horaire(o.debut, o.fin, debut.fuseau)} · ${libelles.fuseau(debut.fuseau, debut.versInstant(fuseau))}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    etat.serie?.let { s -> Text(libelles.repetition(Repetitions.depuis(s.recurrence, s.debut)), style = MaterialTheme.typography.bodyMedium) }
    e.lieu?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    etat.calendrier?.let { c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(Couleurs.agenda(c.couleur)))
            Spacer(Modifier.width(8.dp))
            Text(c.nom, style = MaterialTheme.typography.bodyMedium)
        }
    }
    e.categorie?.let { Text(libelles.categorie(it), style = MaterialTheme.typography.bodyMedium) }
    if (e.rappels.isNotEmpty()) {
        Text(stringResource(R.string.champ_rappels), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        e.rappels.sorted().forEach { Text(libelles.rappel(it, e.journeeEntiere), style = MaterialTheme.typography.bodyMedium) }
    }
    e.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}
