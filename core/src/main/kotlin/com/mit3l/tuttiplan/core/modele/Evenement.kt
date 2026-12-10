package com.mit3l.tuttiplan.core.modele

import java.time.Duration
import java.time.Instant
import java.time.Period
import java.util.UUID

enum class StatutEvenement { CONFIRME, PROVISOIRE, ANNULE }

/** D'où vient l'événement. */
enum class OrigineEvenement { MANUELLE, SUGGESTION, IMPORT }

enum class Categorie { PERSO, TRAVAIL, FAMILLE, SPORT, MUSIQUE, SANTE, AUTRE }

/**
 * Un événement d'agenda (ARCHITECTURE §5.2).
 *
 * - [debut] et [fin] sont du même type : deux [Moment.Jour] (journée entière) ou deux
 *   [Moment.Horaire]. Comme dans la norme iCalendar, la fin est **exclue** : une journée
 *   entière le 12 mars va du 12 au 13 mars.
 * - Une série a une [recurrence]. Une occurrence modifiée de la série (autre heure, autre
 *   lieu…) est un événement à part : même [uid] que la série et [recurrenceId] = date
 *   d'origine de l'occurrence (§5.3).
 *
 * Les données invalides sont refusées dès la construction ([DonneeInvalide]).
 */
data class Evenement(
    val id: UUID,
    val calendrierId: UUID,
    /** Identifiant iCalendar, stable entre les applications (import/export ICS). */
    val uid: String,
    val titre: String,
    val debut: Moment,
    val fin: Moment,
    val description: String? = null,
    val lieu: String? = null,
    val statut: StatutEvenement = StatutEvenement.CONFIRME,
    val recurrence: Recurrence? = null,
    /** Pour une occurrence modifiée : date d'origine de l'occurrence dans la série. */
    val recurrenceId: Moment? = null,
    val categorie: Categorie? = null,
    /** Rappels de chaque occurrence ; aucun par défaut (l'app propose [Rappel.parDefaut] à la création). */
    val rappels: Set<Rappel> = emptySet(),
    val origine: OrigineEvenement = OrigineEvenement.MANUELLE,
    /** Augmente à chaque modification : sert à détecter les conflits de synchronisation. */
    val version: Long = 1,
    /** Marqueur de suppression : l'événement reste connu le temps de synchroniser la suppression. */
    val supprime: Boolean = false,
    val modifieLe: Instant = Instant.EPOCH,
    val modifiePar: UUID? = null,
) {
    init {
        verifier(uid.isNotBlank(), ErreurValidation.UID_VIDE)
        verifier(titre.isNotBlank(), ErreurValidation.TITRE_VIDE)
        verifier(titre.length <= TITRE_MAX, ErreurValidation.TITRE_TROP_LONG)
        verifier((description?.length ?: 0) <= DESCRIPTION_MAX, ErreurValidation.DESCRIPTION_TROP_LONGUE)
        verifier((lieu?.length ?: 0) <= LIEU_MAX, ErreurValidation.LIEU_TROP_LONG)
        verifier(debut::class == fin::class, ErreurValidation.DEBUT_ET_FIN_DE_TYPES_DIFFERENTS)
        verifier(finApresDebut(debut, fin), ErreurValidation.FIN_AVANT_DEBUT) { "$debut -> $fin" }
        verifier(recurrenceId == null || recurrenceId::class == debut::class, ErreurValidation.RECURRENCE_ID_DE_TYPE_DIFFERENT)
        verifier(recurrenceId == null || recurrence == null, ErreurValidation.EXCEPTION_AVEC_RECURRENCE)
        verifier(rappels.size <= Rappel.MAX_PAR_EVENEMENT, ErreurValidation.TROP_DE_RAPPELS) { "${rappels.size}" }
        recurrence?.let { r ->
            verifier(
                (r.exdates + r.rdates).all { it::class == debut::class },
                ErreurValidation.DATES_RECURRENCE_DE_TYPE_DIFFERENT,
            )
        }
    }

    val journeeEntiere: Boolean get() = debut is Moment.Jour

    /** Vrai pour une série (événement qui se répète). */
    val estSerie: Boolean get() = recurrence != null

    /** Vrai pour une occurrence modifiée d'une série. */
    val estException: Boolean get() = recurrenceId != null

    /**
     * Durée de l'événement, appliquée à chaque occurrence d'une série :
     * en jours pour une journée entière, en durée exacte sinon (norme RFC 5545).
     */
    val duree: Duree get() = when (debut) {
        is Moment.Jour -> Duree.EnJours(Period.between(debut.date, (fin as Moment.Jour).date))
        is Moment.Horaire -> Duree.Exacte(Duration.between(debut.dateHeure, (fin as Moment.Horaire).dateHeure))
    }

    companion object {
        const val TITRE_MAX = 500
        const val DESCRIPTION_MAX = 20_000
        const val LIEU_MAX = 1_000

        private fun finApresDebut(debut: Moment, fin: Moment): Boolean = when {
            debut is Moment.Jour && fin is Moment.Jour -> fin.date.isAfter(debut.date)
            // Un événement à heure fixe peut durer 0 minute (ex. un rappel), mais pas moins.
            debut is Moment.Horaire && fin is Moment.Horaire -> !fin.dateHeure.isBefore(debut.dateHeure)
            else -> true // types différents : signalé par une autre vérification
        }
    }
}

/** Durée d'un événement, appliquée à chaque occurrence d'une série. */
sealed interface Duree {
    data class EnJours(val jours: Period) : Duree
    data class Exacte(val duree: Duration) : Duree

    /** Fin d'une occurrence qui commence à [debut]. */
    fun finPour(debut: Moment): Moment = when (this) {
        is EnJours -> Moment.Jour((debut as Moment.Jour).date.plus(jours))
        is Exacte -> {
            val d = debut as Moment.Horaire
            val fin = d.dateHeure.plus(duree).withZoneSameInstant(d.fuseau)
            Moment.Horaire(fin.toLocalDateTime(), d.fuseau)
        }
    }
}
