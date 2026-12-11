package com.mit3l.tuttiplan.rappels

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mit3l.tuttiplan.MainActivity
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.rappels.RappelAProgrammer
import com.mit3l.tuttiplan.donnees.BaseTuttiplan
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.DepotReglages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/** Horloge qu'on avance à la main. */
private class HorlogeTest(var t: Instant) : Clock() {
    override fun instant(): Instant = t
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr")
class PlanificateurRappelsTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val contexte: Application = ApplicationProvider.getApplicationContext()
    private val portee = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var base: BaseTuttiplan
    private lateinit var depot: DepotAgenda
    private lateinit var perso: Calendrier
    private lateinit var planificateur: PlanificateurRappels

    private fun aParis(t: String): Instant = LocalDateTime.parse(t).atZone(paris).toInstant()
    private val horloge = HorlogeTest(aParis("2027-03-10T10:00"))
    private val reveils = mutableListOf<Instant>()
    private val notifies = mutableListOf<String>()

    @Before
    fun preparer() = runBlocking {
        base = BaseTuttiplan.enMemoire(contexte)
        depot = DepotAgenda(base)
        perso = depot.assurerCalendrierParDefaut("Personnel", paris)!!
        val reglages = DepotReglages.ouvrir(contexte, "reglages-${UUID.randomUUID()}", portee)
        planificateur = PlanificateurRappels(
            depot, reglages, horloge, { paris },
            reveil = { reveils += it },
            notifieur = { rappels, _ -> notifies += rappels.map { it.occurrence.evenement.titre } },
        )
    }

    @After
    fun fermer() {
        base.close()
        portee.cancel()
    }

    private fun dentiste(rappels: Set<Rappel> = setOf(Rappel(Duration.ofMinutes(30)))) = Evenement(
        id = UUID.randomUUID(), calendrierId = perso.id, uid = "dentiste@test", titre = "Dentiste",
        debut = Moment.horaire("2027-03-10T14:00", "Europe/Paris"), fin = Moment.horaire("2027-03-10T14:30", "Europe/Paris"),
        rappels = rappels,
    )

    private fun passer(heure: String) = runBlocking {
        horloge.t = aParis(heure)
        planificateur.replanifier()
    }

    @Test
    fun `l'alarme est programmee au prochain rappel, la notification part a l'heure, une seule fois`() {
        runBlocking { depot.enregistrer(listOf(dentiste())) }
        passer("2027-03-10T10:00")
        assertEquals(aParis("2027-03-10T13:30"), reveils.last())
        assertTrue(notifies.isEmpty())

        passer("2027-03-10T13:30") // l'alarme sonne
        assertEquals(listOf("Dentiste"), notifies)
        // Plus de rappel cette semaine : réveil dans 7 jours pour recalculer.
        assertEquals(aParis("2027-03-17T13:30:00"), reveils.last())

        passer("2027-03-10T13:31") // autre déclencheur juste après
        assertEquals(listOf("Dentiste"), notifies)
    }

    @Test
    fun `evenement supprime avant son rappel - aucune notification`() {
        val e = dentiste()
        runBlocking { depot.enregistrer(listOf(e)) }
        passer("2027-03-10T10:00")
        runBlocking { depot.enregistrer(listOf(e.copy(supprime = true, version = e.version + 1))) }
        passer("2027-03-10T13:30")
        assertTrue(notifies.isEmpty())
    }

