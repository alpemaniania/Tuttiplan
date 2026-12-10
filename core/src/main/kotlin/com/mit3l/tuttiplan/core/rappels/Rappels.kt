package com.mit3l.tuttiplan.core.rappels

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrences
import com.mit3l.tuttiplan.core.recurrence.Periode
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Une notification à afficher à l'instant [quand], pour [occurrence]. */
data class RappelAProgrammer(val quand: Instant, val occurrence: Occurrence, val rappel: Rappel)

/**
 * Calcul des rappels à programmer sur l'appareil.
 *
 * L'app programme les notifications d'une fenêtre courte (ex. les 48 prochaines heures) et
 * recommence régulièrement : une série sans fin ne crée donc jamais des milliers d'alarmes.
 */
object Rappels {

    /**
     * Rappels dont l'instant tombe entre [depuis] (inclus) et [jusqua] (exclu), triés.
     *
     * Les événements annulés et supprimés ne sonnent pas. Une occurrence modifiée d'une série
     * utilise ses propres rappels.
     */
    fun aProgrammer(
        evenements: List<Evenement>,
        depuis: Instant,
        jusqua: Instant,
        fuseauAffichage: ZoneId,
    ): List<RappelAProgrammer> {
        if (!jusqua.isAfter(depuis)) return emptyList()
        val delaiMax = evenements.flatMap { it.rappels }.maxOfOrNull { it.avant } ?: return emptyList()
        // Une occurrence peut commencer jusqu'à « délai max » après la fenêtre et sonner dedans.
        // Un jour de marge couvre les journées entières, calculées en heure locale.
        val periode = Periode(depuis, jusqua.plus(delaiMax).plus(Duration.ofDays(1)))
        return Occurrences.calculer(evenements, periode, fuseauAffichage).occurrences
            .filter { it.evenement.statut != StatutEvenement.ANNULE }
            .flatMap { occurrence ->
                occurrence.evenement.rappels.map { rappel ->
                    RappelAProgrammer(rappel.instantPour(occurrence.debut, fuseauAffichage), occurrence, rappel)
                }
            }
            .filter { !it.quand.isBefore(depuis) && it.quand.isBefore(jusqua) }
            .sortedWith(compareBy<RappelAProgrammer> { it.quand }.thenBy { it.occurrence.evenement.titre })
    }
}
