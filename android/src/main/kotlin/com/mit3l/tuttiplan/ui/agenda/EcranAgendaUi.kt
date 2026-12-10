package com.mit3l.tuttiplan.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.ui.EcranAgendas
import com.mit3l.tuttiplan.ui.EcranNouvelEvenement
import com.mit3l.tuttiplan.ui.EcranReglages
import com.mit3l.tuttiplan.ui.commun.Libelles

const val TAG_TITRE = "titre-agenda"

/**
 * Écran d'accueil : l'agenda, dans la vue choisie.
 *
 * Vues jour et semaine : provisoirement en liste, leurs grilles horaires arrivent à l'étape suivante.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranAgendaUi(viewModel: AgendaViewModel, ouvrir: (NavKey) -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val libelles = Libelles(LocalContext.current)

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
                etat.plage.vue == Vue.MOIS -> GrilleMois(etat, libelles, viewModel::ouvrirJour)
                else -> VueListe(etat, libelles, ouvrir = { ouvrir(it) }, voirPlusLoin = viewModel::voirPlusLoin)
            }
        }
    }
}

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
                    // La vue actuelle est cochée.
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
