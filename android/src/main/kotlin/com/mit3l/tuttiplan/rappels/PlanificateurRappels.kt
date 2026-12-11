package com.mit3l.tuttiplan.rappels

import com.mit3l.tuttiplan.core.rappels.RappelAProgrammer
import com.mit3l.tuttiplan.core.rappels.Rappels
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.DepotReglages
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Réveille l'app à un instant donné (une seule alarme à la fois : la nouvelle remplace l'ancienne). */
fun interface Reveil {
    fun programmer(quand: Instant)
}

/** Affiche les rappels arrivés à échéance. */
fun interface Notifieur {
    fun afficher(rappels: List<RappelAProgrammer>, fuseau: ZoneId)
}

/**
 * Chef d'orchestre des rappels sur le téléphone.
 *
 * Une seule alarme est programmée : celle du prochain rappel. Quand elle sonne (ou quand un
 * événement change, au démarrage du téléphone, au changement d'heure…), [replanifier] affiche
 * ce qui est échu et programme l'alarme suivante. Une série sans fin ne crée donc jamais des
 * milliers d'alarmes, et rien n'est à « nettoyer » quand un événement est supprimé.
 */
class PlanificateurRappels(
    private val depot: DepotAgenda,
    private val reglages: DepotReglages,
    private val horloge: Clock,
    private val fuseau: () -> ZoneId,
    private val reveil: Reveil,
    private val notifieur: Notifieur,
) {
    /** Deux déclencheurs en même temps (alarme + modification) : l'un attend l'autre. */
    private val verrou = Mutex()

    suspend fun replanifier() = verrou.withLock {
        val maintenant = horloge.instant()
        val zone = fuseau()
        val evenements = depot.evenementsPour(Rappels.periodeUtile(maintenant))
        val plan = Rappels.planifier(evenements, reglages.repereRappels(), maintenant, zone)
        // Notifier avant de noter le repère : en cas d'arrêt brutal entre les deux, un rappel
        // peut s'afficher deux fois, mais n'est jamais perdu.
        if (plan.aNotifier.isNotEmpty()) notifieur.afficher(plan.aNotifier, zone)
        reglages.noterRepereRappels(plan.repere)
        reveil.programmer(plan.prochainReveil)
    }
}
