package com.mit3l.tuttiplan.donnees

import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Fournisseur
import com.mit3l.tuttiplan.core.modele.OrigineEvenement
import com.mit3l.tuttiplan.core.modele.PolitiqueRelance
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import com.mit3l.tuttiplan.core.modele.TypeCalendrier
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/**
 * Conversion entre les lignes de la base et le modèle de `core`.
 *
 * Dans le sens base -> modèle, les vérifications du modèle s'appliquent : une ligne abîmée
 * lève une exception (le dépôt l'ignore et la signale, sans faire planter l'app).
 */
internal object Mappeurs {

    private val UTC: ZoneId = ZoneOffset.UTC

    fun versEntite(c: Calendrier) = CalendrierEntite(
        id = c.id.toString(),
        proprietaireId = c.proprietaireId.toString(),
        fournisseur = c.fournisseur.name,
        nom = c.nom,
        couleur = c.couleur,
        fuseauParDefaut = c.fuseauParDefaut.id,
        type = c.type.name,
        idExterne = c.idExterne,
        relanceDelais = c.politiqueRelance.delais.joinToString(",") { it.seconds.toString() },
        relanceDateLimite = c.politiqueRelance.dateLimiteAvant?.seconds,
        curseurSynchro = c.curseurSynchro,
    )

    fun versModele(e: CalendrierEntite) = Calendrier(
        id = UUID.fromString(e.id),
        proprietaireId = UUID.fromString(e.proprietaireId),
        fournisseur = Fournisseur.valueOf(e.fournisseur),
        nom = e.nom,
        couleur = e.couleur,
        fuseauParDefaut = ZoneId.of(e.fuseauParDefaut),
        type = TypeCalendrier.valueOf(e.type),
        idExterne = e.idExterne,
        politiqueRelance = PolitiqueRelance(
            delais = e.relanceDelais.split(',').filter { it.isNotBlank() }.map { Duration.ofSeconds(it.trim().toLong()) },
            dateLimiteAvant = e.relanceDateLimite?.let(Duration::ofSeconds),
        ),
        curseurSynchro = e.curseurSynchro,
    )

    fun versEntite(e: Evenement) = EvenementEntite(
        id = e.id.toString(),
        calendrierId = e.calendrierId.toString(),
        uid = e.uid,
        titre = e.titre,
        debut = CodecTexte.ecrire(e.debut),
        fin = CodecTexte.ecrire(e.fin),
        debutUtc = e.debut.versInstant(UTC).toEpochMilli(),
        finUtc = e.fin.versInstant(UTC).toEpochMilli(),
        description = e.description,
        lieu = e.lieu,
        statut = e.statut.name,
        rrule = e.recurrence?.rrule,
        exdates = e.recurrence?.let { CodecTexte.ecrireMoments(it.exdates) },
        rdates = e.recurrence?.let { CodecTexte.ecrireMoments(it.rdates) },
        recurrenceId = e.recurrenceId?.let(CodecTexte::ecrire),
        categorie = e.categorie?.name,
        rappels = CodecTexte.ecrireRappels(e.rappels),
        origine = e.origine.name,
        version = e.version,
        supprime = e.supprime,
        modifieLe = e.modifieLe.toEpochMilli(),
        modifiePar = e.modifiePar?.toString(),
    )

    fun versModele(e: EvenementEntite) = Evenement(
        id = UUID.fromString(e.id),
        calendrierId = UUID.fromString(e.calendrierId),
        uid = e.uid,
        titre = e.titre,
        debut = CodecTexte.lireMoment(e.debut),
        fin = CodecTexte.lireMoment(e.fin),
        description = e.description,
        lieu = e.lieu,
        statut = StatutEvenement.valueOf(e.statut),
        recurrence = e.rrule?.let { rrule ->
            Recurrence(
                rrule,
                exdates = e.exdates?.let(CodecTexte::lireMoments).orEmpty(),
                rdates = e.rdates?.let(CodecTexte::lireMoments).orEmpty(),
            )
        },
        recurrenceId = e.recurrenceId?.let(CodecTexte::lireMoment),
        categorie = e.categorie?.let(Categorie::valueOf),
        rappels = CodecTexte.lireRappels(e.rappels),
        origine = OrigineEvenement.valueOf(e.origine),
        version = e.version,
        supprime = e.supprime,
        modifieLe = Instant.ofEpochMilli(e.modifieLe),
        modifiePar = e.modifiePar?.let(UUID::fromString),
    )

    /** Marge de recherche autour d'une période : couvre les journées entières dans tous les fuseaux (±14 h). */
    val MARGE: Duration = Duration.ofDays(1)
}
