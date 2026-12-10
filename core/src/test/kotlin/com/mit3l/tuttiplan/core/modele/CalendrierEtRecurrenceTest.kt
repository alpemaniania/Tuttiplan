package com.mit3l.tuttiplan.core.modele

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration
import java.time.ZoneId
import java.util.UUID

class CalendrierEtRecurrenceTest {

    private fun calendrier(nom: String = "Perso", couleur: String = "#2563EB") = Calendrier(
        id = UUID.randomUUID(),
        proprietaireId = UUID.randomUUID(),
        fournisseur = Fournisseur.TUTTIPLAN,
        nom = nom,
        couleur = couleur,
        fuseauParDefaut = ZoneId.of("Europe/Paris"),
    )

    @Test
    fun `calendrier - relances par defaut J-7 et J-1`() {
        assertEquals(listOf(Duration.ofDays(7), Duration.ofDays(1)), calendrier().politiqueRelance.delais)
    }

    @Test
    fun `calendrier - nom vide et couleur invalide refuses`() {
        assertEquals(ErreurValidation.NOM_CALENDRIER_VIDE, assertThrows<DonneeInvalide> { calendrier(nom = "") }.erreur)
        assertEquals(ErreurValidation.COULEUR_INVALIDE, assertThrows<DonneeInvalide> { calendrier(couleur = "bleu") }.erreur)
    }

    @Test
    fun `relance - delai negatif refuse`() {
        assertEquals(
            ErreurValidation.DELAI_RELANCE_NEGATIF,
            assertThrows<DonneeInvalide> { PolitiqueRelance(delais = listOf(Duration.ofDays(-1))) }.erreur,
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["FREQ=WEEKLY;BYDAY=TU", "FREQ=MONTHLY;BYDAY=1MO", "INTERVAL=2;FREQ=DAILY", "FREQ=YEARLY;COUNT=5"])
    fun `regles de recurrence acceptees`(rrule: String) {
        Recurrence(rrule)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "RRULE:FREQ=DAILY", "BYDAY=TU", "FREQ=SOUVENT"])
    fun `regles mal formees refusees`(rrule: String) {
        assertEquals(ErreurValidation.RRULE_INVALIDE, assertThrows<DonneeInvalide> { Recurrence(rrule) }.erreur)
    }

    @ParameterizedTest
    @ValueSource(strings = ["FREQ=SECONDLY", "FREQ=MINUTELY;INTERVAL=5"])
    fun `frequences trop elevees refusees`(rrule: String) {
        assertEquals(ErreurValidation.RRULE_FREQUENCE_TROP_ELEVEE, assertThrows<DonneeInvalide> { Recurrence(rrule) }.erreur)
    }
}
