package com.mit3l.tuttiplan.donnees

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/** Accès aux calendriers. Les `Flow` se mettent à jour seuls quand la table change. */
@Dao
interface CalendrierDao {

    @Query("SELECT * FROM calendrier ORDER BY nom COLLATE NOCASE")
    fun observerTous(): Flow<List<CalendrierEntite>>

    @Query("SELECT * FROM calendrier WHERE id = :id")
    suspend fun parId(id: String): CalendrierEntite?

    @Query("SELECT COUNT(*) FROM calendrier")
    suspend fun nombre(): Int

    @Upsert
    suspend fun enregistrer(calendrier: CalendrierEntite)

    /** Supprime le calendrier et, par cascade, tous ses événements. */
    @Query("DELETE FROM calendrier WHERE id = :id")
    suspend fun supprimer(id: String)
}

/** Accès aux événements. */
@Dao
interface EvenementDao {

    /**
     * Événements utiles pour afficher une période : ceux qui la touchent, plus toutes les
     * séries et occurrences modifiées (une série commencée il y a longtemps, ou une
     * occurrence déplacée, peut tomber dans la période). Les supprimés sont exclus.
     */
    @Query(
        """
        SELECT * FROM evenement
        WHERE supprime = 0
          AND (rrule IS NOT NULL OR recurrenceId IS NOT NULL OR (debutUtc < :finUtc AND finUtc >= :debutUtc))
        """,
    )
    fun observerPeriode(debutUtc: Long, finUtc: Long): Flow<List<EvenementEntite>>

    /** Version ponctuelle de [observerPeriode] (calcul des rappels, par exemple). */
    @Query(
        """
        SELECT * FROM evenement
        WHERE supprime = 0
          AND (rrule IS NOT NULL OR recurrenceId IS NOT NULL OR (debutUtc < :finUtc AND finUtc >= :debutUtc))
        """,
    )
    suspend fun periode(debutUtc: Long, finUtc: Long): List<EvenementEntite>

    @Query("SELECT * FROM evenement WHERE id = :id")
    suspend fun parId(id: String): EvenementEntite?

    /** Nombre d'événements (séries comptées une fois) d'un calendrier, supprimés exclus. */
    @Query("SELECT COUNT(*) FROM evenement WHERE calendrierId = :calendrierId AND supprime = 0 AND recurrenceId IS NULL")
    suspend fun nombreDansCalendrier(calendrierId: String): Int

    /** Une série et ses occurrences modifiées (même uid), supprimées comprises. */
    @Query("SELECT * FROM evenement WHERE uid = :uid AND calendrierId = :calendrierId")
    suspend fun parUid(uid: String, calendrierId: String): List<EvenementEntite>

    /** Enregistre plusieurs événements d'un coup : tout ou rien. */
    @Upsert
    suspend fun enregistrer(evenements: List<EvenementEntite>)
}
