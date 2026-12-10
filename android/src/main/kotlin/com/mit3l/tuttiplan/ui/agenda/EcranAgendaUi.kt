package com.mit3l.tuttiplan.ui.agenda

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.EcranAgendas
import com.mit3l.tuttiplan.ui.EcranEvenement
import com.mit3l.tuttiplan.ui.EcranNouvelEvenement
import com.mit3l.tuttiplan.ui.EcranReglages
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.ZoneId

/**
 * Écran d'accueil : l'agenda.
 *
 * Provisoire (PR 3) : les occurrences de la période en liste par jour. Les grilles
 * semaine, jour et mois arrivent dans les étapes suivantes du jalon.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranAgendaUi(viewModel: AgendaViewModel, ouvrir: (NavKey) -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val libelles = Libelles(LocalContext.current)
    val fuseau = etat.fuseau

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(libelles.plage(etat.plage), modifier = Modifier.testTag(TAG_TITRE), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    TextButton(onClick = viewModel::revenirAujourdhui) { Text(stringResource(R.string.action_aujourdhui)) }
                    MenuVues(etat.plage.vue, viewModel::choisirVue)
                    MenuPlus(ouvrir)
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { ouvrir(EcranNouvelEvenement(etat.plage.reference.toString())) }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_nouvel_evenement))
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = viewModel::precedent) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.action_precedent))
                }
                IconButton(onClick = viewModel::suivant) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.action_suivant))
                }
            }
            if (etat.chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                etat.erreur -> Message(stringResource(R.string.agenda_erreur))
                !etat.chargement && etat.occurrences.isEmpty() -> Message(stringResource(R.string.agenda_vide))
                else -> ListeParJour(etat, libelles, fuseau, ouvrir)
            }
        }
    }
}

const val TAG_TITRE = "titre-agenda"
const val TAG_LISTE = "liste-agenda"

@Composable
private fun MenuVues(vueActuelle: Vue, choisir: (Vue) -> Unit) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { ouvert = true }) {
            Icon(Icons.Default.DateRange, contentDescription = stringResource(R.string.action_choisir_vue))
        }
        DropdownMenu(expanded = ouvert, onDismissRequest = { ouvert = false }) {
            Vue.entries.forEach { vue ->
                DropdownMenuItem(
                    text = { Text(nomVue(vue)) },
                    onClick = { ouvert = false; choisir(vue) },
                    // La vue actuelle est cochée (et annoncée comme telle par TalkBack).
                    trailingIcon = if (vue == vueActuelle) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null,
                )
            }
        }
    }
}

@Composable
private fun MenuPlus(ouvrir: (NavKey) -> Unit) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { ouvert = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_plus))
        }
        DropdownMenu(expanded = ouvert, onDismissRequest = { ouvert = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.ecran_agendas)) }, onClick = { ouvert = false; ouvrir(EcranAgendas) })
            DropdownMenuItem(text = { Text(stringResource(R.string.ecran_reglages)) }, onClick = { ouvert = false; ouvrir(EcranReglages) })
        }
    }
}

@Composable
fun nomVue(vue: Vue): String = stringResource(
    when (vue) {
        Vue.JOUR -> R.string.vue_jour
        Vue.SEMAINE -> R.string.vue_semaine
        Vue.MOIS -> R.string.vue_mois
        Vue.LISTE -> R.string.vue_liste
    },
)

@Composable
private fun Message(texte: String) {
    Text(texte, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
}

@Composable
private fun ListeParJour(etat: EtatAgenda, libelles: Libelles, fuseau: ZoneId, ouvrir: (NavKey) -> Unit) {
    val parJour = etat.occurrences.groupBy { libelles.dateLocale(it.debut, fuseau) }.toSortedMap()
    LazyColumn(Modifier.fillMaxSize().testTag(TAG_LISTE)) {
        if (etat.tronque) item { Message(stringResource(R.string.agenda_tronque)) }
        parJour.forEach { (jour, occurrences) ->
            item(key = "jour-$jour") {
                Text(
                    text = libelles.jour(jour),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (jour == etat.aujourdhui) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            items(occurrences, key = { "${it.evenement.id}-${CodecTexte.ecrire(it.dateOrigine)}" }) { o ->
                CarteOccurrence(o, libelles, fuseau) {
                    ouvrir(EcranEvenement(o.evenement.id.toString(), CodecTexte.ecrire(o.debut), CodecTexte.ecrire(o.fin), CodecTexte.ecrire(o.dateOrigine)))
                }
            }
        }
    }
}

@Composable
private fun CarteOccurrence(o: Occurrence, libelles: Libelles, fuseau: ZoneId, ouvrir: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = ouvrir),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(o.evenement.titre, style = MaterialTheme.typography.titleSmall)
            Text(libelles.horaire(o.debut, o.fin, fuseau), style = MaterialTheme.typography.bodyMedium)
            o.evenement.lieu?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
