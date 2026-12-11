package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Fournisseur
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.ZoneId
import java.util.UUID

class EditionCalendrierTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val proprietaire = UUID(0, 0)

    private fun agenda(nom: String, couleur: String) =
        Calendrier(UUID.randomUUID(), proprietaire, Fournisseur.TUTTIPLAN, nom, couleur, paris)

    @Test
    fun `chaque couleur de la palette est valide et unique`() {
        val hex = CouleurAgenda.entries.map { it.hex.uppercase() }
        assertEquals(hex.size, hex.toSet().size)
        CouleurAgenda.entries.forEach { agenda("Test", it.hex) }
    }

    @Test
    fun `retrouver une couleur de la palette, majuscules ou non`() {
        assertEquals(CouleurAgenda.ROUGE, CouleurAgenda.depuis("#e53935"))
        assertNull(CouleurAgenda.depuis("#123456"))
    }

    @Test
    fun `nouvel agenda - premiere couleur libre`() {
        assertEquals(CouleurAgenda.BLEU, CouleurAgenda.suivante(emptyList()))
        val existants = listOf(agenda("Perso", CouleurAgenda.BLEU.hex), agenda("Travail", CouleurAgenda.VERT.hex), agenda("Import", "#123456"))
        assertEquals(CouleurAgenda.SARCELLE, CouleurAgenda.suivante(existants))
        assertEquals(CouleurAgenda.SARCELLE.hex, BrouillonCalendrier.nouveau(existants).couleur)
    }

    @Test
    fun `toutes les couleurs prises - on recommence la palette`() {
        val existants = CouleurAgenda.entries.map { agenda(it.name, it.hex) } + agenda("Encore", "#123456")
        assertEquals(CouleurAgenda.SARCELLE, CouleurAgenda.suivante(existants))
    }

    @Test
    fun `nom vide ou trop long`() {
        assertEquals(listOf(ErreurValidation.NOM_CALENDRIER_VIDE), BrouillonCalendrier("   ", CouleurAgenda.BLEU.hex).erreurs())
        val long = "a".repeat(BrouillonCalendrier.NOM_MAX + 1)
        assertEquals(listOf(ErreurValidation.NOM_CALENDRIER_TROP_LONG), BrouillonCalendrier(long, CouleurAgenda.BLEU.hex).erreurs())
        assertTrue(BrouillonCalendrier(" ${"a".repeat(BrouillonCalendrier.NOM_MAX)} ", CouleurAgenda.BLEU.hex).erreurs().isEmpty())
    }

    @Test
    fun `creer - nom sans espaces autour, agenda local`() {
        val id = UUID.randomUUID()
        val c = BrouillonCalendrier("  Travail ", CouleurAgenda.ORANGE.hex).creer(id, proprietaire, paris)
        assertEquals(id, c.id)
        assertEquals("Travail", c.nom)
        assertEquals(CouleurAgenda.ORANGE.hex, c.couleur)
        assertEquals(Fournisseur.TUTTIPLAN, c.fournisseur)
        assertEquals(paris, c.fuseauParDefaut)
    }

    @Test
    fun `modifier - seuls le nom et la couleur changent`() {
        val base = agenda("Perso", CouleurAgenda.BLEU.hex).copy(fournisseur = Fournisseur.ICS_IMPORT, curseurSynchro = "42")
        val b = BrouillonCalendrier.depuis(base)
        assertEquals(BrouillonCalendrier("Perso", CouleurAgenda.BLEU.hex), b)
        val modifie = b.copy(nom = "Famille ", couleur = CouleurAgenda.ROSE.hex).appliquerA(base)
        assertEquals(base.copy(nom = "Famille", couleur = CouleurAgenda.ROSE.hex), modifie)
    }

    @Test
    fun `brouillon invalide - refuse`() {
        val vide = BrouillonCalendrier("", CouleurAgenda.BLEU.hex)
        assertThrows<IllegalArgumentException> { vide.creer(UUID.randomUUID(), proprietaire, paris) }
        assertThrows<IllegalArgumentException> { vide.appliquerA(agenda("Perso", CouleurAgenda.BLEU.hex)) }
    }

    @Test
    fun `on garde toujours au moins un agenda`() {
        assertFalse(BrouillonCalendrier.peutSupprimer(1))
        assertTrue(BrouillonCalendrier.peutSupprimer(2))
    }
}
