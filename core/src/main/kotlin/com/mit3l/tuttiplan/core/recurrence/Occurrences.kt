package com.mit3l.tuttiplan.core.recurrence

import com.mit3l.tuttiplan.core.modele.Duree
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import java.time.Instant
import java.time.ZoneId

/** Période affichée : de [debut] (inclus) à [fin] (exclue). */
data class Periode(val debut: Instant, val fin: Instant) {
    init {
        require(fin.isAfter(debut)) { "La fin de la période doit être après son début : $debut -> $fin" }
    }
}

/**
 * Une occurrence d'un événement, prête à afficher.
 *
 * @property evenement la série (ou l'événement simple), ou l'occurrence modifiée qui la remplace.
 * @property dateOrigine date de l'occurrence dans la série avant toute modification :
 *   c'est elle qui identifie l'occurrence (pour la modifier, la supprimer, y répondre).
 */
data class Occurrence(
    val evenement: Evenement,
    val debut: Moment,
    val fin: Moment,
    val dateOrigine: Moment,
)

/** Résultat d'un calcul d'occurrences. [tronque] = la limite de sécurité a été atteinte. */
data class ResultatOccurrences(val occurrences: List<Occurrence>, val tronque: Boolean)

/**
 * Calcul des occurrences à afficher sur une période (ARCHITECTURE §5.3).
 *
 * Les occurrences ne sont jamais stockées : elles sont calculées à la demande, donc une
 * série sans fin ne pose aucun problème.
 */
object Occurrences {

    /** Limite de sécurité par série : protège le serveur contre une règle absurde. */
    const val MAX_PAR_SERIE = 5_000

    /**
     * Occurrences de [evenements] qui touchent [periode], triées par date de début.
     *
     * [evenements] peut mélanger des événements simples, des séries et leurs occurrences
     * modifiées (même `uid` + `recurrenceId`). Une occurrence modifiée remplace celle de la
     * série, même si elle a été déplacée en dehors de la période d'origine.
     * Les événements marqués supprimés sont ignorés ; les annulés sont rendus (statut
     * `ANNULE`) : c'est l'affichage qui décide de les barrer ou de les cacher.
     *
     * @param fuseauAffichage fuseau de l'appareil : sert à placer les journées entières.
     */
    fun calculer(
        evenements: List<Evenement>,
        periode: Periode,
        fuseauAffichage: ZoneId,
        maxParSerie: Int = MAX_PAR_SERIE,
    ): ResultatOccurrences {
        val actifs = evenements.filterNot { it.supprime }
        val series = actifs.filter { it.estSerie }
        val uidsDeSeries = series.map { it.uid }.toSet()
        // Occurrences modifiées, rangées par série puis par date d'origine.
        val exceptions = actifs.filter { it.estException && it.uid in uidsDeSeries }
            .groupBy { it.uid }
            .mapValues { (_, liste) -> liste.associateBy { cle(it.recurrenceId!!) } }

        val resultat = mutableListOf<Occurrence>()
        var tronque = false

        for (e in actifs) {
            when {
                e.estSerie -> {
                    val (occurrences, limiteAtteinte) = developper(e, periode, fuseauAffichage, maxParSerie)
                    tronque = tronque || limiteAtteinte
                    val remplacees = exceptions[e.uid].orEmpty()
                    resultat += occurrences.filter { cle(it.dateOrigine) !in remplacees }
                }
                // Occurrence modifiée d'une série connue : ajoutée si elle touche la période.
                e.estException && e.uid in uidsDeSeries ->
                    occurrenceSimple(e, e.recurrenceId!!).takeIf { touche(it, periode, fuseauAffichage) }?.let { resultat += it }
                // Événement simple (ou occurrence isolée dont on n'a pas la série).
                else -> occurrenceSimple(e, e.recurrenceId ?: e.debut).takeIf { touche(it, periode, fuseauAffichage) }?.let { resultat += it }
            }
        }

        val ordre = compareBy<Occurrence> { it.debut.versInstant(fuseauAffichage) }
            .thenBy { it.fin.versInstant(fuseauAffichage) }
            .thenBy { it.evenement.titre }
        return ResultatOccurrences(resultat.sortedWith(ordre), tronque)
    }

    private fun occurrenceSimple(e: Evenement, origine: Moment) = Occurrence(e, e.debut, e.fin, origine)

    /** Occurrences d'une série qui touchent la période, avant remplacement par les exceptions. */
    private fun developper(serie: Evenement, periode: Periode, fuseau: ZoneId, max: Int): Pair<List<Occurrence>, Boolean> {
        val recurrence = serie.recurrence!!
        val duree = serie.duree
        val exclues = recurrence.exdates.map(::cle).toSet()

        // On commence le calcul plus tôt, de la durée de l'événement : une occurrence qui a
        // commencé avant la période mais n'est pas finie doit apparaître.
        val debutsRegle: List<Moment> = when (val d = serie.debut) {
            is Moment.Horaire -> {
                val dureeExacte = (duree as Duree.Exacte).duree
                ReglesIcal4j.dates(
                    recurrence.rrule,
                    graine = d.dateHeure,
                    debut = periode.debut.minus(dureeExacte).atZone(d.fuseau),
                    fin = periode.fin.atZone(d.fuseau),
                    max = max + 1,
                ).map { Moment.Horaire(it.withZoneSameInstant(d.fuseau).toLocalDateTime(), d.fuseau) }
            }
            is Moment.Jour -> {
                val jours = (duree as Duree.EnJours).jours
                ReglesIcal4j.dates(
                    recurrence.rrule,
                    graine = d.date,
                    // Marge d'un jour : la période est en instants, les dates dans le fuseau de l'appareil.
                    debut = periode.debut.atZone(fuseau).toLocalDate().minus(jours).minusDays(1),
                    fin = periode.fin.atZone(fuseau).toLocalDate().plusDays(1),
                    max = max + 1,
                ).map { Moment.Jour(it) }
            }
        }
        val limiteAtteinte = debutsRegle.size > max

        // Le début de la série est toujours une occurrence ; les dates ajoutées aussi.
        val debuts = (debutsRegle.take(max) + serie.debut + recurrence.rdates)
            .distinctBy(::cle)
            .filter { cle(it) !in exclues }

        val occurrences = debuts
            .map { Occurrence(serie, it, duree.finPour(it), dateOrigine = it) }
            .filter { touche(it, periode, fuseau) }
        return occurrences to limiteAtteinte
    }

    /** Vrai si l'occurrence touche la période (un événement de durée nulle compte s'il y commence). */
    private fun touche(o: Occurrence, periode: Periode, fuseau: ZoneId): Boolean {
        val debut = o.debut.versInstant(fuseau)
        val fin = o.fin.versInstant(fuseau)
        return if (fin == debut) {
            !debut.isBefore(periode.debut) && debut.isBefore(periode.fin)
        } else {
            debut.isBefore(periode.fin) && fin.isAfter(periode.debut)
        }
    }

    /**
     * Clé de comparaison d'une date d'occurrence : l'instant réel pour un horaire (une date
     * exclue peut être écrite en UTC alors que la série est à Paris), la date sinon.
     */
    private fun cle(m: Moment): Any = when (m) {
        is Moment.Horaire -> m.dateHeure.toInstant()
        is Moment.Jour -> m.date
    }
}
