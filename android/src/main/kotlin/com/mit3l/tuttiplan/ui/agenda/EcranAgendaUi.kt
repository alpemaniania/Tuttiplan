package com.mit3l.tuttiplan.ui.agenda

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.ui.EcranAgendas
import com.mit3l.tuttiplan.ui.EcranNouvelEvenement
import com.mit3l.tuttiplan.ui.EcranReglages
import com.mit3l.tuttiplan.ui.commun.Libelles
import kotlin.math.abs

const val TAG_TITRE = "titre-agenda"
const val TAG_BANDEAU_NOTIFICATIONS = "bandeau-notifications"

/**
 * Écran d'accueil : l'agenda, dans la vue choisie.
 * Glisser le doigt vers la gauche ou la droite change de période (comme les flèches).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranAgendaUi(viewModel: AgendaViewModel, ouvrir: (NavKey) -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val maintenant by viewModel.maintenant.collectAsStateWithLifecycle()
    val libelles = Libelles(LocalContext.current)

    Scaffold(
        topBar = {
            TopAppBar(
                // La période est affichée entre les flèches, où elle a la place de passer sur deux lignes.
                title = {},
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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::precedent) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.action_precedent))
                }
                Text(
                    libelles.plage(etat.plage),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(TAG_TITRE)
                        // Titre de l'écran pour TalkBack, relu à chaque changement de période.
                        .semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                )
                IconButton(onClick = viewModel::suivant) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.action_suivant))
                }
            }
            if (etat.chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (etat.proposerNotifications) BandeauNotifications(viewModel)
            Box(Modifier.fillMaxSize().balayage(viewModel::precedent, viewModel::suivant)) {
                when {
                    etat.erreur -> Message(stringResource(R.string.agenda_erreur))
                    etat.plage.vue == Vue.MOIS -> GrilleMois(etat, libelles, viewModel::ouvrirJour)
                    etat.plage.vue == Vue.LISTE -> VueListe(etat, libelles, ouvrir = { ouvrir(it) }, voirPlusLoin = viewModel::voirPlusLoin)
                    else -> VueHoraire(
                        etat = etat,
                        maintenant = maintenant,
                        libelles = libelles,
                        ouvrir = { ouvrir(it) },
                        ouvrirJour = viewModel::ouvrirJour,
                        creer = { jour, heure -> ouvrir(EcranNouvelEvenement(jour.toString(), heure.toString())) },
                    )
                }
            }
        }
    }
}

/**
 * « Les rappels ne s'affichent pas » quand les notifications sont coupées, avec un bouton vers
 * les réglages d'Android. Vérifié à chaque retour sur l'écran.
 */
@Composable
private fun BandeauNotifications(viewModel: AgendaViewModel) {
    var autorisees by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        autorisees = viewModel.notificationsAutorisees()
        onPauseOrDispose {}
    }
    if (autorisees) return
    val contexte = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().testTag(TAG_BANDEAU_NOTIFICATIONS)) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Notifications, contentDescription = null)
            Text(
                stringResource(R.string.notifications_coupees),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            TextButton(onClick = {
                contexte.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexte.packageName),
                )
            }) { Text(stringResource(R.string.action_activer)) }
            IconButton(onClick = viewModel::masquerBandeauNotifications) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_fermer))
            }
        }
    }
}

/** Seuil de glissement horizontal pour changer de période. */
private val SEUIL_BALAYAGE = 80.dp

/** Glisser vers la gauche = période suivante (à l'inverse pour les langues écrites de droite à gauche). */
@Composable
private fun Modifier.balayage(precedent: () -> Unit, suivant: () -> Unit): Modifier {
    val droiteAGauche = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seuil = with(LocalDensity.current) { SEUIL_BALAYAGE.toPx() }
    val avant by rememberUpdatedState(precedent)
    val apres by rememberUpdatedState(suivant)
    return pointerInput(droiteAGauche, seuil) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (abs(total) >= seuil) {
                    val versLaGauche = total < 0
                    if (versLaGauche != droiteAGauche) apres() else avant()
                }
            },
        ) { _, delta -> total += delta }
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
