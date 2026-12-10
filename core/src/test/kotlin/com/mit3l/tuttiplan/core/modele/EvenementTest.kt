package com.mit3l.tuttiplan.core.modele

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Period
import java.util.UUID

class EvenementTest {

    private fun evenement(
        debut: Moment = Moment.horaire("2027-03-12T20:30", "Europe/Paris"),
        fin: Moment = Moment.horaire("2027-03-12T22:00", "Europe/Paris"),
        titre: String = "Répétition",
        recurrence: Recurrence? = null,
        recurrenceId: Moment? = null,
        lieu: String? = null,
    ) = Evenement(
        id = UUID.randomUUID(),
        calendrierId = UUID.randomUUID(),
        uid = "evt-1@tuttiplan",
        titre = titre,
        debut = debut,
        fin = fin,
        lieu = lieu,
        recurrence = recurrence,
        recurrenceId = recurrenceId,
    )

    private fun erreurDe(bloc: () -> Unit): ErreurValidation = assertThrows<DonneeInvalide> { bloc() }.erreur

    @Nested
    inner class Validation {
        @Test
        fun `un evenement correct est accepte`() {
            val e = evenement()
            assertFalse(e.journeeEntiere)
            assertFalse(e.estSerie)
            assertFalse(e.estException)
        }

        @Test
        fun `titre vide ou blanc refuse`() {
            assertEquals(ErreurValidation.TITRE_VIDE, erreurDe { evenement(titre = "   ") })
        }

        @Test
        fun `titre trop long refuse`() {
            assertEquals(ErreurValidation.TITRE_TROP_LONG, erreurDe { evenement(titre = "a".repeat(Evenement.TITRE_MAX + 1)) })
        }

        @Test
        fun `lieu trop long refuse`() {
            assertEquals(ErreurValidation.LIEU_TROP_LONG, erreurDe { evenement(lieu = "a".repeat(Evenement.LIEU_MAX + 1)) })
        }

        @Test
        fun `fin avant le debut refusee`() {
            assertEquals(
                ErreurValidation.FIN_AVANT_DEBUT,
                erreurDe { evenement(fin = Moment.horaire("2027-03-12T20:00", "Europe/Paris")) },
            )
        }

        @Test
        fun `fin egale au debut acceptee pour un horaire (rappel ponctuel)`() {
            val m = Moment.horaire("2027-03-12T20:30", "Europe/Paris")
            assertEquals(Duree.Exacte(Duration.ZERO), evenement(debut = m, fin = m).duree)
        }

        @Test
        fun `fin comparee en temps reel meme si les fuseaux different`() {
            // 20:30 à Paris = 19:30 UTC ; fin 19:45 UTC = 20:45 à Paris : correct.
            evenement(fin = Moment.horaire("2027-03-12T19:45", "UTC"))
            // Fin 19:00 UTC = 20:00 à Paris : avant le début.
            assertEquals(ErreurValidation.FIN_AVANT_DEBUT, erreurDe { evenement(fin = Moment.horaire("2027-03-12T19:00", "UTC")) })
        }

        @Test
        fun `journee entiere - la fin est exclue, donc au moins le lendemain`() {
            val e = evenement(debut = Moment.jour("2027-03-12"), fin = Moment.jour("2027-03-13"))
            assertTrue(e.journeeEntiere)
            assertEquals(Duree.EnJours(Period.ofDays(1)), e.duree)
            assertEquals(
                ErreurValidation.FIN_AVANT_DEBUT,
                erreurDe { evenement(debut = Moment.jour("2027-03-12"), fin = Moment.jour("2027-03-12")) },
            )
        }

        @Test
        fun `debut et fin de types differents refuses`() {
            assertEquals(
                ErreurValidation.DEBUT_ET_FIN_DE_TYPES_DIFFERENTS,
                erreurDe { evenement(debut = Moment.jour("2027-03-12"), fin = Moment.horaire("2027-03-13T10:00", "Europe/Paris")) },
            )
        }

        @Test
        fun `une occurrence modifiee ne peut pas avoir sa propre recurrence`() {
            assertEquals(
                ErreurValidation.EXCEPTION_AVEC_RECURRENCE,
                erreurDe {
                    evenement(
                        recurrence = Recurrence("FREQ=WEEKLY"),
                        recurrenceId = Moment.horaire("2027-03-12T20:30", "Europe/Paris"),
                    )
                },
            )
        }

        @Test
        fun `recurrenceId du meme type que le debut`() {
            assertEquals(
                ErreurValidation.RECURRENCE_ID_DE_TYPE_DIFFERENT,
                erreurDe { evenement(recurrenceId = Moment.jour("2027-03-12")) },
            )
        }

        @Test
        fun `dates exclues du meme type que le debut`() {
            assertEquals(
                ErreurValidation.DATES_RECURRENCE_DE_TYPE_DIFFERENT,
                erreurDe { evenement(recurrence = Recurrence("FREQ=DAILY", exdates = setOf(Moment.jour("2027-03-13")))) },
            )
        }
    }

    @Nested
    inner class DureeDesOccurrences {
        @Test
        fun `duree exacte conservee a travers le passage a l'heure d'ete`() {
            // 1 h 30 le samedi soir avant le changement d'heure (nuit du 27 au 28 mars 2027).
            val e = evenement(
                debut = Moment.horaire("2027-03-27T23:30", "Europe/Paris"),
                fin = Moment.horaire("2027-03-28T01:00", "Europe/Paris"),
            )
            // Même durée réelle si l'occurrence commence à 01:30 le 28 : fin à 04:00 heure locale
            // (02:00-03:00 n'existe pas ce jour-là).
            val fin = e.duree.finPour(Moment.horaire("2027-03-28T01:30", "Europe/Paris"))
            assertEquals(Moment.horaire("2027-03-28T04:00", "Europe/Paris"), fin)
        }

        @Test
        fun `duree en jours pour une journee entiere sur plusieurs jours`() {
            val e = evenement(debut = Moment.jour("2027-07-01"), fin = Moment.jour("2027-07-04"))
            assertEquals(Moment.jour("2027-08-04"), e.duree.finPour(Moment.jour("2027-08-01")))
        }
    }
}
