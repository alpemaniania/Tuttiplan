package com.mit3l.tuttiplan.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProjetTest {
    @Test
    fun `le nom du projet est Tuttiplan`() {
        assertEquals("Tuttiplan", Projet.NOM)
    }

    @Test
    fun `la version de l'API est positive`() {
        assertTrue(Projet.VERSION_API >= 1)
    }
}
