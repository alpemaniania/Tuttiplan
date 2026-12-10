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
                entry<EcranEvenement> { cle -> EcranEvenementUi(cle, conteneur, retour) }
                entry<EcranNouvelEvenement> { EcranBientot(stringResource(R.string.action_nouvel_evenement), retour) }
                entry<EcranAgendas> { EcranBientot(stringResource(R.string.ecran_agendas), retour) }
                entry<EcranReglages> { EcranBientot(stringResource(R.string.ecran_reglages), retour) }
            },
        )
    }
}
