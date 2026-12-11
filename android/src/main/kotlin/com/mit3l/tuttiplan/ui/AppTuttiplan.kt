package com.mit3l.tuttiplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.ui.agenda.AgendaViewModel
import com.mit3l.tuttiplan.ui.agenda.EcranAgendaUi
import com.mit3l.tuttiplan.ui.commun.EcranBientot
import com.mit3l.tuttiplan.ui.evenement.EcranEvenementUi
import com.mit3l.tuttiplan.ui.evenement.EcranFormulaireUi
import com.mit3l.tuttiplan.ui.evenement.EvenementViewModel
import com.mit3l.tuttiplan.ui.evenement.FormulaireViewModel
import com.mit3l.tuttiplan.ui.theme.TuttiplanTheme

/**
 * L'app entière : thème + navigation entre écrans.
 *
 * La « pile » contient les écrans ouverts ; le bouton retour d'Android retire le dernier.
 * Chaque écran a ses propres ViewModel, détruits quand on le quitte.
 */
@Composable
fun AppTuttiplan(conteneur: Conteneur) {
    TuttiplanTheme {
        val pile = rememberNavBackStack(EcranAgenda)
        val retour: () -> Unit = { if (pile.size > 1) pile.removeAt(pile.lastIndex) }
        // Après un enregistrement ou une suppression : retour à l'agenda, qui se met à jour seul.
        val revenirAgenda: () -> Unit = { while (pile.size > 1) pile.removeAt(pile.lastIndex) }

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
                entry<EcranAgendas> { EcranBientot(stringResource(R.string.ecran_agendas), retour) }
                entry<EcranReglages> { EcranBientot(stringResource(R.string.ecran_reglages), retour) }
            },
        )
    }
}
