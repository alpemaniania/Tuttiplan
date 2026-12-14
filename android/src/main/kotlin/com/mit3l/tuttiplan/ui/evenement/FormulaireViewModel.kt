package com.mit3l.tuttiplan.ui.evenement

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.edition.Brouillon
import com.mit3l.tuttiplan.core.edition.Cible
import com.mit3l.tuttiplan.core.edition.Enregistrement
import com.mit3l.tuttiplan.core.edition.Portee
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.EcranModifierEvenement
import com.mit3l.tuttiplan.ui.EcranNouvelEvenement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID

/** Ce que montre le formulaire d'événement. */
sealed interface EtatFormulaire {
    data object Chargement : EtatFormulaire
    data object Introuvable : EtatFormulaire

    data class Pret(
        val brouillon: Brouillon,
        val cible: Cible,
        val calendriers: List<Calendrier>,
        /** L'utilisateur a changé quelque chose (pour proposer d'abandonner ou non). */
        val modifie: Boolean = false,
        /** Les erreurs ne s'affichent qu'après un essai d'enregistrement. */
        val montrerErreurs: Boolean = false,
        /** Question « cet événement / les suivants / toute la série » ; vide = pas de question. */
        val portees: List<Portee> = emptyList(),
        val enCours: Boolean = false,
        val echec: Boolean = false,
        val termine: Boolean = false,
        /**
         * Avant de quitter, demander l'autorisation d'afficher des notifications : premier
         * événement avec un rappel et notifications pas encore autorisées. Demandé une seule
         * fois ; ensuite, un bandeau dans l'agenda propose de les activer.
         */
        val demanderNotifications: Boolean = false,
    ) : EtatFormulaire {
        val creation: Boolean get() = cible == Cible.Nouvel
        val erreurs: Set<ErreurValidation> get() = if (montrerErreurs) brouillon.erreurs() else emptySet()
    }
}

/**
 * Formulaire de création ([EcranNouvelEvenement]) ou de modification ([EcranModifierEvenement]).
 * Rien n'est écrit en base avant « Enregistrer ».
 */
class FormulaireViewModel(private val conteneur: Conteneur, private val cle: NavKey) : ViewModel() {

    private val _etat = MutableStateFlow<EtatFormulaire>(EtatFormulaire.Chargement)
    val etat: StateFlow<EtatFormulaire> = _etat.asStateFlow()

    init {
        viewModelScope.launch { _etat.value = charger() }
    }

    private suspend fun charger(): EtatFormulaire = runCatching {
        val depot = conteneur.depot
        val calendriers = depot.calendriers().first()
        when (cle) {
            is EcranNouvelEvenement -> {
                // L'agenda choisi dans les réglages, sinon le premier.
                val parDefaut = conteneur.reglages.reglages.first().agendaParDefaut
                val calendrier = calendriers.firstOrNull { it.id == parDefaut } ?: calendriers.firstOrNull() ?: return EtatFormulaire.Introuvable
                val maintenant = ZonedDateTime.now(conteneur.horloge.withZone(conteneur.fuseau()))
                val brouillon = Brouillon.nouveau(LocalDate.parse(cle.date), cle.heure?.let(LocalTime::parse), calendrier.id, maintenant)
                EtatFormulaire.Pret(brouillon, Cible.Nouvel, calendriers)
            }
            is EcranModifierEvenement -> {
                val debut = CodecTexte.lireMoment(cle.debut)
                val fin = CodecTexte.lireMoment(cle.fin)
                val origine = CodecTexte.lireMoment(cle.dateOrigine)
                val cible = depot.cible(UUID.fromString(cle.id), debut, fin, origine) ?: return EtatFormulaire.Introuvable
                val (occurrence, serie) = when (cible) {
                    is Cible.Simple -> Occurrence(cible.evenement, debut, fin, origine) to null
                    is Cible.DansUneSerie -> cible.occurrence to cible.serie
                    Cible.Nouvel -> return EtatFormulaire.Introuvable
                }
                val fuseauParDefaut = calendriers.firstOrNull { it.id == occurrence.evenement.calendrierId }?.fuseauParDefaut ?: conteneur.fuseau()
                EtatFormulaire.Pret(Brouillon.depuis(occurrence, serie, fuseauParDefaut), cible, calendriers)
            }
            else -> EtatFormulaire.Introuvable
        }
    }.getOrElse {
        Log.e(TAG, "Formulaire impossible à charger", it)
        EtatFormulaire.Introuvable
    }

    private fun majPret(f: (EtatFormulaire.Pret) -> EtatFormulaire.Pret) = _etat.update { if (it is EtatFormulaire.Pret) f(it) else it }

    /** Un champ change. */
    fun modifier(f: (Brouillon) -> Brouillon) = majPret { it.copy(brouillon = f(it.brouillon), modifie = true, echec = false) }

    /** « Enregistrer » : erreurs affichées, ou question pour une série, ou enregistrement direct. */
    fun enregistrer() {
        val pret = _etat.value as? EtatFormulaire.Pret ?: return
        // Déjà enregistré : un 2e appui (double appui, ou pendant la fermeture de l'écran)
        // créerait l'événement une seconde fois.
        if (pret.enCours || pret.termine) return
        if (pret.brouillon.erreurs().isNotEmpty()) {
            majPret { it.copy(montrerErreurs = true) }
            return
        }
        val portees = Enregistrement.portees(pret.cible, pret.brouillon)
        if (portees.isEmpty()) executer(null) else majPret { it.copy(portees = portees) }
    }

    fun choisirPortee(portee: Portee) {
        majPret { it.copy(portees = emptyList()) }
        executer(portee)
    }

    fun annulerQuestion() = majPret { it.copy(portees = emptyList()) }

    private fun executer(portee: Portee?) {
        val pret = _etat.value as? EtatFormulaire.Pret ?: return
        if (pret.enCours || pret.termine) return
        majPret { it.copy(enCours = true, echec = false) }
        viewModelScope.launch {
            runCatching {
                val aEcrire = Enregistrement.enregistrer(pret.brouillon, pret.cible, portee, conteneur.horloge.instant())
                conteneur.depot.enregistrer(aEcrire)
                demanderNotifications(pret.brouillon)
            }
                // enCours reste vrai : le bouton « Enregistrer » reste grisé pendant la fermeture de l'écran.
                .onSuccess { demander -> majPret { it.copy(termine = true, demanderNotifications = demander) } }
                .onFailure { e ->
                    Log.e(TAG, "Enregistrement impossible", e)
                    majPret { it.copy(enCours = false, echec = true) }
                }
        }
    }

    private suspend fun demanderNotifications(b: Brouillon): Boolean {
        val demander = b.rappels.isNotEmpty() &&
            !conteneur.notificationsAutorisees() &&
            !conteneur.reglages.reglages.first().notificationsDemandees
        if (demander) conteneur.reglages.noterNotificationsDemandees()
        return demander
    }

    private companion object {
        const val TAG = "Formulaire"
    }
}
