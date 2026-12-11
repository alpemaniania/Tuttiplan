package com.mit3l.tuttiplan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.donnees.Reglages
import com.mit3l.tuttiplan.donnees.Theme
import com.mit3l.tuttiplan.ui.agenda.AgendaViewModel
import com.mit3l.tuttiplan.ui.agenda.EcranAgendaUi
import com.mit3l.tuttiplan.ui.agendas.AgendasViewModel
import com.mit3l.tuttiplan.ui.agendas.EcranAgendasUi
import com.mit3l.tuttiplan.ui.evenement.EcranEvenementUi
import com.mit3l.tuttiplan.ui.evenement.EcranFormulaireUi
import com.mit3l.tuttiplan.ui.evenement.EvenementViewModel
import com.mit3l.tuttiplan.ui.evenement.FormulaireViewModel
import com.mit3l.tuttiplan.ui.reglages.EcranReglagesUi
import com.mit3l.tuttiplan.ui.reglages.ReglagesViewModel
import com.mit3l.tuttiplan.ui.theme.TuttiplanTheme
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * L'app entière : thème (choisi dans les réglages) + navigation entre écrans.
 *
 * La « pile » contient les écrans ouverts ; le bouton retour d'Android retire le dernier.
 * Chaque écran a ses propres ViewModel, détruits quand on le quitte.
 */
@Composable
fun AppTuttiplan(
    conteneur: Conteneur,
    aOuvrir: MutableStateFlow<EcranEvenement?> = MutableStateFlow(null),
    barresSysteme: (sombre: Boolean) -> Unit = {},
) {
    // Avant la lecture des réglages (quelques millisecondes) : thème du téléphone.
    val reglages = conteneur.reglages.reglages.collectAsStateWithLifecycle(initialValue = null).value ?: Reglages()
    val sombre = when (reglages.theme) {
        Theme.SYSTEME -> isSystemInDarkTheme()
        Theme.CLAIR -> false
        Theme.SOMBRE -> true
    }
    // Icônes de la barre d'état (heure, batterie) lisibles sur le fond choisi.
    LaunchedEffect(sombre) { barresSysteme(sombre) }
    TuttiplanTheme(sombre = sombre, couleursDynamiques = reglages.couleursDynamiques) {
        val pile = rememberNavBackStack(EcranAgenda)
        val retour: () -> Unit = { if (pile.size > 1) pile.removeAt(pile.lastIndex) }
        // Après un enregistrement ou une suppression : retour à l'agenda, qui se met à jour seul.
        val revenirAgenda: () -> Unit = { while (pile.size > 1) pile.removeAt(pile.lastIndex) }
        // Notification de rappel touchée : détail de l'événement, par-dessus l'agenda.
        val evenement by aOuvrir.collectAsStateWithLifecycle()
        LaunchedEffect(evenement) {
            evenement?.let {
                revenirAgenda()
                pile.add(it)
                aOuvrir.value = null
            }
        }

        NavDisplay(
            backStack = pile,
            onBack = retour,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<EcranAgenda> {
                    EcranAgendaUi(
                        viewModel = viewModel { AgendaViewModel(conteneur) },
                        ouvrir = { pile.add(it) },
                    )
                }
                entry<EcranEvenement> { cle ->
                    EcranEvenementUi(
                        viewModel = viewModel { EvenementViewModel(conteneur, cle) },
                        fuseau = conteneur.fuseau(),
                        retour = retour,
                        modifier = { pile.add(EcranModifierEvenement(cle.id, cle.debut, cle.fin, cle.dateOrigine)) },
                        termine = revenirAgenda,
                    )
                }
                entry<EcranNouvelEvenement> { cle ->
                    EcranFormulaireUi(viewModel { FormulaireViewModel(conteneur, cle) }, fermer = retour, termine = revenirAgenda)
                }
                entry<EcranModifierEvenement> { cle ->
                    EcranFormulaireUi(viewModel { FormulaireViewModel(conteneur, cle) }, fermer = retour, termine = revenirAgenda)
                }
                entry<EcranAgendas> { EcranAgendasUi(viewModel { AgendasViewModel(conteneur) }, retour) }
                entry<EcranReglages> { EcranReglagesUi(viewModel { ReglagesViewModel(conteneur) }, retour) }
            },
        )
    }
}