    @Test
    fun `telephone eteint pendant le rappel - notification au redemarrage`() {
        runBlocking { depot.enregistrer(listOf(dentiste())) }
        passer("2027-03-10T10:00")
        passer("2027-03-10T13:45") // redémarré après l'heure du rappel, avant le rendez-vous
        assertEquals(listOf("Dentiste"), notifies)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr")
class RappelsAndroidTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val contexte: Application = ApplicationProvider.getApplicationContext()
    private val alarmes = shadowOf(contexte.getSystemService(AlarmManager::class.java))
    private val notifications = shadowOf(contexte.getSystemService(NotificationManager::class.java))

    /**
     * Au démarrage, l'app (TuttiplanApp, lancée aussi par Robolectric) programme elle-même son
     * alarme, en arrière-plan. On attend qu'elle l'ait fait, puis on l'annule, pour partir de zéro.
     */
    @Before
    fun partirDeZero() {
        attendre { alarmes.peekNextScheduledAlarm() != null }
        val intention = PendingIntent.getBroadcast(
            contexte, 0, Intent(contexte, RecepteurReveil::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        contexte.getSystemService(AlarmManager::class.java).cancel(intention)
        assertNull(alarmes.peekNextScheduledAlarm())
    }

    private fun attendre(condition: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < limite) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }

    private fun rappel(titre: String, debut: String, lieu: String? = null): RappelAProgrammer {
        val e = Evenement(
            id = UUID.randomUUID(), calendrierId = UUID.randomUUID(), uid = "$titre@test", titre = titre,
            debut = Moment.horaire(debut, "Europe/Paris"), fin = Moment.horaire(LocalDateTime.parse(debut).plusMinutes(30).toString(), "Europe/Paris"),
            lieu = lieu, rappels = setOf(Rappel(Duration.ofMinutes(30))),
        )
        val o = com.mit3l.tuttiplan.core.recurrence.Occurrence(e, e.debut, e.fin, e.debut)
        return RappelAProgrammer(Instant.now(), o, e.rappels.single())
    }

    @Test
    fun `une seule alarme exacte - la nouvelle remplace l'ancienne`() {
        val reveil = ReveilAndroid(contexte)
        reveil.programmer(Instant.parse("2027-03-10T12:30:00Z"))
        reveil.programmer(Instant.parse("2027-03-10T13:30:00Z"))
        assertEquals(1, alarmes.scheduledAlarms.size)
        val alarme = alarmes.peekNextScheduledAlarm()!!
        assertEquals(Instant.parse("2027-03-10T13:30:00Z").toEpochMilli(), alarme.triggerAtTime)
        assertEquals(AlarmManager.RTC_WAKEUP, alarme.type)
    }

    @Test
    fun `notification - titre, horaire et lieu, ouvre l'evenement`() {
        shadowOf(contexte).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotifieurAndroid.creerCanal(contexte)
        val r = rappel("Dentiste", "2027-03-10T14:00", lieu = "Auxerre")
        NotifieurAndroid(contexte).afficher(listOf(r), paris)

        val n = notifications.allNotifications.single()
        val extras = n.extras
        assertEquals("Dentiste", extras.getCharSequence("android.title").toString())
        val texte = extras.getCharSequence("android.text").toString()
        assertTrue(texte, texte.contains("14:00") && texte.contains("Auxerre"))
        assertEquals(NotifieurAndroid.CANAL, n.channelId)

        val ouverture = shadowOf(n.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, ouverture.component?.className)
        assertEquals(r.occurrence.evenement.id.toString(), ouverture.getStringExtra(NotifieurAndroid.EXTRA_ID))
    }

    @Test
    fun `deux rappels du meme evenement - une seule notification`() {
        shadowOf(contexte).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotifieurAndroid.creerCanal(contexte)
        val r = rappel("Dentiste", "2027-03-10T14:00")
        NotifieurAndroid(contexte).afficher(listOf(r, r.copy(quand = r.quand.plusSeconds(60))), paris)
        assertEquals(1, notifications.allNotifications.size)
    }

    @Test
    fun `notifications refusees - rien n'est affiche`() {
        shadowOf(contexte).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotifieurAndroid(contexte).afficher(listOf(rappel("Dentiste", "2027-03-10T14:00")), paris)
        assertTrue(notifications.allNotifications.isEmpty())
        assertTrue(!NotifieurAndroid.autorisees(contexte))
    }

    @Test
    fun `redemarrage du telephone - l'alarme est reprogrammee`() {
        contexte.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED).setClass(contexte, RecepteurSysteme::class.java))
        // La replanification tourne en arrière-plan : on attend l'alarme (5 s au plus).
        attendre { alarmes.peekNextScheduledAlarm() != null }
        assertNotNull(alarmes.peekNextScheduledAlarm())
    }

    @Test
    fun `demande inconnue envoyee au recepteur systeme - ignoree`() {
        contexte.sendBroadcast(Intent("com.exemple.PIRATE").setClass(contexte, RecepteurSysteme::class.java))
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(300)
        assertNull(alarmes.peekNextScheduledAlarm())
    }
}
