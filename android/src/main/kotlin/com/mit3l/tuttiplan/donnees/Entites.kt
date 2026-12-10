package com.mit3l.tuttiplan.donnees

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Tables de la base locale du téléphone.
 *
 * Ce sont des « lignes » à plat : la conversion vers le modèle de `core` (avec ses
 * vérifications) se fait dans [Mappeurs]. Les identifiants sont des UUID en texte, les
 * dates dans les formats de [com.mit3l.tuttiplan.core.stockage.CodecTexte].
 */
@Entity(tableName = "calendrier")
data class CalendrierEntite(
    @PrimaryKey val id: String,
    val proprietaireId: String,
    val fournisseur: String,
    val nom: String,
    val couleur: String,
    val fuseauParDefaut: String,
    val type: String,
    val idExterne: String?,
    /** Délais de relance en secondes, séparés par des virgules. */
    val relanceDelais: String,
    /** Date limite de réponse, en secondes avant l'événement. */
    val relanceDateLimite: Long?,
    val curseurSynchro: String?,
)

@Entity(
    tableName = "evenement",
    foreignKeys = [
        // Supprimer un calendrier supprime ses événements.
        ForeignKey(entity = CalendrierEntite::class, parentColumns = ["id"], childColumns = ["calendrierId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("calendrierId"), Index("uid"), Index("debutUtc"), Index("finUtc")],
)
data class EvenementEntite(
    @PrimaryKey val id: String,
    val calendrierId: String,
    val uid: String,
    val titre: String,
    /** Début tel que saisi (`2027-03-02T19:00:00[Europe/Paris]` ou `2027-03-02`). */
    val debut: String,
    val fin: String,
    /**
     * Début et fin en millisecondes UTC, pour chercher vite par période. Pour une journée
     * entière : minuit UTC (le fuseau de l'appareil peut changer, d'où une marge à la recherche).
     */
    val debutUtc: Long,
    val finUtc: Long,
    val description: String?,
    val lieu: String?,
    val statut: String,
    val rrule: String?,
    val exdates: String?,
    val rdates: String?,
    val recurrenceId: String?,
    val categorie: String?,
    /** Délais des rappels en secondes, séparés par des virgules. */
    val rappels: String,
    val origine: String,
    val version: Long,
    val supprime: Boolean,
    val modifieLe: Long,
    val modifiePar: String?,
)
