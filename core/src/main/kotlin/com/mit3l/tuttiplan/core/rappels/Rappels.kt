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
 * Ce que l'appareil doit faire maintenant.
 *
 * @property aNotifier rappels arrivés à échéance depuis le dernier passage (à afficher tout de suite).
 * @property prochainReveil quand repasser : le prochain rappel, ou au plus tard dans [Rappels.HORIZON].
 * @property repere instant jusqu'où tout est traité, à garder pour le prochain passage.
 */
data class PlanRappels(val aNotifier: List<RappelAProgrammer>, val prochainReveil: Instant, val repere: Instant)

/**
 * Calcul des rappels à programmer sur l'appareil.
 *
 * L'app programme les notifications d'une fenêtre courte (ex. les 48 prochaines heures) et
 * recommence régulièrement : une série sans fin ne crée donc jamais des milliers d'alarmes.
 */
object Rappels {

    /** Au plus loin, on se réveille une fois par semaine pour recalculer (séries sans fin). */
    val HORIZON: Duration = Duration.ofDays(7)

    /** Téléphone éteint ou heure changée : on rattrape les rappels manqués des dernières 24 h au plus. */
    val RATTRAPAGE_MAX: Duration = Duration.ofDays(1)

    /**
     * Événements à lire pour [planifier] : ceux qui peuvent sonner entre [maintenant] moins le
     * rattrapage et le prochain réveil au plus tard.
     */
    fun periodeUtile(maintenant: Instant): Periode =
        Periode(maintenant.minus(RATTRAPAGE_MAX), maintenant.plus(HORIZON).plus(Rappel.AVANT_MAX).plus(Duration.ofDays(1)))

    /**
     * Un passage du planificateur, à [maintenant] : une alarme vient de sonner, l'app démarre,
     * un événement a changé, le téléphone a redémarré, l'heure ou le fuseau a changé…
     *
     * - Les rappels échus depuis [repere] (le dernier passage) sont à notifier, sauf si
     *   l'événement est déjà fini : inutile de prévenir d'une réunion terminée.
     * - Pas de repère (premier lancement) : rien n'est rattrapé.
     * - L'heure a reculé (repère dans le futur) : rien n'est notifié deux fois.
     */
    fun planifier(evenements: List<Evenement>, repere: Instant?, maintenant: Instant, fuseauAffichage: ZoneId): PlanRappels {
        // Une seconde de marge : une alarme exacte peut sonner quelques millisecondes en avance.
        val fin = maintenant.plusSeconds(1)
        val debut = maxOf(repere ?: fin, maintenant.minus(RATTRAPAGE_MAX))
        val aNotifier = aProgrammer(evenements, debut, fin, fuseauAffichage)
            .filter { it.occurrence.fin.versInstant(fuseauAffichage).isAfter(maintenant) }
        val prochain = aProgrammer(evenements, fin, maintenant.plus(HORIZON), fuseauAffichage).firstOrNull()?.quand
        return PlanRappels(aNotifier, prochain ?: maintenant.plus(HORIZON), maxOf(fin, repere ?: fin))
    }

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
