package com.mit3l.tuttiplan.core.modele

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Rappel d'un événement : une notification [avant] le début de chaque occurrence.
 *
 * Dans un fichier iCalendar, c'est un bloc VALARM avec un déclencheur relatif au début
 * (ex. `TRIGGER:-PT30M`). Pour une journée entière, le délai part de minuit le jour de
 * l'événement : 15 h avant = 9 h la veille (comme Google Agenda).
 */
data class Rappel(val avant: Duration) : Comparable<Rappel> {
    init {
        verifier(!avant.isNegative && avant <= AVANT_MAX && avant.nano == 0, ErreurValidation.RAPPEL_INVALIDE) { avant.toString() }
    }

    /**
     * Moment où prévenir pour une occurrence qui commence à [debutOccurrence].
     *
     * Journée entière : calcul en heure locale dans [fuseauAffichage] (le fuseau de l'appareil),
     * donc « 9 h la veille » reste 9 h même la veille d'un changement d'heure.
     */
    fun instantPour(debutOccurrence: Moment, fuseauAffichage: ZoneId): Instant = when (debutOccurrence) {
        is Moment.Jour -> debutOccurrence.date.atStartOfDay().minus(avant).atZone(fuseauAffichage).toInstant()
        is Moment.Horaire -> debutOccurrence.dateHeure.toInstant().minus(avant)
    }

    override fun compareTo(other: Rappel): Int = avant.compareTo(other.avant)

    companion object {
        /** Délai maximal : 4 semaines (même limite que Google Agenda). */
        val AVANT_MAX: Duration = Duration.ofDays(28)

        /** Nombre maximal de rappels par événement. */
        const val MAX_PAR_EVENEMENT = 5

        /** Rappel proposé pour un nouvel événement à heure fixe : 30 minutes avant. */
        val PAR_DEFAUT_HORAIRE = Rappel(Duration.ofMinutes(30))

        /** Rappel proposé pour une nouvelle journée entière : 9 h la veille. */
        val PAR_DEFAUT_JOURNEE = Rappel(Duration.ofHours(15))

        fun parDefaut(journeeEntiere: Boolean): Rappel = if (journeeEntiere) PAR_DEFAUT_JOURNEE else PAR_DEFAUT_HORAIRE
    }
}
