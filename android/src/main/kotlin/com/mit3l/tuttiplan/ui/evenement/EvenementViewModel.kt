package com.mit3l.tuttiplan.ui.evenement

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.edition.Cible
import com.mit3l.tuttiplan.core.edition.Enregistrement
import com.mit3l.tuttiplan.core.edition.Portee
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.EcranEvenement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** Ce que montre le détail d'une occurrence. */
sealed interface EtatDetail {
    data object Chargement : EtatDetail
    data object Introuvable : EtatDetail

    data class Pret(
        val cible: Cible,
        val occurrence: Occurrence,
        /** La série, pour une occurrence d'événement répété. */
        val serie: Evenement?,
        val calendrier: Calendrier?,
        /** « Supprimer cet événement ? » (événement simple). */
        val confirmerSuppression: Boolean = false,
        /** Question « cet événement / les suivants / toute la série » ; vide = pas de question. */
        val portees: List<Portee> = emptyList(),
        val echec: Boolean = false,
        val termine: Boolean = false,
    ) : EtatDetail
}

/** Détail d'une occurrence et sa suppression. */
class EvenementViewModel(private val conteneur: Conteneur, private val cle: EcranEvenement) : ViewModel() {

    private val _etat = MutableStateFlow<EtatDetail>(EtatDetail.Chargement)
    val etat: StateFlow<EtatDetail> = _etat.asStateFlow()

    init {
        viewModelScope.launch { _etat.value = charger() }
    }

    private suspend fun charger(): EtatDetail = runCatching {
        val debut = CodecTexte.lireMoment(cle.debut)
        val fin = CodecTexte.lireMoment(cle.fin)
        val origine = CodecTexte.lireMoment(cle.dateOrigine)
        val cible = conteneur.depot.cible(UUID.fromString(cle.id), debut, fin, origine) ?: return EtatDetail.Introuvable
        val (occurrence, serie) = when (cible) {
            is Cible.Simple -> Occurrence(cible.evenement, debut, fin, origine) to null
            is Cible.DansUneSerie -> cible.occurrence to cible.serie
            Cible.Nouvel -> return EtatDetail.Introuvable
        }
        val calendrier = conteneur.depot.calendriers().first().firstOrNull { it.id == occurrence.evenement.calendrierId }
        EtatDetail.Pret(cible, occurrence, serie, calendrier)
    }.getOrElse {
        Log.e(TAG, "Événement illisible", it)
        EtatDetail.Introuvable
    }

    private fun majPret(f: (EtatDetail.Pret) -> EtatDetail.Pret) = _etat.update { if (it is EtatDetail.Pret) f(it) else it }

    /** « Supprimer » : confirmation, ou question pour une série. */
    fun demanderSuppression() = majPret {
        val portees = Enregistrement.portees(it.cible)
        if (portees.isEmpty()) it.copy(confirmerSuppression = true) else it.copy(portees = portees)
    }

    fun annuler() = majPret { it.copy(confirmerSuppression = false, portees = emptyList()) }

    fun supprimer(portee: Portee?) {
        val pret = _etat.value as? EtatDetail.Pret ?: return
        majPret { it.copy(confirmerSuppression = false, portees = emptyList(), echec = false) }
        viewModelScope.launch {
            runCatching { conteneur.depot.enregistrer(Enregistrement.supprimer(pret.cible, portee, conteneur.horloge.instant())) }
                .onSuccess { majPret { it.copy(termine = true) } }
                .onFailure { e ->
                    Log.e(TAG, "Suppression impossible", e)
                    majPret { it.copy(echec = true) }
                }
        }
    }

    private companion object {
        const val TAG = "Evenement"
    }
}
