package com.mit3l.tuttiplan.core.modele

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Un point dans le temps tel que l'utilisateur l'a saisi.
 *
 * On garde l'heure **locale** et son **fuseau IANA** (et pas seulement un instant UTC) :
 * c'est ce qui permet à « tous les mardis à 19 h » de rester à 19 h après le passage
 * à l'heure d'été (voir ARCHITECTURE §5.2).
 */
sealed interface Moment : Comparable<Moment> {

    /** Événement « journée entière » : une date, sans heure ni fuseau. */
    data class Jour(val date: LocalDate) : Moment {
        override fun toString() = date.toString()
    }

    /** Événement à heure fixe : heure locale + fuseau IANA (ex. `Europe/Paris`). */
    data class Horaire(val heureLocale: LocalDateTime, val fuseau: ZoneId) : Moment {
        /**
         * Date et heure réelles dans le fuseau.
         *
         * Changements d'heure (même règle que la norme iCalendar RFC 5545) :
         * - heure qui n'existe pas (ex. 02:30 le jour du passage à l'heure d'été) : décalée
         *   vers l'avant de la durée du saut (03:30) ;
         * - heure qui existe deux fois (passage à l'heure d'hiver) : la première est retenue.
         */
        val dateHeure: ZonedDateTime get() = ZonedDateTime.of(heureLocale, fuseau)

        override fun toString() = "$heureLocale[$fuseau]"
    }

    /**
     * Instant UTC, pour trier et chercher rapidement.
     * Une journée entière commence à minuit dans [fuseauAffichage] (celui de l'appareil).
     */
    fun versInstant(fuseauAffichage: ZoneId): Instant = when (this) {
        is Jour -> date.atStartOfDay(fuseauAffichage).toInstant()
        is Horaire -> dateHeure.toInstant()
    }

    /**
     * Ordre chronologique. Une journée entière est placée à minuit UTC : cet ordre sert
     * au tri stable ; pour l'affichage, utiliser [versInstant] avec le fuseau de l'appareil.
     */
    override fun compareTo(other: Moment): Int =
        versInstant(ZoneId.of("UTC")).compareTo(other.versInstant(ZoneId.of("UTC")))

    companion object {
        fun jour(date: String): Jour = Jour(LocalDate.parse(date))

        fun horaire(heureLocale: String, fuseau: String): Horaire =
            Horaire(LocalDateTime.parse(heureLocale), ZoneId.of(fuseau))
    }
}
