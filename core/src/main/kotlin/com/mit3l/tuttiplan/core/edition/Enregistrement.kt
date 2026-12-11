package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import java.time.Instant
import java.util.UUID

/** Ce que le formulaire crée ou modifie. */
sealed interface Cible {
    data object Nouvel : Cible

    /** Un événement qui ne se répète pas. */
    data class Simple(val evenement: Evenement) : Cible

    /** Une occurrence d'une série (éventuellement déjà modifiée à part). */
    data class DansUneSerie(val serie: Evenement, val exceptions: List<Evenement>, val occurrence: Occurrence) : Cible
}

/**
 * Enregistrement et suppression depuis le formulaire : renvoie les événements à écrire en base
 * (rien n'est écrit ici). Les séries passent par [EditionSerie].
 */
object Enregistrement {

    private fun nouvelUidParDefaut() = "${UUID.randomUUID()}@tuttiplan"

    /**
     * Choix à proposer avant d'enregistrer ou de supprimer (« cet événement / celui-ci et les
     * suivants / toute la série ») ; vide = pas de question.
     * Si la répétition a changé, « cet événement » seul n'a pas de sens : il n'est pas proposé.
     */
    fun portees(cible: Cible, brouillon: Brouillon? = null): List<Portee> = when {
        cible !is Cible.DansUneSerie -> emptyList()
        brouillon?.repetitionChangee == true -> listOf(Portee.CETTE_ET_LES_SUIVANTES, Portee.TOUTE_LA_SERIE)
        else -> Portee.entries
    }

    fun enregistrer(
        brouillon: Brouillon,
        cible: Cible,
        portee: Portee?,
        maintenant: Instant,
        nouvelId: () -> UUID = UUID::randomUUID,
        nouvelUid: () -> String = ::nouvelUidParDefaut,
    ): List<Evenement> {
        require(brouillon.erreurs().isEmpty()) { "Brouillon invalide : ${brouillon.erreurs()}" }
        val recurrence = brouillon.recurrence()
        return when (cible) {
            Cible.Nouvel -> {
                val vide = Evenement(nouvelId(), brouillon.calendrierId, nouvelUid(), brouillon.titre.trim(), brouillon.debut, brouillon.fin)
                listOf(brouillon.appliquerA(vide).copy(recurrence = recurrence, version = 1, modifieLe = maintenant))
            }
            is Cible.Simple -> {
                val e = cible.evenement
                // Une occurrence isolée (sa série a disparu) qui se met à répéter devient une série à part entière.
                listOf(
                    brouillon.appliquerA(e).copy(
                        recurrence = recurrence,
                        recurrenceId = if (recurrence != null) null else e.recurrenceId,
                        version = e.version + 1,
                        modifieLe = maintenant,
                    ),
                )
            }
            is Cible.DansUneSerie -> {
                val p = requireNotNull(portee) { "Portée obligatoire pour une série" }
                require(p in portees(cible, brouillon)) { "Portée $p impossible ici" }
                val modifie = brouillon.appliquerA(cible.serie).copy(recurrence = recurrence, recurrenceId = null)
                EditionSerie.modifier(cible.serie, cible.exceptions, cible.occurrence, modifie, p, maintenant, nouvelId, nouvelUid)
            }
        }
    }

    fun supprimer(cible: Cible, portee: Portee?, maintenant: Instant): List<Evenement> = when (cible) {
        Cible.Nouvel -> emptyList()
        is Cible.Simple -> listOf(cible.evenement.let { it.copy(supprime = true, version = it.version + 1, modifieLe = maintenant) })
        is Cible.DansUneSerie -> EditionSerie.supprimer(
            cible.serie,
            cible.exceptions,
            cible.occurrence,
            requireNotNull(portee) { "Portée obligatoire pour une série" },
            maintenant,
        )
    }
}
