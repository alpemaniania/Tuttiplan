package com.mit3l.tuttiplan.core.modele

import com.mit3l.tuttiplan.core.recurrence.ReglesIcal4j

/**
 * Règle de répétition d'un événement (norme iCalendar RFC 5545, voir ARCHITECTURE §5.3).
 *
 * @property rrule la règle, ex. `FREQ=WEEKLY;BYDAY=TU` (tous les mardis). Sans le préfixe `RRULE:`.
 * @property exdates occurrences supprimées (ex. pas de répétition le mardi 24 décembre).
 * @property rdates occurrences ajoutées en dehors de la règle.
 *
 * Une règle invalide est refusée dès la construction ([DonneeInvalide]).
 */
data class Recurrence(
    val rrule: String,
    val exdates: Set<Moment> = emptySet(),
    val rdates: Set<Moment> = emptySet(),
) {
    init {
        verifier(rrule.isNotBlank() && !rrule.startsWith("RRULE:", ignoreCase = true), ErreurValidation.RRULE_INVALIDE) { rrule }
        val frequence = Regex("""(?:^|;)FREQ=([A-Z]+)""").find(rrule.uppercase())?.groupValues?.get(1)
        verifier(frequence in FREQUENCES_RFC5545, ErreurValidation.RRULE_INVALIDE) { rrule }
        // Une répétition toutes les secondes ou minutes n'a pas de sens dans un agenda
        // et ferait calculer des millions d'occurrences au serveur.
        verifier(frequence !in FREQUENCES_REFUSEES, ErreurValidation.RRULE_FREQUENCE_TROP_ELEVEE) { rrule }
        // Syntaxe complète (BYDAY, UNTIL, COUNT…) vérifiée par la bibliothèque iCalendar.
        ReglesIcal4j.verifier(rrule)
    }

    companion object {
        private val FREQUENCES_RFC5545 = setOf("SECONDLY", "MINUTELY", "HOURLY", "DAILY", "WEEKLY", "MONTHLY", "YEARLY")
        private val FREQUENCES_REFUSEES = setOf("SECONDLY", "MINUTELY")
    }
}
