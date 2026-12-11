package com.mit3l.tuttiplan.ui.agendas

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.edition.BrouillonCalendrier
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.donnees.DepotAgenda
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** Un agenda dans la liste. */
data class LigneAgenda(val calendrier: Calendrier, val visible: Boolean, val parDefaut: Boolean)

/** Dialogue de création ([calendrier] null) ou de modification d'un agenda. */
data class EditionAgenda(
    val calendrier: Calendrier?,
    val brouillon: BrouillonCalendrier,
    val peutSupprimer: Boolean = false,
    val montrerErreurs: Boolean = false,
)

/** Confirmation avant de supprimer [calendrier] et ses [nombreEvenements] événements. */
data class SuppressionAgenda(val calendrier: Calendrier, val nombreEvenements: Int)

data class EtatAgendas(
    val lignes: List<LigneAgenda> = emptyList(),
    val chargement: Boolean = true,
    val edition: EditionAgenda? = null,
    val suppression: SuppressionAgenda? = null,
    /** La dernière écriture a échoué. */
    val echec: Boolean = false,
)

/** Écran « Agendas » : liste, création, modification, affichage et suppression des agendas. */
class AgendasViewModel(private val conteneur: Conteneur) : ViewModel() {

    private data class Dialogues(val edition: EditionAgenda? = null, val suppression: SuppressionAgenda? = null, val echec: Boolean = false)

    private val dialogues = MutableStateFlow(Dialogues())

    val etat: StateFlow<EtatAgendas> = combine(conteneur.depot.calendriers(), conteneur.reglages.reglages, dialogues) { calendriers, reglages, d ->
        // Agenda par défaut absent ou supprimé : c'est le premier qui est proposé (voir le formulaire).
        val parDefaut = calendriers.firstOrNull { it.id == reglages.agendaParDefaut } ?: calendriers.firstOrNull()
        EtatAgendas(
            lignes = calendriers.map { LigneAgenda(it, visible = it.id !in reglages.agendasMasques, parDefaut = it == parDefaut) },
            chargement = false,
            edition = d.edition,
            suppression = d.suppression,
            echec = d.echec,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EtatAgendas())

    private val calendriers get() = etat.value.lignes.map { it.calendrier }

    fun nouveau() = dialogues.update { Dialogues(edition = EditionAgenda(null, BrouillonCalendrier.nouveau(calendriers))) }

    fun modifier(calendrier: Calendrier) = dialogues.update {
        Dialogues(edition = EditionAgenda(calendrier, BrouillonCalendrier.depuis(calendrier), BrouillonCalendrier.peutSupprimer(calendriers.size)))
    }

    fun changer(f: (BrouillonCalendrier) -> BrouillonCalendrier) = dialogues.update { d ->
        d.copy(edition = d.edition?.let { it.copy(brouillon = f(it.brouillon)) })
    }

    fun annuler() = dialogues.update { Dialogues() }

    fun enregistrer() {
        val edition = dialogues.value.edition ?: return
        val b = edition.brouillon
        if (b.erreurs().isNotEmpty()) {
            dialogues.update { it.copy(edition = edition.copy(montrerErreurs = true)) }
            return
        }
        ecrire {
            val calendrier = edition.calendrier?.let(b::appliquerA)
                ?: b.creer(UUID.randomUUID(), DepotAgenda.PROPRIETAIRE_LOCAL, conteneur.fuseau())
            conteneur.depot.enregistrerCalendrier(calendrier)
        }
    }

    /** Depuis le dialogue de modification : compte les événements, puis demande confirmation. */
    fun demanderSuppression() {
        val calendrier = dialogues.value.edition?.calendrier ?: return
        viewModelScope.launch {
            runCatching { conteneur.depot.nombreEvenements(calendrier.id) }
                .onSuccess { n -> dialogues.update { Dialogues(suppression = SuppressionAgenda(calendrier, n)) } }
                .onFailure { echec(it) }
        }
    }

    fun supprimer() {
        val calendrier = dialogues.value.suppression?.calendrier ?: return
        if (!BrouillonCalendrier.peutSupprimer(calendriers.size)) return annuler()
        ecrire {
            conteneur.depot.supprimerCalendrier(calendrier.id)
            conteneur.reglages.oublierAgenda(calendrier.id)
        }
    }

    /** Affiche ou masque les événements d'un agenda dans l'agenda. */
    fun afficher(id: UUID, visible: Boolean) = ecrire(fermer = false) { conteneur.reglages.afficherAgenda(id, visible) }

    private fun ecrire(fermer: Boolean = true, action: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { action() }
                .onSuccess { if (fermer) dialogues.update { Dialogues() } }
                .onFailure { echec(it) }
        }
    }

    private fun echec(e: Throwable) {
        Log.e(TAG, "Écriture impossible", e)
        dialogues.update { Dialogues(echec = true) }
    }

    private companion object {
        const val TAG = "AgendasViewModel"
    }
}
