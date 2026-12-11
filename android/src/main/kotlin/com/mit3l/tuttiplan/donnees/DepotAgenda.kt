package com.mit3l.tuttiplan.donnees

import android.util.Log
import androidx.room3.withWriteTransaction
import com.mit3l.tuttiplan.core.edition.Cible
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Fournisseur
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrences
import com.mit3l.tuttiplan.core.recurrence.Periode
import com.mit3l.tuttiplan.core.recurrence.ResultatOccurrences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.util.UUID

/**
 * Point d'entrée des écrans vers les données de l'agenda : ils ne voient que le modèle de
 * `core`, jamais les tables. Tout fonctionne sans réseau.
 */
class DepotAgenda(private val base: BaseTuttiplan) {

    private val calendriers = base.calendriers()
    private val evenements = base.evenements()

    // --- Calendriers ---

    fun calendriers(): Flow<List<Calendrier>> =
        calendriers.observerTous().map { lignes -> lignes.mapNotNull(::calendrierOuNull) }

    /**
     * Au premier lancement, crée un calendrier local pour que l'app soit utilisable tout de
     * suite. Ne fait rien s'il en existe déjà un. Renvoie le calendrier créé, sinon null.
     */
    suspend fun assurerCalendrierParDefaut(nom: String, fuseau: ZoneId): Calendrier? =
        base.withWriteTransaction {
            if (calendriers.nombre() > 0) {
                null
            } else {
                Calendrier(
                    id = UUID.randomUUID(),
                    proprietaireId = PROPRIETAIRE_LOCAL,
                    fournisseur = Fournisseur.TUTTIPLAN,
                    nom = nom,
                    couleur = COULEUR_PAR_DEFAUT,
                    fuseauParDefaut = fuseau,
                ).also { calendriers.enregistrer(Mappeurs.versEntite(it)) }
            }
        }

    suspend fun enregistrerCalendrier(calendrier: Calendrier) = calendriers.enregistrer(Mappeurs.versEntite(calendrier))

    /** Nombre d'événements de l'agenda [id] (une série compte pour un), pour prévenir avant de le supprimer. */
    suspend fun nombreEvenements(id: UUID): Int = evenements.nombreDansCalendrier(id.toString())

    /** Supprime un calendrier et tous ses événements. */
    suspend fun supprimerCalendrier(id: UUID) = calendriers.supprimer(id.toString())

    // --- Événements ---

    /**
     * Occurrences à afficher sur [periode], recalculées à chaque changement de la base.
     * Le calcul (répétitions) se fait hors du fil d'affichage.
     */
    fun occurrences(periode: Periode, fuseauAffichage: ZoneId): Flow<ResultatOccurrences> =
        evenements.observerPeriode(
            periode.debut.minus(Mappeurs.MARGE).toEpochMilli(),
            periode.fin.plus(Mappeurs.MARGE).toEpochMilli(),
        )
            .map { lignes -> Occurrences.calculer(lignes.mapNotNull(::evenementOuNull), periode, fuseauAffichage) }
            .flowOn(Dispatchers.Default)

    /** Émet à chaque création, modification ou suppression d'événement (et une fois au départ). */
    fun changementsEvenements(): Flow<Unit> = base.invalidationTracker.createFlow("evenement").map { }

    /** Événements utiles pour [periode] (séries comprises), sans mise à jour automatique. */
    suspend fun evenementsPour(periode: Periode): List<Evenement> =
        evenements.periode(
            periode.debut.minus(Mappeurs.MARGE).toEpochMilli(),
            periode.fin.plus(Mappeurs.MARGE).toEpochMilli(),
        ).mapNotNull(::evenementOuNull)

    suspend fun evenement(id: UUID): Evenement? = evenements.parId(id.toString())?.let(::evenementOuNull)

    /** Une série et ses occurrences modifiées (pour [com.mit3l.tuttiplan.core.edition.EditionSerie]). */
    suspend fun serieEtExceptions(uid: String, calendrierId: UUID): List<Evenement> =
        evenements.parUid(uid, calendrierId.toString()).mapNotNull(::evenementOuNull)

    /**
     * Ce que l'on modifie ou supprime quand on touche l'occurrence [debut]–[fin] de l'événement
     * [id] : un événement simple, ou une occurrence avec sa série. Null s'il n'existe plus.
     * Une occurrence modifiée dont la série a disparu est traitée comme un événement simple.
     */
    suspend fun cible(id: UUID, debut: Moment, fin: Moment, dateOrigine: Moment): Cible? {
        val e = evenement(id)?.takeUnless { it.supprime } ?: return null
        if (!e.estSerie && !e.estException) return Cible.Simple(e)
        val famille = serieEtExceptions(e.uid, e.calendrierId).filterNot { it.supprime }
        val serie = famille.firstOrNull { it.estSerie } ?: return Cible.Simple(e)
        return Cible.DansUneSerie(serie, famille.filter { it.estException }, Occurrence(e, debut, fin, dateOrigine))
    }

    /**
     * Enregistre des événements créés ou modifiés, tous ou aucun. Une suppression est un
     * événement marqué `supprime` (gardé pour pouvoir synchroniser la suppression plus tard).
     */
    suspend fun enregistrer(liste: List<Evenement>) {
        if (liste.isNotEmpty()) evenements.enregistrer(liste.map(Mappeurs::versEntite))
    }

    // --- Lignes abîmées : ignorées et signalées, jamais de plantage ---

    private fun calendrierOuNull(ligne: CalendrierEntite): Calendrier? =
        runCatching { Mappeurs.versModele(ligne) }
            .onFailure { Log.w(TAG, "Calendrier ${ligne.id} illisible, ignoré : ${it.message}") }
            .getOrNull()

    private fun evenementOuNull(ligne: EvenementEntite): Evenement? =
        runCatching { Mappeurs.versModele(ligne) }
            .onFailure { Log.w(TAG, "Événement ${ligne.id} illisible, ignoré : ${it.message}") }
            .getOrNull()

    companion object {
        private const val TAG = "DepotAgenda"

        /** Propriétaire des calendriers tant qu'aucun compte n'est connecté (jalon 4). */
        val PROPRIETAIRE_LOCAL: UUID = UUID(0, 0)

        const val COULEUR_PAR_DEFAUT = "#1E88E5"
    }
}
