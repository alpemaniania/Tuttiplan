package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate

class RepetitionTest {

    /** Mardi 2 mars 2027, 19 h à Paris. */
    private val mardi = Moment.horaire("2027-03-02T19:00", "Europe/Paris")
    private val jour = Moment.jour("2027-03-02")

    private fun lire(rrule: String, debut: Moment = mardi) = Repetitions.depuis(Recurrence(rrule), debut)

    @Test
    fun `sans regle - aucune repetition`() {
        assertEquals(Repetition.Aucune, Repetitions.depuis(null, mardi))
    }

    @Test
    fun `chaque semaine le mardi - lue puis reecrite a l'identique`() {
        val r = lire("FREQ=WEEKLY;BYDAY=TU")
        assertEquals(Repetition.Reguliere(Frequence.HEBDOMADAIRE, 1, setOf(TUESDAY)), r)
        assertEquals("FREQ=WEEKLY;BYDAY=TU", Repetitions.versRrule(r as Repetition.Reguliere, mardi))
    }

    @Test
    fun `chaque semaine sans jour precise - le jour du debut`() {
        assertEquals(Repetition.Reguliere(Frequence.HEBDOMADAIRE, 1, setOf(TUESDAY)), lire("FREQ=WEEKLY"))
    }

    @Test
    fun `toutes les deux semaines, lundi et jeudi, 10 fois`() {
        val r = Repetition.Reguliere(Frequence.HEBDOMADAIRE, 2, setOf(THURSDAY, MONDAY), FinRepetition.Apres(10))
        val rrule = Repetitions.versRrule(r, mardi)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,TH;COUNT=10", rrule)
        assertEquals(r, lire(rrule))
    }

    @Test
    fun `jusqu'au 30 juin - toute la journee du 30 incluse, en UTC`() {
        val r = Repetition.Reguliere(Frequence.QUOTIDIENNE, fin = FinRepetition.Le(LocalDate.parse("2027-06-30")))
        // 30 juin 23:59:59 à Paris (heure d'été, UTC+2) = 21:59:59 UTC.
        val rrule = Repetitions.versRrule(r, mardi)
        assertEquals("FREQ=DAILY;UNTIL=20270630T215959Z", rrule)
        assertEquals(r, lire(rrule))
    }

    @Test
    fun `journee entiere - UNTIL en date seule`() {
        val r = Repetition.Reguliere(Frequence.ANNUELLE, fin = FinRepetition.Le(LocalDate.parse("2030-03-02")))
        assertEquals("FREQ=YEARLY;UNTIL=20300302", Repetitions.versRrule(r, jour))
        assertEquals(r, lire("FREQ=YEARLY;UNTIL=20300302", jour))
    }

    @Test
    fun `UNTIL sans fuseau - sa date est gardee`() {
        assertEquals(
            Repetition.Reguliere(Frequence.MENSUELLE, fin = FinRepetition.Le(LocalDate.parse("2027-12-31"))),
            lire("FREQ=MONTHLY;UNTIL=20271231T235959"),
        )
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "FREQ=MONTHLY;BYDAY=2TU", // le 2e mardi du mois
            "FREQ=MONTHLY;BYMONTHDAY=15",
            "FREQ=DAILY;BYDAY=MO", // BYDAY hors répétition hebdomadaire
            "FREQ=HOURLY",
            "FREQ=WEEKLY;WKST=SU;INTERVAL=2",
            "FREQ=DAILY;INTERVAL=0",
        ],
    )
    fun `regles que le formulaire ne sait pas detailler - gardees telles quelles`(rrule: String) {
        val r = runCatching { Recurrence(rrule) }.getOrNull() ?: return // règle refusée par le modèle : hors sujet ici
        assertEquals(Repetition.Personnalisee(rrule), Repetitions.depuis(r, mardi))
    }

    @Test
    fun `les regles ecrites sont acceptees par le modele`() {
        val regles = listOf(
            Repetition.Reguliere(Frequence.QUOTIDIENNE, 3),
            Repetition.Reguliere(Frequence.HEBDOMADAIRE, 1, setOf(MONDAY, TUESDAY, THURSDAY), FinRepetition.Apres(999)),
            Repetition.Reguliere(Frequence.MENSUELLE, fin = FinRepetition.Le(LocalDate.parse("2028-01-01"))),
            Repetition.Reguliere(Frequence.ANNUELLE, 2),
        )
        for (r in regles) {
            for (debut in listOf(mardi, jour)) {
                val rrule = Repetitions.versRrule(r, debut)
                assertEquals(r, Repetitions.depuis(Recurrence(rrule), debut), rrule)
            }
        }
    }
}
