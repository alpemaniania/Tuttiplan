package com.mit3l.tuttiplan.core.modele

import java.time.Duration
import java.time.ZoneId
import java.util.UUID

/** Où sont les événements d'un calendrier et qui les synchronise (ARCHITECTURE §4). */
enum class Fournisseur { TUTTIPLAN, ANDROID_SYSTEME, GOOGLE_WEB, ICS_IMPORT, ICS_ABONNEMENT, OUTLOOK, CALDAV }

enum class TypeCalendrier { PERSO, PARTAGE }

/**
 * Relances envoyées aux membres d'un planning partagé avant un événement
 * (ARCHITECTURE §5.5). Par défaut : 7 jours et 1 jour avant.
 *
 * @property delais délais avant l'événement ; liste vide = aucune relance.
 * @property dateLimiteAvant date limite de réponse, exprimée avant l'événement (null = aucune).
 */
data class PolitiqueRelance(
    val delais: List<Duration> = listOf(Duration.ofDays(7), Duration.ofDays(1)),
    val dateLimiteAvant: Duration? = null,
) {
    init {
        verifier(delais.none { it.isNegative } && dateLimiteAvant?.isNegative != true, ErreurValidation.DELAI_RELANCE_NEGATIF)
    }

    companion object {
        val AUCUNE = PolitiqueRelance(delais = emptyList())
    }
}

/** Un calendrier (ARCHITECTURE §5.2). */
data class Calendrier(
    val id: UUID,
    val proprietaireId: UUID,
    val fournisseur: Fournisseur,
    val nom: String,
    /** Couleur au format `#RRGGBB`. */
    val couleur: String,
    val fuseauParDefaut: ZoneId,
    val type: TypeCalendrier = TypeCalendrier.PERSO,
    /** Identifiant chez le fournisseur (ex. id de l'agenda Android), null pour Tuttiplan. */
    val idExterne: String? = null,
    val politiqueRelance: PolitiqueRelance = PolitiqueRelance(),
    /** Position de la dernière synchronisation, propre à chaque fournisseur. */
    val curseurSynchro: String? = null,
) {
    init {
        verifier(nom.isNotBlank(), ErreurValidation.NOM_CALENDRIER_VIDE)
        verifier(COULEUR.matches(couleur), ErreurValidation.COULEUR_INVALIDE) { couleur }
    }

    private companion object {
        val COULEUR = Regex("^#[0-9A-Fa-f]{6}$")
    }
}
