package com.mit3l.tuttiplan.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.LocalDate

const val TAG_GRILLE_MOIS = "grille-mois"

/** Nombre maximal d'événements écrits dans une case ; au-delà, « +2 ». */
private const val MAX_PAR_CASE = 3

/**
 * Vue mois : une grille de semaines complètes. Toucher un jour ouvre la vue jour.
 *
 * Pour TalkBack, chaque case est un seul bouton qui annonce la date et ses événements
 * (« Aujourd'hui, mercredi 10 mars : Dentiste, Répétition »).
 */
@Composable
fun GrilleMois(etat: EtatAgenda, libelles: Libelles, ouvrirJour: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val semaines = etat.plage.jours.chunked(7)
    Column(modifier.fillMaxSize().padding(horizontal = 4.dp).testTag(TAG_GRILLE_MOIS)) {
        // En-tête « lun. mar. … » : lu par TalkBack dans chaque case, inutile de le répéter.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            semaines.firstOrNull()?.forEach { jour ->
                Text(
                    libelles.jourSemaineCourt(jour),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                )
            }
        }
        semaines.forEach { semaine ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                semaine.forEach { jour ->
                    CaseJour(
                        jour = jour,
                        occurrences = etat.parJour[jour].orEmpty(),
                        dansLeMois = jour.month == etat.plage.reference.month,
                        estAujourdhui = jour == etat.aujourdhui,
                        etat = etat,
                        libelles = libelles,
                        ouvrir = { ouvrirJour(jour) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CaseJour(
    jour: LocalDate,
    occurrences: List<Occurrence>,
    dansLeMois: Boolean,
    estAujourdhui: Boolean,
    etat: EtatAgenda,
    libelles: Libelles,
    ouvrir: () -> Unit,
    modifier: Modifier,
) {
    val nomJour = libelles.jour(jour).let { if (estAujourdhui) stringResource(R.string.aujourdhui_prefixe, it) else it }
    val contenu = if (occurrences.isEmpty()) stringResource(R.string.aucun_evenement) else occurrences.joinToString(", ") { it.evenement.titre }
    val description = stringResource(R.string.jour_et_evenements, nomJour, contenu)

    Column(
        modifier = modifier
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .clickable(onClick = ouvrir)
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .alpha(if (dansLeMois) 1f else 0.45f)
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Le contenu visible est remplacé, pour TalkBack, par la description de la case.
        Column(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (estAujourdhui) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    libelles.numeroJour(jour),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (estAujourdhui) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
            occurrences.take(MAX_PAR_CASE).forEach { o ->
                val fond = Couleurs.agenda(etat.couleurs[o.evenement.calendrierId])
                Text(
                    text = o.evenement.titre,
                    style = MaterialTheme.typography.labelSmall,
                    color = Couleurs.texteSur(fond),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(3.dp))
                        .background(fond)
                        .padding(horizontal = 2.dp),
                )
            }
            if (occurrences.size > MAX_PAR_CASE) {
                Text(
                    stringResource(R.string.et_n_autres, occurrences.size - MAX_PAR_CASE),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}
