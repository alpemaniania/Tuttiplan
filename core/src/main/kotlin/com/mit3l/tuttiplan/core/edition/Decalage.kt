package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Moment
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Déplacement d'une occurrence (de [avant] vers [apres]) reporté sur les autres dates d'une
 * série : début, dates exclues, dates d'origine des occurrences modifiées, fin de règle.
 *
 * - Horaire -> horaire : même écart en **heure locale** (19 h -> 20 h reste 20 h après le
 *   changement d'heure) ; changement de fuseau reporté sur toute la série.
 * - Passage en journée entière (ou l'inverse) : même écart en jours, à l'heure choisie.
 *
 * @param fuseauSerie fuseau de la série (null pour une série en journées entières) : les
 *   dates écrites dans un autre fuseau (ex. UTC dans un fichier importé) y sont ramenées.
 */
internal class Decalage(avant: Moment, private val apres: Moment, private val fuseauSerie: ZoneId?) {

    private val jours: Long = ChronoUnit.DAYS.between(dateLocale(avant), dateLocale(apres))

    /** Écart en heure locale, pour un déplacement d'horaire à horaire. */
    private val ecart: Duration? =
        if (avant is Moment.Horaire && apres is Moment.Horaire) Duration.between(avant.heureLocale, apres.heureLocale) else null

    /** Nouveau fuseau, seulement si l'utilisateur l'a changé. */
    private val nouveauFuseau: ZoneId? =
        (apres as? Moment.Horaire)?.fuseau?.takeIf { avant !is Moment.Horaire || it != avant.fuseau }

    fun appliquer(m: Moment): Moment = when (apres) {
        is Moment.Jour -> Moment.Jour(dateLocale(m).plusDays(jours))
        is Moment.Horaire -> when {
            ecart != null && m is Moment.Horaire -> {
                val reference = fuseauSerie ?: m.fuseau
                val local = m.dateHeure.withZoneSameInstant(reference).toLocalDateTime().plus(ecart)
                Moment.Horaire(local, nouveauFuseau ?: reference)
            }
            else -> Moment.Horaire(dateLocale(m).plusDays(jours).atTime(apres.heureLocale.toLocalTime()), apres.fuseau)
        }
    }

    private fun dateLocale(m: Moment): LocalDate = when (m) {
        is Moment.Jour -> m.date
        is Moment.Horaire -> (fuseauSerie?.let { m.dateHeure.withZoneSameInstant(it).toLocalDate() } ?: m.heureLocale.toLocalDate())
    }
}
