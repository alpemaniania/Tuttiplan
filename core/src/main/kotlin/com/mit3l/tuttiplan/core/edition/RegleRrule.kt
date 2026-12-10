package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.recurrence.Occurrences
import com.mit3l.tuttiplan.core.recurrence.ReglesIcal4j
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Retouches d'une règle de répétition (`FREQ=WEEKLY;BYDAY=TU;UNTIL=…`) quand on coupe ou
 * déplace une série. Rappel de la norme : UNTIL est **inclus** ; en UTC pour une série à
 * heure fixe, en date seule pour une série en journées entières.
 */
internal object RegleRrule {

    private val FORMAT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val FORMAT_DATE_HEURE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    fun valeur(rrule: String, cle: String): String? =
        parties(rrule).firstOrNull { it.first.equals(cle, ignoreCase = true) }?.second

    /** Remplace (ou retire si [nouvelle] est null) une partie de la règle. */
    fun avec(rrule: String, cle: String, nouvelle: String?): String {
        val autres = parties(rrule).filterNot { it.first.equals(cle, ignoreCase = true) }
        return (autres + listOfNotNull(nouvelle?.let { cle to it })).joinToString(";") { "${it.first}=${it.second}" }
    }

    /** Règle arrêtée juste avant l'occurrence [origine] (un éventuel COUNT devient un UNTIL). */
    fun finirAvant(rrule: String, origine: Moment): String {
        val until = when (origine) {
            is Moment.Jour -> origine.date.minusDays(1).format(FORMAT_DATE)
            is Moment.Horaire -> utc(origine.dateHeure.toInstant().minusSeconds(1))
        }
        return avec(avec(rrule, "COUNT", null), "UNTIL", until)
    }

    /** UNTIL déplacé comme les occurrences : sans cela, la dernière pourrait disparaître. */
    fun decalerFin(rrule: String, debutSerie: Moment, decalage: Decalage): String {
        val until = valeur(rrule, "UNTIL") ?: return rrule
        return avec(rrule, "UNTIL", ecrireUntil(decalage.appliquer(lireUntil(until, debutSerie))))
    }

    /**
     * Règle de la nouvelle série qui reprend à [origine] : UNTIL déplacé, ou COUNT réduit
     * du nombre d'occurrences déjà passées dans l'ancienne série.
     */
    fun pourLaSuite(rrule: String, debutSerie: Moment, origine: Moment, decalage: Decalage): String {
        val total = valeur(rrule, "COUNT")?.toIntOrNull() ?: return decalerFin(rrule, debutSerie, decalage)
        return avec(rrule, "COUNT", (total - occurrencesAvant(rrule, debutSerie, origine)).coerceAtLeast(1).toString())
    }

    /** Nombre d'occurrences de la règle avant [origine], début de la série compris. */
    private fun occurrencesAvant(rrule: String, debut: Moment, origine: Moment): Int = when (debut) {
        is Moment.Horaire -> {
            val limite = (origine as Moment.Horaire).dateHeure.toInstant()
            (ReglesIcal4j.dates(rrule, debut.dateHeure, debut.dateHeure, origine.dateHeure.withZoneSameInstant(debut.fuseau), Occurrences.MAX_PAR_SERIE)
                .map { it.toInstant() } + debut.dateHeure.toInstant())
                .filter { it.isBefore(limite) }.distinct().size
        }
        is Moment.Jour -> {
            val limite = (origine as Moment.Jour).date
            (ReglesIcal4j.dates(rrule, debut.date, debut.date, limite, Occurrences.MAX_PAR_SERIE) + debut.date)
                .filter { it.isBefore(limite) }.distinct().size
        }
    }

    /** Valeur d'UNTIL exprimée comme une date de la série (pour pouvoir la déplacer). */
    private fun lireUntil(valeur: String, debutSerie: Moment): Moment {
        val date = LocalDate.parse(valeur.take(8), FORMAT_DATE)
        return when (debutSerie) {
            is Moment.Jour -> Moment.Jour(date)
            is Moment.Horaire -> {
                val fuseau = debutSerie.fuseau
                when {
                    valeur.length == 8 -> Moment.Horaire(date.atTime(23, 59, 59), fuseau)
                    valeur.endsWith("Z", ignoreCase = true) -> {
                        val instant = LocalDateTime.parse(valeur.dropLast(1), FORMAT_DATE_HEURE).toInstant(ZoneOffset.UTC)
                        Moment.Horaire(LocalDateTime.ofInstant(instant, fuseau), fuseau)
                    }
                    else -> Moment.Horaire(LocalDateTime.parse(valeur, FORMAT_DATE_HEURE), fuseau)
                }
            }
        }
    }

    private fun ecrireUntil(m: Moment): String = when (m) {
        is Moment.Jour -> m.date.format(FORMAT_DATE)
        is Moment.Horaire -> utc(m.dateHeure.toInstant())
    }

    private fun utc(instant: java.time.Instant): String =
        LocalDateTime.ofInstant(instant, ZoneOffset.UTC).format(FORMAT_DATE_HEURE) + "Z"

    private fun parties(rrule: String): List<Pair<String, String>> =
        rrule.split(';').filter { it.isNotBlank() }.map { partie ->
            val i = partie.indexOf('=')
            if (i < 0) partie to "" else partie.substring(0, i) to partie.substring(i + 1)
        }
}
