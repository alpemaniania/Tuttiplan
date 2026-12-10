package com.mit3l.tuttiplan.core.affichage

import com.mit3l.tuttiplan.core.recurrence.Periode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Façons d'afficher l'agenda. L'app s'ouvre sur la semaine. */
enum class Vue { JOUR, SEMAINE, MOIS, LISTE }

/**
 * Jours affichés par une vue : de [premierJour] (inclus) à [dernierJour] (inclus).
 *
 * Pour le mois, ce sont les semaines complètes qui contiennent le mois (la grille commence
 * avant le 1er et finit après le dernier jour).
 */
data class Plage(val vue: Vue, val reference: LocalDate, val premierJour: LocalDate, val dernierJour: LocalDate) {
    val jours: List<LocalDate> get() = generateSequence(premierJour) { it.plusDays(1) }.takeWhile { !it.isAfter(dernierJour) }.toList()

    /** Période en instants, dans le fuseau de l'appareil : de minuit le premier jour à minuit après le dernier. */
    fun periode(fuseau: ZoneId): Periode =
        Periode(premierJour.atStartOfDay(fuseau).toInstant(), dernierJour.plusDays(1).atStartOfDay(fuseau).toInstant())
}

/**
 * Calcul des jours affichés et navigation (précédent / suivant).
 *
 * @see Plage
 */
object Vues {

    /** Nombre de jours de la vue liste au départ (et ajoutés à chaque « voir plus loin »). */
    const val JOURS_LISTE = 30L

    /** La liste ne s'allonge pas au-delà d'un an (le calcul des répétitions reste rapide). */
    const val JOURS_LISTE_MAX = 366L

    /**
     * Plage affichée par [vue] autour de [date].
     *
     * @param debutSemaine premier jour de la semaine, selon la langue et le pays (lundi en
     *   France, dimanche aux États-Unis).
     * @param joursListe nombre de jours de la vue liste (borné à [JOURS_LISTE_MAX]).
     */
    fun plage(vue: Vue, date: LocalDate, debutSemaine: DayOfWeek, joursListe: Long = JOURS_LISTE): Plage = when (vue) {
        Vue.JOUR -> Plage(vue, date, date, date)
        Vue.SEMAINE -> {
            val debut = date.with(TemporalAdjusters.previousOrSame(debutSemaine))
            Plage(vue, date, debut, debut.plusDays(6))
        }
        Vue.MOIS -> {
            val premier = date.withDayOfMonth(1)
            val dernier = date.with(TemporalAdjusters.lastDayOfMonth())
            val finSemaine = debutSemaine.minus(1)
            Plage(
                vue,
                date,
                premier.with(TemporalAdjusters.previousOrSame(debutSemaine)),
                dernier.with(TemporalAdjusters.nextOrSame(finSemaine)),
            )
        }
        Vue.LISTE -> Plage(vue, date, date, date.plusDays(joursListe.coerceIn(1, JOURS_LISTE_MAX) - 1))
    }

    /** Date de référence après un appui sur « suivant » ([sens] = 1) ou « précédent » ([sens] = -1). */
    fun deplacer(vue: Vue, date: LocalDate, sens: Int): LocalDate = when (vue) {
        Vue.JOUR -> date.plusDays(sens.toLong())
        Vue.SEMAINE -> date.plusWeeks(sens.toLong())
        // plusMonths garde le jour s'il existe : 31 janvier + 1 mois = 28 ou 29 février.
        Vue.MOIS -> date.plusMonths(sens.toLong())
        Vue.LISTE -> date.plusDays(sens * JOURS_LISTE)
    }
}
