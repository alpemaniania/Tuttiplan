package com.mit3l.tuttiplan.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Vues
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.EcranEvenement
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.Libelles

const val TAG_LISTE = "liste-agenda"

/**
 * Événements jour par jour (vue liste, et provisoirement vues jour et semaine).
 * Seuls les jours qui ont des événements sont affichés.
 */
@Composable
fun VueListe(
    etat: EtatAgenda,
    libelles: Libelles,
    ouvrir: (EcranEvenement) -> Unit,
    voirPlusLoin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val joursOccupes = etat.parJour.filterValues { it.isNotEmpty() }.toSortedMap()
    // Marge en bas : le dernier événement peut remonter au-dessus du bouton « + ».
    LazyColumn(modifier.fillMaxSize().testTag(TAG_LISTE), contentPadding = PaddingValues(bottom = 88.dp)) {
        if (etat.tronque) item { Message(stringResource(R.string.agenda_tronque)) }
        if (joursOccupes.isEmpty() && !etat.chargement) item { Message(stringResource(R.string.agenda_vide)) }
        joursOccupes.forEach { (jour, occurrences) ->
            item(key = "jour-$jour") {
                val nom = libelles.jour(jour)
                Text(
                    text = if (jour == etat.aujourdhui) stringResource(R.string.aujourdhui_prefixe, nom) else nom,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (jour == etat.aujourdhui) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            items(occurrences, key = { "$jour-${it.evenement.id}-${CodecTexte.ecrire(it.dateOrigine)}" }) { o ->
                CarteOccurrence(o, etat.couleurs[o.evenement.calendrierId], libelles, etat) { ouvrir(versEcran(o)) }
            }
        }
        if (etat.peutVoirPlusLoin && !etat.chargement) {
            item(key = "plus-loin") {
                TextButton(onClick = voirPlusLoin, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    val n = Vues.JOURS_LISTE.toInt()
                    Text(pluralStringResource(R.plurals.voir_plus_loin, n, n))
                }
            }
        }
    }
}

/** Écran de détail d'une occurrence. */
fun versEcran(o: Occurrence) =
    EcranEvenement(o.evenement.id.toString(), CodecTexte.ecrire(o.debut), CodecTexte.ecrire(o.fin), CodecTexte.ecrire(o.dateOrigine))

@Composable
fun Message(texte: String) {
    Text(texte, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
}

/** Une occurrence : barre de la couleur de l'agenda, titre, horaire, lieu. */
@Composable
private fun CarteOccurrence(o: Occurrence, couleur: String?, libelles: Libelles, etat: EtatAgenda, ouvrir: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = ouvrir),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(Couleurs.agenda(couleur)))
            Column(Modifier.padding(12.dp)) {
                Text(o.evenement.titre, style = MaterialTheme.typography.titleSmall)
                Text(libelles.horaire(o.debut, o.fin, etat.fuseau), style = MaterialTheme.typography.bodyMedium)
                o.evenement.lieu?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
