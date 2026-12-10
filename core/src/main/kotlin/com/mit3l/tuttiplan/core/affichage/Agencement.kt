package com.mit3l.tuttiplan.core.affichage

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import java.time.LocalDate
import java.time.ZoneId

/**
 * Répartition des occurrences sur les jours affichés (vues mois, liste, semaine).
 */
object Agencement {

    /**
     * Occurrences de chaque jour de [jours], dans le fuseau de l'appareil.
     *
     * - Un événement sur plusieurs jours apparaît sur **chacun** d'eux (vacances du 12 au 16).
     * - La fin est exclue : un événement qui finit à minuit pile n'apparaît pas le lendemain.
     * - Un événement de durée nulle apparaît le jour où il commence.
     * - Ordre dans un jour : journées entières d'abord, puis par heure de début, puis par titre.
     *
     * Les jours sans événement sont présents, avec une liste vide.
     */
    fun parJour(occurrences: List<Occurrence>, jours: List<LocalDate>, fuseau: ZoneId): Map<LocalDate, List<Occurrence>> {
        val resultat = jours.associateWith { mutableListOf<Occurrence>() }
        for (o in occurrences) {
            val (premier, dernier) = joursCouverts(o, fuseau)
            var jour = premier
            while (!jour.isAfter(dernier)) {
                resultat[jour]?.add(o)
                jour = jour.plusDays(1)
            }
        }
        val ordre = compareBy<Occurrence> { it.debut !is Moment.Jour }
            .thenBy { it.debut.versInstant(fuseau) }
            .thenBy { it.evenement.titre }
        return resultat.mapValues { (_, liste) -> liste.sortedWith(ordre) }
    }

    /** Premier et dernier jour (inclus) couverts par une occurrence, dans le fuseau de l'appareil. */
    fun joursCouverts(o: Occurrence, fuseau: ZoneId): Pair<LocalDate, LocalDate> {
        val debut = o.debut
        val fin = o.fin
        return if (debut is Moment.Jour && fin is Moment.Jour) {
            debut.date to fin.date.minusDays(1).coerceAtLeast(debut.date)
        } else {
            val d = debut.versInstant(fuseau).atZone(fuseau)
            val f = fin.versInstant(fuseau).atZone(fuseau)
            // Fin exclue : 22 h -> minuit finit la veille ; durée nulle : le jour du début.
            val dernier = if (f.isAfter(d)) f.minusNanos(1).toLocalDate() else d.toLocalDate()
            d.toLocalDate() to dernier
        }
    }

    /** Vrai si l'occurrence commence avant [jour] (elle continue depuis la veille). */
    fun continueDepuisLaVeille(o: Occurrence, jour: LocalDate, fuseau: ZoneId): Boolean = joursCouverts(o, fuseau).first.isBefore(jour)

    private fun LocalDate.coerceAtLeast(min: LocalDate): LocalDate = if (isBefore(min)) min else this
}
