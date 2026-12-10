package com.mit3l.tuttiplan.core.recurrence

import com.mit3l.tuttiplan.core.modele.DonneeInvalide
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class OccurrencesTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val calendrier = UUID.randomUUID()

    private fun h(heure: String) = Moment.horaire(heure, "Europe/Paris")
    private fun j(date: String) = Moment.jour(date)

    private fun evt(
        debut: Moment,
        fin: Moment,
        rrule: String? = null,
        exdates: Set<Moment> = emptySet(),
        rdates: Set<Moment> = emptySet(),
        uid: String = "serie@tuttiplan",
        titre: String = "Répétition",
        recurrenceId: Moment? = null,
        statut: StatutEvenement = StatutEvenement.CONFIRME,
        supprime: Boolean = false,
    ) = Evenement(
        id = UUID.randomUUID(),
        calendrierId = calendrier,
        uid = uid,
        titre = titre,
        debut = debut,
        fin = fin,
        recurrence = rrule?.let { Recurrence(it, exdates, rdates) },
        recurrenceId = recurrenceId,
        statut = statut,
        supprime = supprime,
    )

    /** Période en heure de Paris, de [debut] (inclus) à [fin] (exclu). */
    private fun periode(debut: String, fin: String) = Periode(
        java.time.LocalDateTime.parse(debut).atZone(paris).toInstant(),
        java.time.LocalDateTime.parse(fin).atZone(paris).toInstant(),
    )

    private fun calculer(vararg e: Evenement, periode: Periode) = Occurrences.calculer(e.toList(), periode, paris)

    private fun debuts(vararg e: Evenement, periode: Periode) = calculer(*e, periode = periode).occurrences.map { it.debut.toString() }

    @Nested
    inner class ReglesDeBase {
        @Test
        fun `tous les mardis a 19 h restent a 19 h apres le passage a l'heure d'ete`() {
            val mardis = evt(h("2027-03-16T19:00"), h("2027-03-16T21:00"), "FREQ=WEEKLY;BYDAY=TU")
            val occ = calculer(mardis, periode = periode("2027-03-15T00:00", "2027-04-10T00:00")).occurrences

            assertEquals(
                listOf("2027-03-16", "2027-03-23", "2027-03-30", "2027-04-06"),
                occ.map { (it.debut as Moment.Horaire).heureLocale.toLocalDate().toString() },
            )
            // Toujours 19 h, heure de Paris…
            assertTrue(occ.all { (it.debut as Moment.Horaire).heureLocale.toLocalTime().toString() == "19:00" })
            // … donc 18 h UTC en hiver, 17 h UTC en été (changement le 28 mars 2027).
            assertEquals(Instant.parse("2027-03-23T18:00:00Z"), occ[1].debut.versInstant(paris))
            assertEquals(Instant.parse("2027-03-30T17:00:00Z"), occ[2].debut.versInstant(paris))
            assertEquals(h("2027-03-30T21:00"), occ[2].fin)
        }

        @Test
        fun `premier lundi du mois`() {
            val reunion = evt(h("2027-01-04T09:00"), h("2027-01-04T10:00"), "FREQ=MONTHLY;BYDAY=1MO")
            assertEquals(
                listOf("2027-01-04T09:00[Europe/Paris]", "2027-02-01T09:00[Europe/Paris]", "2027-03-01T09:00[Europe/Paris]", "2027-04-05T09:00[Europe/Paris]"),
                debuts(reunion, periode = periode("2027-01-01T00:00", "2027-05-01T00:00")),
            )
        }

        @Test
        fun `29 fevrier - la serie annuelle saute les annees non bissextiles`() {
            val anniversaire = evt(j("2028-02-29"), j("2028-03-01"), "FREQ=YEARLY")
            assertEquals(
                listOf("2028-02-29", "2032-02-29"),
                debuts(anniversaire, periode = periode("2028-01-01T00:00", "2033-01-01T00:00")),
            )
        }

        @Test
        fun `serie sans fin - calcul rapide meme tres loin dans le futur`() {
            val quotidien = evt(h("2027-01-01T08:00"), h("2027-01-01T08:30"), "FREQ=DAILY")
            val debut = System.nanoTime()
            val occ = debuts(quotidien, periode = periode("2099-06-01T00:00", "2099-06-04T00:00"))
            assertEquals(listOf("2099-06-01T08:00[Europe/Paris]", "2099-06-02T08:00[Europe/Paris]", "2099-06-03T08:00[Europe/Paris]"), occ)
            assertTrue((System.nanoTime() - debut) / 1_000_000 < 5_000, "calcul trop lent")
        }

        @Test
        fun `COUNT et UNTIL limitent la serie`() {
            val troisFois = evt(h("2027-05-03T18:00"), h("2027-05-03T19:00"), "FREQ=DAILY;COUNT=3")
            assertEquals(3, debuts(troisFois, periode = periode("2027-05-01T00:00", "2027-06-01T00:00")).size)

            val jusquAu = evt(h("2027-05-03T18:00"), h("2027-05-03T19:00"), "FREQ=WEEKLY;UNTIL=20270517T160000Z", uid = "b")
            assertEquals(3, debuts(jusquAu, periode = periode("2027-05-01T00:00", "2027-07-01T00:00")).size)
        }

        @Test
        fun `evenement simple - dans la periode ou non`() {
            val concert = evt(h("2027-06-21T20:00"), h("2027-06-21T23:00"))
            assertEquals(1, debuts(concert, periode = periode("2027-06-21T00:00", "2027-06-22T00:00")).size)
            assertEquals(0, debuts(concert, periode = periode("2027-06-22T00:00", "2027-06-23T00:00")).size)
        }
    }

    @Nested
    inner class Exceptions {
        private val mardis = evt(h("2027-12-07T19:00"), h("2027-12-07T21:00"), "FREQ=WEEKLY;BYDAY=TU", exdates = setOf(h("2027-12-21T19:00")))
        private val decembre = periode("2027-12-01T00:00", "2028-01-01T00:00")

        @Test
        fun `date exclue - pas de repetition le 21 decembre`() {
            assertEquals(
                listOf("2027-12-07T19:00[Europe/Paris]", "2027-12-14T19:00[Europe/Paris]", "2027-12-28T19:00[Europe/Paris]"),
                debuts(mardis, periode = decembre),
            )
        }

        @Test
        fun `date exclue ecrite en UTC reconnue quand meme`() {
            val serie = evt(h("2027-12-07T19:00"), h("2027-12-07T21:00"), "FREQ=WEEKLY", exdates = setOf(Moment.horaire("2027-12-14T18:00", "UTC")))
            assertFalse(debuts(serie, periode = decembre).contains("2027-12-14T19:00[Europe/Paris]"))
        }

        @Test
        fun `occurrence modifiee - autre heure et autre lieu remplace l'originale`() {
            val deplacee = evt(h("2027-12-14T20:00"), h("2027-12-14T22:30"), titre = "Répétition (salle B)", recurrenceId = h("2027-12-14T19:00"))
            val occ = calculer(mardis, deplacee, periode = decembre).occurrences
            assertEquals(3, occ.size)
            val modifiee = occ[1]
            assertEquals("Répétition (salle B)", modifiee.evenement.titre)
            assertEquals(h("2027-12-14T20:00"), modifiee.debut)
            assertEquals(h("2027-12-14T19:00"), modifiee.dateOrigine)
        }

        @Test
        fun `occurrence deplacee hors de la periode - disparait de la periode`() {
            val versJanvier = evt(h("2028-01-04T19:00"), h("2028-01-04T21:00"), recurrenceId = h("2027-12-14T19:00"))
            assertEquals(2, calculer(mardis, versJanvier, periode = decembre).occurrences.size)
        }

        @Test
        fun `occurrence deplacee dans la periode depuis l'exterieur - apparait`() {
            val versDecembre = evt(h("2027-12-31T10:00"), h("2027-12-31T11:00"), recurrenceId = h("2028-01-04T19:00"))
            val occ = calculer(mardis, versDecembre, periode = decembre).occurrences
            assertEquals(h("2028-01-04T19:00"), occ.last().dateOrigine)
        }

        @Test
        fun `occurrence supprimee (marqueur) - disparait, la serie continue`() {
            val supprimee = evt(h("2027-12-14T19:00"), h("2027-12-14T21:00"), recurrenceId = h("2027-12-14T19:00"), supprime = true)
            // L'exception supprimée n'est plus prise en compte : l'occurrence d'origine revient.
            assertEquals(3, calculer(mardis, supprimee, periode = decembre).occurrences.size)
        }

        @Test
        fun `occurrence annulee - rendue avec son statut, a l'affichage de decider`() {
            val annulee = evt(h("2027-12-14T19:00"), h("2027-12-14T21:00"), recurrenceId = h("2027-12-14T19:00"), statut = StatutEvenement.ANNULE)
            val occ = calculer(mardis, annulee, periode = decembre).occurrences
            assertEquals(StatutEvenement.ANNULE, occ[1].evenement.statut)
        }

        @Test
        fun `date ajoutee hors de la regle`() {
            val serie = evt(h("2027-12-07T19:00"), h("2027-12-07T21:00"), "FREQ=WEEKLY;COUNT=2", rdates = setOf(h("2027-12-24T15:00")))
            assertEquals(
                listOf("2027-12-07T19:00[Europe/Paris]", "2027-12-14T19:00[Europe/Paris]", "2027-12-24T15:00[Europe/Paris]"),
                debuts(serie, periode = decembre),
            )
        }

        @Test
        fun `serie supprimee - aucune occurrence, meme modifiee`() {
            val serie = evt(h("2027-12-07T19:00"), h("2027-12-07T21:00"), "FREQ=WEEKLY", supprime = true)
            val modif = evt(h("2027-12-14T20:00"), h("2027-12-14T21:00"), recurrenceId = h("2027-12-14T19:00"))
            // L'exception devient orpheline : elle reste affichée comme un événement isolé.
            assertEquals(1, calculer(serie, modif, periode = decembre).occurrences.size)
        }
    }

    @Nested
    inner class BordsDePeriode {
        @Test
        fun `evenement commence avant la periode et finit dedans - affiche`() {
            val nuit = evt(h("2027-08-13T22:00"), h("2027-08-14T02:00"), "FREQ=DAILY")
            val occ = calculer(nuit, periode = periode("2027-08-20T00:00", "2027-08-21T00:00")).occurrences
            assertEquals(listOf(h("2027-08-19T22:00"), h("2027-08-20T22:00")), occ.map { it.debut })
        }

        @Test
        fun `evenement qui finit pile au debut de la periode - non affiche`() {
            val matin = evt(h("2027-08-19T22:00"), h("2027-08-20T00:00"))
            assertEquals(0, debuts(matin, periode = periode("2027-08-20T00:00", "2027-08-21T00:00")).size)
        }

        @Test
        fun `journee entiere sur plusieurs jours commencee avant la periode`() {
            val vacances = evt(j("2027-07-01"), j("2027-07-15"), "FREQ=YEARLY")
            val occ = calculer(vacances, periode = periode("2028-07-10T00:00", "2028-07-11T00:00")).occurrences
            assertEquals(listOf(j("2028-07-01")), occ.map { it.debut })
            assertEquals(j("2028-07-15"), occ.single().fin)
        }

        @Test
        fun `journee entiere placee dans le fuseau de l'appareil`() {
            val ferie = evt(j("2027-07-14"), j("2027-07-15"))
            // À Paris, la période 13 juillet 23 h – 14 juillet 01 h touche le 14 juillet…
            assertEquals(1, debuts(ferie, periode = periode("2027-07-13T23:00", "2027-07-14T01:00")).size)
            // … mais pas la période qui s'arrête à minuit pile.
            assertEquals(0, debuts(ferie, periode = periode("2027-07-13T23:00", "2027-07-14T00:00")).size)
        }

        @Test
        fun `evenement de duree nulle compte s'il commence dans la periode`() {
            val rappel = evt(h("2027-08-20T09:00"), h("2027-08-20T09:00"))
            assertEquals(1, debuts(rappel, periode = periode("2027-08-20T09:00", "2027-08-20T10:00")).size)
            assertEquals(0, debuts(rappel, periode = periode("2027-08-20T08:00", "2027-08-20T09:00")).size)
        }
    }

    @Nested
    inner class SecuriteEtTri {
        @Test
        fun `limite de securite atteinte signalee`() {
            val horaire = evt(h("2027-01-01T00:00"), h("2027-01-01T00:10"), "FREQ=HOURLY")
            val r = Occurrences.calculer(listOf(horaire), periode("2027-01-01T00:00", "2028-01-01T00:00"), paris, maxParSerie = 100)
            assertTrue(r.tronque)
            assertTrue(r.occurrences.size <= 101)
        }

        @Test
        fun `resultat trie par debut, toutes series confondues`() {
            val a = evt(h("2027-09-01T18:00"), h("2027-09-01T19:00"), "FREQ=DAILY", uid = "a", titre = "A")
            val b = evt(h("2027-09-01T08:00"), h("2027-09-01T09:00"), "FREQ=DAILY", uid = "b", titre = "B")
            val r = calculer(a, b, periode = periode("2027-09-01T00:00", "2027-09-03T00:00"))
            assertFalse(r.tronque)
            assertEquals(listOf("B", "A", "B", "A"), r.occurrences.map { it.evenement.titre })
        }

        @Test
        fun `regle syntaxiquement invalide refusee des la creation`() {
            val e = assertThrows<DonneeInvalide> { Recurrence("FREQ=WEEKLY;BYDAY=XX") }
            assertEquals(ErreurValidation.RRULE_INVALIDE, e.erreur)
        }

        @Test
        fun `periode vide refusee`() {
            val t = LocalDate.parse("2027-01-01").atStartOfDay(paris).toInstant()
            assertThrows<IllegalArgumentException> { Periode(t, t) }
        }
    }
}
