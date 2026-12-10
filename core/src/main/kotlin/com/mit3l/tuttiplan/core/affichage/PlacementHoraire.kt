package com.mit3l.tuttiplan.core.affichage

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Un événement placé dans la grille horaire d'un jour (vues jour et semaine).
 *
 * Les minutes sont comptées depuis minuit, à l'heure affichée par l'horloge du téléphone
 * (un jour de changement d'heure, 3 h reste à la hauteur de 3 h).
 *
 * @property colonne colonne du bloc (0 = la plus à gauche) quand des événements se chevauchent.
 * @property colonnes nombre de colonnes du groupe d'événements qui se chevauchent.
 */
data class Bloc(
    val occurrence: Occurrence,
    val debutMinutes: Int,
    val finMinutes: Int,
    val colonne: Int,
    val colonnes: Int,
    /** L'événement a commencé un jour précédent : le bloc part de minuit. */
    val commenceAvant: Boolean,
    /** L'événement continue le lendemain : le bloc va jusqu'à minuit. */
    val continueApres: Boolean,
) {
    /** Fin dessinée : un événement très court garde une hauteur lisible et touchable. */
    val finAffichage: Int get() = PlacementHoraire.finAffichage(debutMinutes, finMinutes)
}

/** Un jour de la grille : bandeau du haut (journées entières, événements de 24 h ou plus) et blocs horaires. */
data class JourPlace(val enHaut: List<Occurrence>, val blocs: List<Bloc>)

/** Placement des événements dans la grille horaire. */
object PlacementHoraire {

    const val MINUTES_PAR_JOUR = 24 * 60

    /** Hauteur minimale d'un bloc, en minutes de grille. */
    const val DUREE_AFFICHEE_MIN = 30

    internal fun finAffichage(debut: Int, fin: Int) = maxOf(fin, debut + DUREE_AFFICHEE_MIN).coerceAtMost(MINUTES_PAR_JOUR)

    /**
     * Place les occurrences de [jour] (celles de `Agencement.parJour`), dans le fuseau [fuseau].
     *
     * - Journées entières et événements de 24 h ou plus : dans le bandeau du haut.
     * - Les autres : un bloc, coupé à minuit s'il déborde sur la veille ou le lendemain.
     * - Des blocs qui se chevauchent (à l'écran) sont mis côte à côte : chacun prend la première
     *   colonne libre, et tout le groupe partage la largeur du jour.
     */
    fun jour(occurrences: List<Occurrence>, jour: LocalDate, fuseau: ZoneId): JourPlace {
        val (enHaut, horaires) = occurrences
            .filter { o -> Agencement.joursCouverts(o, fuseau).let { (p, d) -> !jour.isBefore(p) && !jour.isAfter(d) } }
            .partition { o -> o.debut is Moment.Jour || o.fin is Moment.Jour || dure24hOuPlus(o, fuseau) }

        val segments = horaires
            .map { segment(it, jour, fuseau) }
            .sortedWith(compareBy<Segment> { it.debut }.thenByDescending { it.fin }.thenBy { it.o.evenement.titre })

        return JourPlace(enHaut, colonnes(segments))
    }

    private fun dure24hOuPlus(o: Occurrence, fuseau: ZoneId) =
        Duration.between(o.debut.versInstant(fuseau), o.fin.versInstant(fuseau)) >= Duration.ofHours(24)

    private class Segment(val o: Occurrence, val debut: Int, val fin: Int, val commenceAvant: Boolean, val continueApres: Boolean)

    private fun segment(o: Occurrence, jour: LocalDate, fuseau: ZoneId): Segment {
        val d = o.debut.versInstant(fuseau).atZone(fuseau)
        val f = o.fin.versInstant(fuseau).atZone(fuseau)
        val commenceAvant = d.toLocalDate().isBefore(jour)
        val debut = if (commenceAvant) 0 else minutes(d.toLocalTime())
        val finitApres = f.toLocalDate().isAfter(jour)
        // Finir à minuit pile le lendemain, c'est finir ce jour-ci.
        val continueApres = finitApres && !(f.toLocalDate() == jour.plusDays(1) && f.toLocalTime() == LocalTime.MIDNIGHT)
        val fin = if (finitApres) MINUTES_PAR_JOUR else minutes(f.toLocalTime())
        // Retour à l'heure d'hiver : 2 h 30 (1re fois) -> 2 h 15 (2e fois) finirait avant de commencer.
        return Segment(o, debut, maxOf(fin, debut), commenceAvant, continueApres)
    }

    private fun minutes(t: LocalTime) = t.hour * 60 + t.minute

    /** Répartit les segments, triés par début, en colonnes ; un groupe se ferme quand plus rien ne chevauche. */
    private fun colonnes(segments: List<Segment>): List<Bloc> {
        val resultat = mutableListOf<Bloc>()
        val groupe = mutableListOf<Pair<Segment, Int>>()
        val finsDesColonnes = mutableListOf<Int>()
        var finDuGroupe = Int.MIN_VALUE

        fun fermerGroupe() {
            groupe.forEach { (s, c) ->
                resultat += Bloc(s.o, s.debut, s.fin, c, finsDesColonnes.size, s.commenceAvant, s.continueApres)
            }
            groupe.clear()
            finsDesColonnes.clear()
        }

        for (s in segments) {
            val finAffichee = finAffichage(s.debut, s.fin)
            if (s.debut >= finDuGroupe) fermerGroupe()
            val libre = finsDesColonnes.indexOfFirst { it <= s.debut }
            val colonne = if (libre >= 0) libre else finsDesColonnes.size.also { finsDesColonnes += 0 }
            finsDesColonnes[colonne] = finAffichee
            groupe += s to colonne
            finDuGroupe = if (groupe.size == 1) finAffichee else maxOf(finDuGroupe, finAffichee)
        }
        fermerGroupe()
        return resultat
    }
}
