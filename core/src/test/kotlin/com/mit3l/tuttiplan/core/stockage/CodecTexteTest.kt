package com.mit3l.tuttiplan.core.stockage

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration
import java.util.Locale

class CodecTexteTest {

    @Test
    fun `formats ecrits`() {
        assertEquals("2027-03-02", CodecTexte.ecrire(Moment.jour("2027-03-02")))
        assertEquals("2027-03-02T19:00:00[Europe/Paris]", CodecTexte.ecrire(Moment.horaire("2027-03-02T19:00", "Europe/Paris")))
        assertEquals("2027-04-05T15:00:30[UTC]", CodecTexte.ecrire(Moment.horaire("2027-04-05T15:00:30", "UTC")))
    }

    @Test
    fun `ecrire puis relire redonne la meme valeur`() {
        listOf(
            Moment.jour("2028-02-29"),
            Moment.horaire("2027-03-28T02:30", "Europe/Paris"), // heure qui n'existe pas (changement d'heure) : gardée telle quelle
            Moment.horaire("2027-09-14T09:00", "America/Argentina/Buenos_Aires"),
        ).forEach { assertEquals(it, CodecTexte.lireMoment(CodecTexte.ecrire(it))) }
    }

    @Test
    fun `le format ne depend pas de la langue du telephone`() {
        val avant = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("2027-03-02T19:00:00[Europe/Paris]", CodecTexte.ecrire(Moment.horaire("2027-03-02T19:00", "Europe/Paris")))
        } finally {
            Locale.setDefault(avant)
        }
    }

    @Test
    fun `listes de dates triees, vides comprises`() {
        val dates = setOf(Moment.horaire("2027-03-30T19:00", "Europe/Paris"), Moment.horaire("2027-03-16T19:00", "Europe/Paris"))
        val texte = CodecTexte.ecrireMoments(dates)
        assertEquals("2027-03-16T19:00:00[Europe/Paris],2027-03-30T19:00:00[Europe/Paris]", texte)
        assertEquals(dates, CodecTexte.lireMoments(texte))
        assertEquals("", CodecTexte.ecrireMoments(emptySet()))
        assertEquals(emptySet<Moment>(), CodecTexte.lireMoments(""))
    }

    @Test
    fun `rappels en secondes`() {
        val rappels = setOf(Rappel.PAR_DEFAUT_JOURNEE, Rappel.PAR_DEFAUT_HORAIRE)
        assertEquals("1800,54000", CodecTexte.ecrireRappels(rappels))
        assertEquals(rappels, CodecTexte.lireRappels("1800,54000"))
        assertEquals(emptySet<Rappel>(), CodecTexte.lireRappels(""))
        assertEquals(setOf(Rappel(Duration.ZERO)), CodecTexte.lireRappels("0"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "hier", "2027-13-01", "2027-03-02T19:00:00[Europe/Paris", "2027-03-02T19:00:00[Mars/Olympus]", "2027-03-02T25:00:00[UTC]"])
    fun `texte illisible refuse proprement`(texte: String) {
        assertThrows<IllegalArgumentException> { CodecTexte.lireMoment(texte) }
    }
}
