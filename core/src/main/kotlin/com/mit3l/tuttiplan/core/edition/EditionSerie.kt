package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import java.time.Instant
import java.util.UUID

/** Ce que touche une modification ou une suppression dans une série. */
enum class Portee { CETTE_OCCURRENCE, CETTE_ET_LES_SUIVANTES, TOUTE_LA_SERIE }

/**
 * Modification et suppression d'une occurrence de série (« cette occurrence / celle-ci et
 * les suivantes / toute la série »), selon la norme iCalendar (ARCHITECTURE §5.3).
 *
 * Les fonctions ne modifient rien : elles renvoient les événements à enregistrer (créés,
 * modifiés ou marqués supprimés), chacun avec sa version augmentée.
 *
 * Règles retenues :
 * - l'occurrence affichée reçoit exactement ce que l'utilisateur a saisi ;
 * - les autres occurrences concernées ne reçoivent que les **champs changés** (titre, lieu,
 *   rappels…) : une occurrence déplacée auparavant garde son horaire ;
 * - un changement d'horaire est reporté sur toute la portée (même écart en heure locale) ;
 * - si la **règle de répétition** change, les occurrences modifiées ou supprimées de la
 *   portée sont oubliées (elles ne correspondent plus à rien) ;
 * - sans répétition, seul l'événement en cours de modification reste.
 */
object EditionSerie {

    /**
     * @param serie la série (événement avec règle de répétition).
     * @param exceptions ses occurrences modifiées (même uid) ; les autres événements sont ignorés.
     * @param occurrence l'occurrence que l'utilisateur modifie, telle qu'affichée.
     * @param modifie cette occurrence après saisie : début, fin, champs, et règle de
     *   répétition du formulaire (`recurrence`, null = ne plus répéter).
     */
    fun modifier(
        serie: Evenement,
        exceptions: List<Evenement>,
        occurrence: Occurrence,
        modifie: Evenement,
        portee: Portee,
        maintenant: Instant,
        nouvelId: () -> UUID = UUID::randomUUID,
        nouvelUid: () -> String = { "${UUID.randomUUID()}@tuttiplan" },
    ): List<Evenement> {
        val e = Edition(serie, exceptions, occurrence, maintenant)
        return when (portee) {
            Portee.CETTE_OCCURRENCE -> e.modifierOccurrence(modifie, nouvelId)
            Portee.TOUTE_LA_SERIE -> e.modifierSerie(modifie)
            Portee.CETTE_ET_LES_SUIVANTES ->
                if (e.estPremiere) e.modifierSerie(modifie) else e.modifierSuivantes(modifie, nouvelId, nouvelUid)
        }
    }

    /** Suppression d'une occurrence, des suivantes ou de toute la série. */
    fun supprimer(
        serie: Evenement,
        exceptions: List<Evenement>,
        occurrence: Occurrence,
        portee: Portee,
        maintenant: Instant,
    ): List<Evenement> {
        val e = Edition(serie, exceptions, occurrence, maintenant)
        return when (portee) {
            Portee.CETTE_OCCURRENCE -> e.supprimerOccurrence()
            Portee.TOUTE_LA_SERIE -> e.supprimerSerie()
            Portee.CETTE_ET_LES_SUIVANTES -> if (e.estPremiere) e.supprimerSerie() else e.supprimerSuivantes()
        }
    }
}

