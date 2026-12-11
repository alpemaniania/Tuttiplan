package com.mit3l.tuttiplan.donnees

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class DepotReglagesTest {

    private val contexte: Context = ApplicationProvider.getApplicationContext()
    private val fichier = "reglages-${UUID.randomUUID()}"
    private val portees = mutableListOf<CoroutineScope>()

    /** Un dépôt sur [fichier] ; chaque ouverture a sa portée, comme après un redémarrage de l'app. */
    private fun ouvrir(): DepotReglages {
        val portee = CoroutineScope(Dispatchers.IO + SupervisorJob()).also(portees::add)
        return DepotReglages.ouvrir(contexte, fichier, portee)
    }

    /** Ferme le fichier comme le ferait l'arrêt de l'app (DataStore interdit deux ouvertures simultanées). */
    private suspend fun fermer() = portees.removeAt(portees.lastIndex).coroutineContext.job.cancelAndJoin()

    @After
    fun arreter() = portees.forEach { it.cancel() }

    @Test
    fun `premier lancement - valeurs par defaut`() = runBlocking {
        assertEquals(Reglages(), ouvrir().reglages.first())
    }

    @Test
    fun `les reglages sont gardes apres un redemarrage`() = runBlocking {
        val perso = UUID.randomUUID()
        val travail = UUID.randomUUID()
        ouvrir().apply {
            changerTheme(Theme.SOMBRE)
            changerCouleursDynamiques(false)
            choisirAgendaParDefaut(travail)
            afficherAgenda(perso, visible = false)
        }
        fermer()
        assertEquals(Reglages(Theme.SOMBRE, false, travail, setOf(perso)), ouvrir().reglages.first())
    }

    @Test
    fun `masquer puis reafficher un agenda`() = runBlocking {
        val depot = ouvrir()
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        depot.afficherAgenda(a, visible = false)
        depot.afficherAgenda(b, visible = false)
        depot.afficherAgenda(a, visible = true)
        assertEquals(setOf(b), depot.reglages.first().agendasMasques)
    }

    @Test
    fun `agenda supprime - oublie partout`() = runBlocking {
        val depot = ouvrir()
        val a = UUID.randomUUID()
        depot.choisirAgendaParDefaut(a)
        depot.afficherAgenda(a, visible = false)
        depot.oublierAgenda(a)
        val r = depot.reglages.first()
        assertNull(r.agendaParDefaut)
        assertFalse(a in r.agendasMasques)
    }

    @Test
    fun `fichier abime - valeurs par defaut, sans plantage`() = runBlocking {
        val f = contexte.preferencesDataStoreFile(fichier)
        f.parentFile?.mkdirs()
        f.writeBytes(byteArrayOf(0x7F, 0x00, 0x13, 0x37, 0x42))
        val depot = ouvrir()
        assertEquals(Reglages(), depot.reglages.first())
        // Et on peut de nouveau enregistrer.
        depot.changerTheme(Theme.CLAIR)
        assertEquals(Theme.CLAIR, depot.reglages.first().theme)
    }
}
