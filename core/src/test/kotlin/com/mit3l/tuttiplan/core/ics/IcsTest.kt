package com.mit3l.tuttiplan.core.ics

import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.OrigineEvenement
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import com.mit3l.tuttiplan.core.recurrence.Occurrences
import com.mit3l.tuttiplan.core.recurrence.Periode
import net.fortuna.ical4j.util.Configurator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class IcsTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val calendrier = UUID.fromString("00000000-0000-0000-0000-00000000ca1e")

    private fun fichier(nom: String) = javaClass.getResource("/ics/$nom")!!.readText()

    private fun lire(texte: String, fuseau: ZoneId = paris) = Ics.lire(texte, calendrier, fuseau, titreParDefaut = "(sans titre)")

    private fun h(heure: String, fuseau: String = "Europe/Paris") = Moment.horaire(heure, fuseau)

    @Nested
    inner class AllerRetour {

        private fun evt(
            uid: String,
            titre: String,
            debut: Moment,
            fin: Moment,
            description: String? = null,
            lieu: String? = null,
            statut: StatutEvenement = StatutEvenement.CONFIRME,
            recurrence: Recurrence? = null,
            recurrenceId: Moment? = null,
            categorie: Categorie? = null,
            rappels: Set<Rappel> = emptySet(),
            version: Long = 1,
            modifieLe: Instant = Instant.EPOCH,
        ) = Evenement(
            id = UUID.randomUUID(), calendrierId = calendrier, uid = uid, titre = titre, debut = debut, fin = fin,
            description = description, lieu = lieu, statut = statut, recurrence = recurrence, recurrenceId = recurrenceId,
            categorie = categorie, rappels = rappels, origine = OrigineEvenement.IMPORT, version = version, modifieLe = modifieLe,
        )

        private val evenements = listOf(
            evt(
                "serie@tuttiplan", "Répétition", h("2027-03-02T19:00"), h("2027-03-02T21:00"),
                description = "Ligne 1\nLigne 2 ; avec point-virgule, virgule et \\ barre oblique",
                lieu = "Salle des fêtes, Auxerre",
                recurrence = Recurrence(
                    "FREQ=WEEKLY;BYDAY=TU",
                    exdates = setOf(h("2027-03-16T19:00"), h("2027-03-30T19:00")),
                    rdates = setOf(h("2027-03-27T15:00")),
                ),
                categorie = Categorie.MUSIQUE, rappels = setOf(Rappel(Duration.ofMinutes(30)), Rappel(Duration.ofDays(1))), version = 4, modifieLe = Instant.parse("2027-01-10T09:00:00Z"),
            ),
            evt(
                "serie@tuttiplan", "Répétition générale", h("2027-03-23T20:00"), h("2027-03-23T22:30"),
                recurrenceId = h("2027-03-23T19:00"), statut = StatutEvenement.PROVISOIRE,
            ),
            evt("vacances@tuttiplan", "Vacances 🏖️ à la mer", Moment.jour("2027-07-01"), Moment.jour("2027-07-15"), categorie = Categorie.FAMILLE, rappels = setOf(Rappel.PAR_DEFAUT_JOURNEE)),
            evt("visio@tuttiplan", "Visio", h("2027-04-05T15:00", "UTC"), h("2027-04-05T16:00", "UTC"), statut = StatutEvenement.ANNULE, rappels = setOf(Rappel(Duration.ZERO))),
            evt("ny@tuttiplan", "Conférence à New York", h("2027-09-14T09:00", "America/New_York"), h("2027-09-14T17:30", "America/New_York")),
            evt(
                "long@tuttiplan",
                "Un titre très long avec des accents éèàùç et des emoji 🎻🎺🥁 qui dépasse largement les soixante-quinze octets d'une ligne",
                Moment.jour("2027-05-01"), Moment.jour("2027-05-02"),
                recurrence = Recurrence("FREQ=YEARLY", exdates = setOf(Moment.jour("2030-05-01"))),
            ),
        )

        @Test
        fun `ecrire puis relire redonne exactement les memes evenements`() {
            val texte = Ics.ecrire(evenements, nomCalendrier = "Perso", horodatage = Instant.parse("2027-02-01T00:00:00Z"))
            val relus = lire(texte)

            assertEquals(emptyList<Avertissement>(), relus.avertissements)
            // Seul l'identifiant interne change (nouveau pour chaque import).
            assertEquals(evenements.map { it.copy(id = UUID(0, 0)) }, relus.evenements.map { it.copy(id = UUID(0, 0)) })
        }

        @Test
        fun `le fichier ecrit respecte la norme - CRLF, lignes de 75 octets max, VTIMEZONE sans TZURL`() {
            val texte = Ics.ecrire(evenements, horodatage = Instant.parse("2027-02-01T00:00:00Z"))
            val lignes = texte.split("\r\n").dropLast(1)

            assertTrue(texte.endsWith("END:VCALENDAR\r\n"))
            assertFalse(lignes.any { '\n' in it || '\r' in it })
            assertTrue(lignes.all { it.toByteArray(Charsets.UTF_8).size <= 75 }, "ligne trop longue")
            assertTrue("TZID:Europe/Paris" in lignes)
            assertTrue("TZID:America/New_York" in lignes)
            assertFalse(lignes.any { it.startsWith("TZID:UTC") }, "UTC n'a pas besoin de VTIMEZONE")
            assertFalse(lignes.any { it.startsWith("TZURL") })
            assertTrue("DTSTART:20270405T150000Z" in lignes)
            assertTrue("DTSTART;VALUE=DATE:20270701" in lignes)
            assertTrue("EXDATE;TZID=Europe/Paris:20270316T190000,20270330T190000" in lignes)
            assertEquals(listOf("TRIGGER:-PT30M", "TRIGGER:-PT24H", "TRIGGER:-PT15H", "TRIGGER:PT0S"), lignes.filter { it.startsWith("TRIGGER") })
        }

        @Test
        fun `pliage - jamais au milieu d'un caractere`() {
            val ligne = "SUMMARY:" + "é🎻".repeat(40)
            val plie = EcritureIcs.plier(ligne)
            val morceaux = plie.split("\r\n")
            assertTrue(morceaux.all { it.toByteArray(Charsets.UTF_8).size <= 75 })
            assertEquals(ligne, morceaux.first() + morceaux.drop(1).joinToString("") { it.drop(1) })
        }
    }

    @Nested
    inner class FichierGoogle {
        private val resultat = lire(fichier("google.ics"))
        private fun parUid(uid: String) = resultat.evenements.filter { it.uid == uid }

        @Test
        fun `quatre evenements lus, sans avertissement`() {
            assertEquals(4, resultat.evenements.size)
            assertEquals(emptyList<Avertissement>(), resultat.avertissements)
            assertTrue(resultat.evenements.all { it.origine == OrigineEvenement.IMPORT && it.calendrierId == calendrier })
        }

        @Test
        fun `serie - heure locale, fuseau, regle, date exclue, textes echappes`() {
            val serie = parUid("7kukuqrfedlm2f9t3vqv1qgkpj@google.com").single { it.estSerie }
            assertEquals(h("2027-03-02T19:00"), serie.debut)
            assertEquals(h("2027-03-02T21:00"), serie.fin)
            assertEquals("FREQ=WEEKLY;BYDAY=TU", serie.recurrence!!.rrule)
            assertEquals(setOf(h("2027-03-16T19:00")), serie.recurrence!!.exdates)
            assertEquals("Salle des fêtes, 12 rue de la Paix, Auxerre", serie.lieu)
            assertEquals("Apporter les partitions.\nPenser au pupitre.", serie.description)
            assertEquals(3L, serie.version)
            assertEquals(Instant.parse("2026-12-15T08:30:00Z"), serie.modifieLe)
        }

        @Test
        fun `occurrence modifiee rattachee a la serie`() {
            val modif = parUid("7kukuqrfedlm2f9t3vqv1qgkpj@google.com").single { it.estException }
            assertEquals(h("2027-03-23T19:00"), modif.recurrenceId)
            assertEquals("Théâtre municipal", modif.lieu)
        }

        @Test
        fun `rappels au format Google - 30 min et 1 jour avant, 9 h la veille pour une journee entiere`() {
            val serie = parUid("7kukuqrfedlm2f9t3vqv1qgkpj@google.com").single { it.estSerie }
            assertEquals(setOf(Rappel(Duration.ofMinutes(30)), Rappel(Duration.ofDays(1))), serie.rappels)
            assertEquals(setOf(Rappel.PAR_DEFAUT_JOURNEE), parUid("vacances-paques-2027@google.com").single().rappels)
            assertEquals(emptySet<Rappel>(), parUid("visio-equipe@google.com").single().rappels)
        }

        @Test
        fun `journee entiere sur plusieurs jours, evenement UTC provisoire, ligne pliee`() {
            val vacances = parUid("vacances-paques-2027@google.com").single()
            assertEquals(Moment.jour("2027-04-12"), vacances.debut)
            assertEquals(Moment.jour("2027-04-17"), vacances.fin)

            val visio = parUid("visio-equipe@google.com").single()
            assertEquals(h("2027-04-05T15:00", "UTC"), visio.debut)
            assertEquals(StatutEvenement.PROVISOIRE, visio.statut)
            assertEquals("Visio avec une équipe dont le nom est assez long pour que Google plie la ligne en deux morceaux", visio.titre)
        }

        @Test
        fun `les occurrences de mars tiennent compte de l'exclusion et de la modification`() {
            val periode = Periode(
                LocalDateTime.parse("2027-03-01T00:00").atZone(paris).toInstant(),
                LocalDateTime.parse("2027-04-01T00:00").atZone(paris).toInstant(),
            )
            val occ = Occurrences.calculer(resultat.evenements, periode, paris).occurrences
            assertEquals(
                listOf(
                    "2027-03-02T19:00 Répétition orchestre",
                    "2027-03-09T19:00 Répétition orchestre",
                    // 16 mars exclu
                    "2027-03-23T20:00 Répétition orchestre (générale)",
                    "2027-03-30T19:00 Répétition orchestre",
                ),
                occ.map { "${(it.debut as Moment.Horaire).heureLocale} ${it.evenement.titre}" },
            )
        }

        @Test
        fun `fins de ligne Windows (CRLF) lues de la meme facon`() {
            val crlf = lire(fichier("google.ics").replace("\r\n", "\n").replace("\n", "\r\n"))
            assertEquals(resultat.evenements.map { it.copy(id = UUID(0, 0)) }, crlf.evenements.map { it.copy(id = UUID(0, 0)) })
        }
    }

    @Nested
    inner class FichierOutlook {
        private val resultat = lire(fichier("outlook.ics"), fuseau = ZoneId.of("America/New_York"))

        @Test
        fun `fuseau Windows reconnu - Europe Paris, heure telle qu'ecrite`() {
            assertEquals(emptyList<Avertissement>(), resultat.avertissements)
            val comite = resultat.evenements.single { it.titre == "Comité de pilotage" }
            assertEquals(h("2027-05-10T10:00"), comite.debut)
            // 10 h à Paris le 10 mai 2027 (heure d'été) = 08 h UTC.
            assertEquals(Instant.parse("2027-05-10T08:00:00Z"), comite.debut.versInstant(paris))
            assertEquals(Instant.parse("2027-05-10T09:30:00Z"), comite.fin.versInstant(paris))
            assertEquals("Ordre du jour en pièce jointe.\n", comite.description)
            assertEquals(setOf(Rappel(Duration.ofMinutes(15))), comite.rappels)
        }

        @Test
        fun `fuseau Windows inconnu - converti dans le fuseau par defaut, meme moment, signale`() {
            val texte = fichier("outlook.ics").replace("Romance Standard Time", "Mars Olympus Mons Time")
            val r = lire(texte, fuseau = ZoneId.of("America/New_York"))
            val comite = r.evenements.single { it.titre == "Comité de pilotage" }
            assertEquals(h("2027-05-10T04:00", "America/New_York"), comite.debut)
            assertTrue(r.avertissements.any { it.raison == RaisonAvertissement.FUSEAU_CONVERTI })
        }

        @Test
        fun `aucun identifiant interne d'ical4j ne sort de la lecture`() {
            val fuseaux = (resultat.evenements + lire(fichier("google.ics")).evenements + lire(fichier("imparfait.ics")).evenements)
                .flatMap { listOf(it.debut, it.fin) }
                .filterIsInstance<Moment.Horaire>()
                .map { it.fuseau.id }
            assertTrue(fuseaux.none { it.startsWith("ical4j") }, "fuseaux : $fuseaux")
        }

        @Test
        fun `journee entiere avec fin egale au debut - corrigee a un jour`() {
            val pont = resultat.evenements.single { it.titre == "Pont de l'Ascension" }
            assertEquals(Moment.jour("2027-05-14"), pont.debut)
            assertEquals(Moment.jour("2027-05-15"), pont.fin)
        }
    }

    @Nested
    inner class FichierImparfait {
        private val resultat = lire(fichier("imparfait.ics"))
        private fun raisons() = resultat.avertissements.map { it.raison to it.uid }

        @Test
        fun `les evenements valides sont importes, les autres signales`() {
            assertEquals(
                setOf("Heure flottante avec durée", "(sans titre)", "Préfixe Mozilla", "EXDATE en date seule"),
                resultat.evenements.map { it.titre }.toSet(),
            )
            assertTrue(RaisonAvertissement.DONNEE_INVALIDE to "trop-frequent" in raisons())
            assertTrue(RaisonAvertissement.SANS_DEBUT to "sans-debut" in raisons())
            assertTrue(resultat.avertissements.any { it.raison == RaisonAvertissement.UID_CREE })
        }

        @Test
        fun `heure flottante dans le fuseau par defaut, fin calculee depuis DURATION`() {
            val e = resultat.evenements.single { it.titre == "Heure flottante avec durée" }
            assertEquals(h("2027-06-01T09:00"), e.debut)
            assertEquals(h("2027-06-01T10:30"), e.fin)
        }

        @Test
        fun `journee entiere sans fin - dure un jour, titre par defaut`() {
            val e = resultat.evenements.single { it.uid == "sans-titre" }
            assertEquals(Moment.jour("2027-06-03"), e.fin)
        }

        @Test
        fun `prefixe Mozilla retire du fuseau, categorie reconnue en francais`() {
            val e = resultat.evenements.single { it.uid == "mozilla" }
            assertEquals(h("2027-06-04T18:00"), e.debut)
            assertEquals(Categorie.TRAVAIL, e.categorie)
        }

        @Test
        fun `date exclue en date seule alignee sur l'heure de la serie`() {
            val e = resultat.evenements.single { it.uid == "exdate-date" }
            assertEquals(setOf(h("2027-06-08T08:00")), e.recurrence!!.exdates)
        }
    }

    @Nested
    inner class RappelsNonPrisEnCharge {
        private fun avecAlarmes(vararg triggers: String): ResultatImport = lire(
            buildString {
                append("BEGIN:VCALENDAR\nVERSION:2.0\nPRODID:-//Test//Test//FR\nBEGIN:VEVENT\nUID:alarmes\n")
                append("DTSTART:20270601T090000Z\nDTEND:20270601T100000Z\nSUMMARY:Alarmes\n")
                triggers.forEach { append("BEGIN:VALARM\nACTION:DISPLAY\nDESCRIPTION:Rappel\n$it\nEND:VALARM\n") }
                append("END:VEVENT\nEND:VCALENDAR\n")
            },
        )

        @Test
        fun `seuls les rappels avant le debut sont gardes, les autres sont signales`() {
            val r = avecAlarmes(
                "TRIGGER:-PT10M",
                "TRIGGER;VALUE=DATE-TIME:20270601T080000Z",
                "TRIGGER;RELATED=END:-PT5M",
                "TRIGGER:PT5M",
                "TRIGGER:-P5W",
            )
            assertEquals(setOf(Rappel(Duration.ofMinutes(10))), r.evenements.single().rappels)
            assertEquals(4, r.avertissements.count { it.raison == RaisonAvertissement.NON_PRIS_EN_CHARGE && it.uid == "alarmes" })
        }

        @Test
        fun `rappels en double fusionnes, cinq au maximum`() {
            val r = avecAlarmes("TRIGGER:-PT10M", "TRIGGER:-PT10M", "TRIGGER:-PT1H", "TRIGGER:-PT2H", "TRIGGER:-PT3H", "TRIGGER:-PT4H", "TRIGGER:-P1W")
            assertEquals(listOf(10L, 60, 120, 180, 240), r.evenements.single().rappels.sorted().map { it.avant.toMinutes() })
            assertTrue(r.avertissements.any { it.raison == RaisonAvertissement.NON_PRIS_EN_CHARGE })
        }
    }

    @Nested
    inner class FichiersRefuses {
        @Test
        fun `texte qui n'est pas un fichier iCalendar`() {
            assertThrows<IcsIllisible> { lire("Bonjour, ceci n'est pas un agenda.") }
        }

        @Test
        fun `fichier trop volumineux`() {
            assertThrows<IcsIllisible> { lire("X".repeat(Ics.TAILLE_MAX + 1)) }
        }
    }

    @Nested
    inner class Configuration {
        @Test
        fun `ical4j ne telecharge jamais de fuseau sur Internet`() {
            assertEquals("false", Configurator.getProperty("net.fortuna.ical4j.timezone.update.enabled").orElse(null))
        }

        @Test
        fun `correspondance des noms de fuseaux`() {
            assertEquals(paris, LectureIcs.versIana("Europe/Paris"))
            assertEquals(paris, LectureIcs.versIana("/mozilla.org/20050126_1/Europe/Paris"))
            assertEquals(ZoneId.of("America/Argentina/Buenos_Aires"), LectureIcs.versIana("/softwarestudio.org/Olson_20011030_5/America/Argentina/Buenos_Aires"))
            assertEquals(paris, LectureIcs.versIana("Romance Standard Time"))
            assertEquals(ZoneId.of("America/New_York"), LectureIcs.versIana("Eastern Standard Time"))
            assertNull(LectureIcs.versIana("Fuseau imaginaire"))
        }
    }
}