private class Edition(
    private val serie: Evenement,
    exceptions: List<Evenement>,
    occurrence: Occurrence,
    private val maintenant: Instant,
) {
    init {
        require(serie.estSerie && !serie.supprime) { "Pas une série active : ${serie.uid}" }
        require(occurrence.evenement.uid == serie.uid) { "L'occurrence n'appartient pas à la série ${serie.uid}" }
    }

    private val regle: Recurrence = serie.recurrence!!
    private val exceptions = exceptions.filter { it.uid == serie.uid && it.estException && !it.supprime }
    private val origine: Moment = occurrence.dateOrigine
    private val fuseauSerie = (serie.debut as? Moment.Horaire)?.fuseau

    /** L'occurrence telle qu'elle était affichée avant la saisie. */
    private val avant: Evenement = occurrence.evenement.copy(debut = occurrence.debut, fin = occurrence.fin)

    /** L'occurrence modifiée déjà enregistrée pour cette date, s'il y en a une. */
    private val exceptionEditee: Evenement? = this.exceptions.firstOrNull { memeDate(it.recurrenceId!!, origine) }

    val estPremiere: Boolean = memeDate(origine, serie.debut)

    // --- Modifier ---

    fun modifierOccurrence(modifie: Evenement, nouvelId: () -> UUID): List<Evenement> {
        val base = exceptionEditee
        val exception = modifie.copy(
            id = base?.id ?: nouvelId(),
            calendrierId = serie.calendrierId,
            uid = serie.uid,
            recurrence = null,
            recurrenceId = base?.recurrenceId ?: origine,
            origine = base?.origine ?: serie.origine,
            version = base?.version ?: 0,
            supprime = false,
        )
        return listOf(toucher(exception))
    }

    fun modifierSerie(modifie: Evenement): List<Evenement> {
        val decalage = Decalage(avant.debut, modifie.debut, fuseauSerie)
        val nouvelleRegle = modifie.recurrence
            ?: return listOf(toucher(sansRepetition(serie, modifie))) + exceptions.map(::supprime)

        val garder = garderExceptions(modifie)
        val recurrence = if (memeRegle(nouvelleRegle)) {
            Recurrence(
                RegleRrule.decalerFin(regle.rrule, serie.debut, decalage),
                exdates = regle.exdates.map(decalage::appliquer).toSet(),
                rdates = regle.rdates.map(decalage::appliquer).toSet(),
            )
        } else {
            Recurrence(nouvelleRegle.rrule)
        }
        val debut = decalage.appliquer(serie.debut)
        val nouvelleSerie = champsChanges(serie, modifie).copy(debut = debut, fin = duree(modifie).finPour(debut), recurrence = recurrence)
        return listOf(toucher(nouvelleSerie)) + exceptions.map { if (garder) deplacer(it, modifie, decalage, serie.uid) else supprime(it) }
    }

    fun modifierSuivantes(modifie: Evenement, nouvelId: () -> UUID, nouvelUid: () -> String): List<Evenement> {
        val decalage = Decalage(avant.debut, modifie.debut, fuseauSerie)
        val suivantes = exceptions.filter { pasAvant(it.recurrenceId!!, origine) }
        val nouvelleRegle = modifie.recurrence
        val uid = nouvelUid()

        val suite = if (nouvelleRegle == null) {
            sansRepetition(serie, modifie)
        } else {
            val recurrence = if (memeRegle(nouvelleRegle)) {
                Recurrence(
                    RegleRrule.pourLaSuite(regle.rrule, serie.debut, origine, decalage),
                    exdates = regle.exdates.filter { pasAvant(it, origine) }.map(decalage::appliquer).toSet(),
                    rdates = regle.rdates.filter { pasAvant(it, origine) }.map(decalage::appliquer).toSet(),
                )
            } else {
                Recurrence(nouvelleRegle.rrule)
            }
            val debut = decalage.appliquer(origine)
            champsChanges(serie, modifie).copy(debut = debut, fin = duree(modifie).finPour(debut), recurrence = recurrence)
        }.copy(id = nouvelId(), uid = uid, version = 1, modifieLe = maintenant, supprime = false)

        val garder = nouvelleRegle != null && garderExceptions(modifie)
        return listOf(tronquer(), suite) + suivantes.map { if (garder) deplacer(it, modifie, decalage, uid) else supprime(it) }
    }

    // --- Supprimer ---

    fun supprimerOccurrence(): List<Evenement> =
        listOf(toucher(serie.copy(recurrence = regle.copy(exdates = regle.exdates + origine)))) + listOfNotNull(exceptionEditee?.let(::supprime))

    fun supprimerSuivantes(): List<Evenement> =
        listOf(tronquer()) + exceptions.filter { pasAvant(it.recurrenceId!!, origine) }.map(::supprime)

    fun supprimerSerie(): List<Evenement> = listOf(supprime(serie)) + exceptions.map(::supprime)

    // --- Outils ---

    /** La série d'origine arrêtée juste avant l'occurrence, sans les dates qui suivent. */
    private fun tronquer(): Evenement = toucher(
        serie.copy(
            recurrence = Recurrence(
                RegleRrule.finirAvant(regle.rrule, origine),
                exdates = regle.exdates.filterNot { pasAvant(it, origine) }.toSet(),
                rdates = regle.rdates.filterNot { pasAvant(it, origine) }.toSet(),
            ),
        ),
    )

    /** Événement simple : l'occurrence modifiée, sans répétition. */
    private fun sansRepetition(base: Evenement, modifie: Evenement): Evenement =
        champsChanges(base, modifie).copy(debut = modifie.debut, fin = modifie.fin, recurrence = null)

    /** Occurrence modifiée déplacée avec la série : nouvelle date d'origine, champs changés. */
    private fun deplacer(exception: Evenement, modifie: Evenement, decalage: Decalage, uid: String): Evenement {
        val editee = exception.id == exceptionEditee?.id
        return toucher(
            champsChanges(exception, modifie).copy(
                uid = uid,
                recurrenceId = decalage.appliquer(exception.recurrenceId!!),
                debut = if (editee) modifie.debut else exception.debut,
                fin = if (editee) modifie.fin else exception.fin,
            ),
        )
    }

    /** Les occurrences modifiées suivent si la règle et le type (journée entière ou non) restent. */
    private fun garderExceptions(modifie: Evenement): Boolean =
        modifie.recurrence?.let(::memeRegle) == true && avant.debut::class == modifie.debut::class

    private fun memeRegle(r: Recurrence) = r.rrule == regle.rrule

    /** Durée de la série : celle saisie si elle a changé, sinon celle d'origine. */
    private fun duree(modifie: Evenement) =
        if (avant.debut::class != modifie.debut::class || modifie.duree != avant.duree) modifie.duree else serie.duree

    /** [cible] avec les seuls champs que l'utilisateur a changés. */
    private fun champsChanges(cible: Evenement, modifie: Evenement): Evenement = cible.copy(
        calendrierId = if (modifie.calendrierId != avant.calendrierId) modifie.calendrierId else cible.calendrierId,
        titre = if (modifie.titre != avant.titre) modifie.titre else cible.titre,
        description = if (modifie.description != avant.description) modifie.description else cible.description,
        lieu = if (modifie.lieu != avant.lieu) modifie.lieu else cible.lieu,
        statut = if (modifie.statut != avant.statut) modifie.statut else cible.statut,
        categorie = if (modifie.categorie != avant.categorie) modifie.categorie else cible.categorie,
        rappels = if (modifie.rappels != avant.rappels) modifie.rappels else cible.rappels,
    )

    private fun toucher(e: Evenement) = e.copy(version = e.version + 1, modifieLe = maintenant)

    private fun supprime(e: Evenement) = toucher(e.copy(supprime = true))

    private companion object {
        /** Même date d'occurrence : même instant pour un horaire (fuseaux différents possibles), même jour sinon. */
        fun memeDate(a: Moment, b: Moment): Boolean = comparer(a, b) == 0

        fun pasAvant(m: Moment, reference: Moment): Boolean = comparer(m, reference) >= 0

        fun comparer(a: Moment, b: Moment): Int = when {
            a is Moment.Horaire && b is Moment.Horaire -> a.dateHeure.toInstant().compareTo(b.dateHeure.toInstant())
            a is Moment.Jour && b is Moment.Jour -> a.date.compareTo(b.date)
            else -> a.compareTo(b)
        }
    }
}
