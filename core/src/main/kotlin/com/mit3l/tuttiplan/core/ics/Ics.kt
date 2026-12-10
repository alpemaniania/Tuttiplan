package com.mit3l.tuttiplan.core.ics

import com.mit3l.tuttiplan.core.modele.Evenement
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** Raison pour laquelle un événement du fichier a été ignoré ou adapté (codes traduits par l'app). */
enum class RaisonAvertissement {
    /** VEVENT sans date de début : ignoré. */
    SANS_DEBUT,

    /** Donnée refusée par le modèle (règle de récurrence invalide, fin avant début…) : ignoré. */
    DONNEE_INVALIDE,

    /** Fuseau inconnu : l'heure a été convertie dans le fuseau par défaut (même instant). */
    FUSEAU_CONVERTI,

    /** Texte trop long : tronqué. */
    TEXTE_TRONQUE,

    /** Événement sans UID : un identifiant a été créé. */
    UID_CREE,

    /** Élément non pris en charge (plusieurs RRULE, RDATE en période…) : ignoré, le reste est importé. */
    NON_PRIS_EN_CHARGE,

    /** Trop d'événements dans le fichier : les suivants sont ignorés. */
    LIMITE_ATTEINTE,
}

/** Un problème rencontré pendant l'import, rattaché si possible à l'UID de l'événement. */
data class Avertissement(val raison: RaisonAvertissement, val uid: String? = null, val detail: String? = null)

/** Événements lus dans un fichier ICS, et ce qui a été ignoré ou adapté. */
data class ResultatImport(val evenements: List<Evenement>, val avertissements: List<Avertissement>)

/** Le fichier n'est pas un fichier iCalendar lisible (ou dépasse la taille autorisée). */
class IcsIllisible(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Lecture et écriture des fichiers iCalendar `.ics` (norme RFC 5545), le format d'échange
 * de tous les agendas (Google, Outlook, Apple…).
 */
object Ics {

    /** Taille maximale d'un fichier importé (protège l'appareil et le serveur). */
    const val TAILLE_MAX = 10 * 1024 * 1024

    /** Nombre maximal d'événements importés depuis un fichier. */
    const val EVENEMENTS_MAX = 50_000

    /**
     * Lit un fichier ICS.
     *
     * Les événements invalides sont ignorés (et signalés) sans bloquer le reste du fichier.
     *
     * @param calendrierId calendrier qui recevra les événements.
     * @param fuseauParDefaut fuseau des heures « flottantes » (sans fuseau) et des fuseaux inconnus.
     * @param titreParDefaut titre des événements sans titre (texte traduit fourni par l'app).
     * @param nouvelId identifiant de chaque événement créé.
     * @throws IcsIllisible si le fichier n'est pas un fichier iCalendar.
     */
    fun lire(
        texte: String,
        calendrierId: UUID,
        fuseauParDefaut: ZoneId,
        titreParDefaut: String,
        nouvelId: () -> UUID = UUID::randomUUID,
    ): ResultatImport = LectureIcs(calendrierId, fuseauParDefaut, titreParDefaut, nouvelId).lire(texte)

    /**
     * Écrit des événements au format ICS (fichier lisible par Google, Outlook, Apple…).
     *
     * @param nomCalendrier nom affiché par certains logiciels à l'import (X-WR-CALNAME).
     * @param horodatage date de création du fichier (DTSTAMP) pour les événements jamais modifiés.
     */
    fun ecrire(
        evenements: List<Evenement>,
        nomCalendrier: String? = null,
        horodatage: Instant = Instant.now(),
    ): String = EcritureIcs.ecrire(evenements, nomCalendrier, horodatage)
}
