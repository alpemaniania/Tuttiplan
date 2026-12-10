package com.mit3l.tuttiplan.core.conflits

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Deux occurrences qui se déroulent en même temps.
 * [premiere] commence avant (ou en même temps que) [seconde].
 */
data class Chevauchement(
    val premiere: Occurrence,
    val seconde: Occurrence,
    /** Durée pendant laquelle les deux occurrences ont lieu en même temps. */
    val duree: Duration,
)

/**
 * Détection des événements qui se chevauchent (base des alertes « tu es déjà pris »
 * et, plus tard, des conseils du jalon 9).
 */
object Chevauchements {

    /**
     * @property journeesEntieres compter les journées entières (anniversaire, vacances…) :
     *   non par défaut, sinon tout ce qui tombe ce jour-là serait signalé.
     * @property provisoires compter les événements au statut `PROVISOIRE`.
     */
    data class Options(
        val journeesEntieres: Boolean = false,
        val provisoires: Boolean = true,
    )

    /**
     * Toutes les paires d'[occurrences] qui se chevauchent, dans l'ordre chronologique.
     *
     * Ne sont jamais comptés : les événements annulés ou supprimés, et ceux de durée nulle
     * (un rappel ponctuel). Deux événements qui se touchent (l'un finit à 10 h, l'autre
     * commence à 10 h) ne se chevauchent pas.
     *
     * Méthode : tri par début, puis on ne compare chaque occurrence qu'aux occurrences
     * encore en cours. Rapide même sur une année d'agenda.
     *
     * @param fuseauAffichage fuseau de l'appareil : sert à placer les journées entières.
     */
    fun detecter(
        occurrences: List<Occurrence>,
        fuseauAffichage: ZoneId,
        options: Options = Options(),
    ): List<Chevauchement> {
        val candidates = occurrences
            .filter { compte(it, options) }
            .map { Intervalle(it, it.debut.versInstant(fuseauAffichage), it.fin.versInstant(fuseauAffichage)) }
            .filter { it.fin.isAfter(it.debut) }
            .sortedWith(compareBy<Intervalle> { it.debut }.thenBy { it.fin })

        val resultat = mutableListOf<Chevauchement>()
        val enCours = mutableListOf<Intervalle>()
        for (courant in candidates) {
            // Celles qui sont finies quand « courant » commence ne chevaucheront plus rien.
            enCours.removeAll { !it.fin.isAfter(courant.debut) }
            for (autre in enCours) {
                val fin = minOf(autre.fin, courant.fin)
                resultat += Chevauchement(autre.occurrence, courant.occurrence, Duration.between(courant.debut, fin))
            }
            enCours += courant
        }
        return resultat
    }

    private fun compte(o: Occurrence, options: Options): Boolean {
        val e = o.evenement
        return !e.supprime &&
            e.statut != StatutEvenement.ANNULE &&
            (options.provisoires || e.statut != StatutEvenement.PROVISOIRE) &&
            (options.journeesEntieres || o.debut !is Moment.Jour)
    }

    private class Intervalle(val occurrence: Occurrence, val debut: Instant, val fin: Instant)
}
