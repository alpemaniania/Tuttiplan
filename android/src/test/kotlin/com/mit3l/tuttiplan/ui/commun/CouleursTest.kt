package com.mit3l.tuttiplan.ui.commun

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mit3l.tuttiplan.core.edition.CouleurAgenda
import com.mit3l.tuttiplan.donnees.DepotAgenda
import org.junit.Assert.assertTrue
import org.junit.Test

class CouleursTest {

    /** Rapport de contraste WCAG entre deux couleurs (de 1 à 21). */
    private fun contraste(a: Color, b: Color): Float {
        val (clair, fonce) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (clair + 0.05f) / (fonce + 0.05f)
    }

    @Test
    fun `texte lisible sur chaque couleur d'agenda - contraste d'au moins 4,5`() {
        val hex = CouleurAgenda.entries.map { it.hex } + DepotAgenda.COULEUR_PAR_DEFAUT
        val trop = hex.filter { val fond = Couleurs.agenda(it); contraste(Couleurs.texteSur(fond), fond) < 4.5f }
        assertTrue("contraste insuffisant : $trop", trop.isEmpty())
    }
}
