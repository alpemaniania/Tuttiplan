package com.mit3l.tuttiplan.core.recurrence

import com.mit3l.tuttiplan.core.modele.DonneeInvalide
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import net.fortuna.ical4j.model.Recur
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Adaptateur vers ical4j pour les règles de récurrence (RRULE).
 *
 * C'est le SEUL endroit qui utilise ical4j pour les récurrences : le reste de l'app ne
 * manipule que le modèle de `core`. Changer de bibliothèque ne toucherait que ce fichier.
 */
internal object ReglesIcal4j {

    /** Vérifie la syntaxe complète d'une règle (norme RFC 5545). */
    fun verifier(rrule: String) {
        lire<LocalDate>(rrule)
    }

    /** Dates d'une série à heure fixe, entre [debut] (inclus) et [fin] (exclu). */
    fun dates(rrule: String, graine: ZonedDateTime, debut: ZonedDateTime, fin: ZonedDateTime, max: Int): List<ZonedDateTime> =
        lire<ZonedDateTime>(rrule).getDates(graine, debut, fin, max)

    /** Dates d'une série « journée entière », entre [debut] (inclus) et [fin] (exclu). */
    fun dates(rrule: String, graine: LocalDate, debut: LocalDate, fin: LocalDate, max: Int): List<LocalDate> =
        lire<LocalDate>(rrule).getDates(graine, debut, fin, max)

    private fun <T : java.time.temporal.Temporal> lire(rrule: String): Recur<T> =
        try {
            Recur(rrule)
        } catch (e: IllegalArgumentException) {
            throw DonneeInvalide(ErreurValidation.RRULE_INVALIDE, "$rrule (${e.message})")
        } catch (e: java.time.DateTimeException) {
            throw DonneeInvalide(ErreurValidation.RRULE_INVALIDE, "$rrule (${e.message})")
        }
}
