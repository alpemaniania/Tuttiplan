package com.mit3l.tuttiplan.ui.reglages

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.donnees.Reglages
import com.mit3l.tuttiplan.donnees.Theme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class EtatReglages(
    val reglages: Reglages = Reglages(),
    val calendriers: List<Calendrier> = emptyList(),
    /** Agenda proposé pour un nouvel événement (le premier si aucun n'a été choisi). */
    val agendaParDefaut: Calendrier? = null,
    val chargement: Boolean = true,
    val echec: Boolean = false,
)

/** Écran « Réglages ». Chaque changement est enregistré tout de suite (pas de bouton « Enregistrer »). */
class ReglagesViewModel(private val conteneur: Conteneur) : ViewModel() {

    private val echec = MutableStateFlow(false)

    val etat: StateFlow<EtatReglages> = combine(conteneur.reglages.reglages, conteneur.depot.calendriers(), echec) { r, calendriers, e ->
        EtatReglages(
            reglages = r,
            calendriers = calendriers,
            agendaParDefaut = calendriers.firstOrNull { it.id == r.agendaParDefaut } ?: calendriers.firstOrNull(),
            chargement = false,
            echec = e,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EtatReglages())

    fun changerTheme(theme: Theme) = ecrire { conteneur.reglages.changerTheme(theme) }

    fun changerCouleursDynamiques(actives: Boolean) = ecrire { conteneur.reglages.changerCouleursDynamiques(actives) }

    fun choisirAgendaParDefaut(id: UUID) = ecrire { conteneur.reglages.choisirAgendaParDefaut(id) }

    private fun ecrire(action: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { action() }
                .onSuccess { echec.value = false }
                .onFailure {
                    Log.e("ReglagesViewModel", "Réglage non enregistré", it)
                    echec.value = true
                }
        }
    }
}
