package com.mit3l.tuttiplan.core.ics

import com.mit3l.tuttiplan.core.modele.DonneeInvalide
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.OrigineEvenement
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import net.fortuna.ical4j.data.CalendarBuilder
import net.fortuna.ical4j.data.ParserException
import net.fortuna.ical4j.model.Parameter
import net.fortuna.ical4j.model.Property
import net.fortuna.ical4j.model.component.CalendarComponent
import net.fortuna.ical4j.model.component.VEvent
import net.fortuna.ical4j.model.parameter.TzId
import net.fortuna.ical4j.model.property.DateListProperty
import net.fortuna.ical4j.model.property.DateProperty
import net.fortuna.ical4j.model.property.Trigger
import java.io.IOException
import java.io.StringReader
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.Temporal
import java.time.temporal.TemporalAmount
import java.util.UUID

/** Lecture d'un fichier ICS (RFC 5545) vers le modèle de `core`. Seul endroit qui lit avec ical4j. */
internal class LectureIcs(
    private val calendrierId: UUID,
    private val fuseauParDefaut: ZoneId,
    private val titreParDefaut: String,
    private val nouvelId: () -> UUID,
) {
    private val avertissements = mutableListOf<Avertissement>()

    fun lire(texte: String): ResultatImport {
        if (texte.length > Ics.TAILLE_MAX) throw IcsIllisible("Fichier trop volumineux (${texte.length} caractères)")
        val calendrier = try {
            CalendarBuilder().build(StringReader(texte))
        } catch (e: ParserException) {
            throw IcsIllisible("Fichier iCalendar illisible (ligne ${e.lineNo}) : ${e.message}", e)
        } catch (e: IOException) {
            throw IcsIllisible("Fichier iCalendar illisible : ${e.message}", e)
        } catch (e: RuntimeException) {
            throw IcsIllisible("Fichier iCalendar illisible : ${e.message}", e)
        }

        val vevents = calendrier.getComponents<CalendarComponent>().filterIsInstance<VEvent>()
        if (vevents.size > Ics.EVENEMENTS_MAX) {
            avertissements += Avertissement(RaisonAvertissement.LIMITE_ATTEINTE, detail = "${vevents.size} événements, ${Ics.EVENEMENTS_MAX} importés")
        }
        val evenements = vevents.take(Ics.EVENEMENTS_MAX).mapNotNull(::convertir)
        return ResultatImport(evenements, avertissements.toList())
    }

    private fun convertir(v: VEvent): Evenement? {
        val uid = texte(v, "UID") ?: "${UUID.randomUUID()}@tuttiplan".also {
            avertissements += Avertissement(RaisonAvertissement.UID_CREE, it)
        }
        return try {
            val proprieteDebut = dateProp(v, "DTSTART")
                ?: return null.also { avertissements += Avertissement(RaisonAvertissement.SANS_DEBUT, uid) }
            val debut = moment(proprieteDebut, uid)
            val fin = fin(v, debut, uid)
            Evenement(
                id = nouvelId(),
                calendrierId = calendrierId,
                uid = uid,
                titre = tronquer(texte(v, "SUMMARY"), Evenement.TITRE_MAX, uid) ?: titreParDefaut,
                debut = debut,
                fin = fin,
                description = tronquer(texte(v, "DESCRIPTION"), Evenement.DESCRIPTION_MAX, uid),
                lieu = tronquer(texte(v, "LOCATION"), Evenement.LIEU_MAX, uid),
                statut = statut(texte(v, "STATUS")),
                recurrence = recurrence(v, debut, uid),
                recurrenceId = dateProp(v, "RECURRENCE-ID")?.let { aligner(moment(it, uid), debut) },
                categorie = CategoriesIcs.depuisIcs(v.getProperties<Property>("CATEGORIES").flatMap { decouper(it.value) }),
                rappels = rappels(v, uid),
                origine = OrigineEvenement.IMPORT,
                version = (texte(v, "SEQUENCE")?.toLongOrNull() ?: 0L).coerceAtLeast(0L) + 1,
                modifieLe = dateProp(v, "LAST-MODIFIED")?.let { instant(it.date) } ?: Instant.EPOCH,
            )
        } catch (e: DonneeInvalide) {
            avertissements += Avertissement(RaisonAvertissement.DONNEE_INVALIDE, uid, e.message)
            null
        } catch (e: RuntimeException) {
            // Valeur que ical4j n'a pas su interpréter : on ignore cet événement, pas tout le fichier.
            avertissements += Avertissement(RaisonAvertissement.DONNEE_INVALIDE, uid, e.message)
            null
        }
    }

    /** Fin : DTEND, sinon DTSTART + DURATION, sinon (norme) +1 jour ou durée nulle. */
    private fun fin(v: VEvent, debut: Moment, uid: String): Moment {
        dateProp(v, "DTEND")?.let { prop ->
            val fin = aligner(moment(prop, uid), debut)
            // Tolérance : journée entière avec une fin égale au début (fichiers de certains logiciels).
            if (debut is Moment.Jour && fin is Moment.Jour && !fin.date.isAfter(debut.date)) return Moment.Jour(debut.date.plusDays(1))
            return fin
        }
        val duree: TemporalAmount? = v.getProperty<net.fortuna.ical4j.model.property.Duration>("DURATION").orElse(null)?.duration
        return when (debut) {
            is Moment.Jour -> Moment.Jour(debut.date.plus(duree?.let { Period.ofDays(joursDe(it)) } ?: Period.ofDays(1)))
            is Moment.Horaire -> if (duree == null) debut else {
                val fin = debut.dateHeure.plus(duree).withZoneSameInstant(debut.fuseau)
                Moment.Horaire(fin.toLocalDateTime(), debut.fuseau)
            }
        }
    }

    private fun recurrence(v: VEvent, debut: Moment, uid: String): Recurrence? {
        val regles = v.getProperties<Property>("RRULE")
        if (regles.isEmpty()) return null
        if (regles.size > 1) avertissements += Avertissement(RaisonAvertissement.NON_PRIS_EN_CHARGE, uid, "plusieurs RRULE : seule la première est gardée")
        return Recurrence(
            rrule = regles.first().value,
            exdates = dates(v, "EXDATE", debut, uid),
            rdates = dates(v, "RDATE", debut, uid),
        )
    }

    /**
     * Rappels (blocs VALARM). Seuls les déclencheurs « X avant le début » (ou au début) sont
     * pris en charge ; les autres (date fixe, après le début, relatif à la fin) sont signalés.
     */
    private fun rappels(v: VEvent, uid: String): Set<Rappel> {
        fun ignore(raison: String): Rappel? {
            avertissements += Avertissement(RaisonAvertissement.NON_PRIS_EN_CHARGE, uid, "rappel $raison ignoré")
            return null
        }
        val rappels = v.alarms.mapNotNull { alarme ->
            val trigger = alarme.getProperty<Trigger>("TRIGGER").orElse(null) ?: return@mapNotNull ignore("sans déclencheur")
            try {
                val relatifFin = trigger.getParameter<Parameter>("RELATED").map { it.value }.orElse("").equals("END", ignoreCase = true)
                val decalage = when (val d = trigger.duration) {
                    is java.time.Duration -> d
                    is Period -> java.time.Duration.ofDays(d.toTotalMonths() * 30 + d.days)
                    else -> null
                }
                when {
                    trigger.isAbsolute -> ignore("à date fixe")
                    relatifFin -> ignore("relatif à la fin")
                    decalage == null -> ignore("illisible")
                    decalage > java.time.Duration.ZERO -> ignore("après le début")
                    decalage.negated() > Rappel.AVANT_MAX -> ignore("plus de 4 semaines avant")
                    else -> Rappel(decalage.negated().withNanos(0))
                }
            } catch (e: RuntimeException) {
                ignore("illisible (${e.message})")
            }
        }.toSortedSet()
        if (rappels.size > Rappel.MAX_PAR_EVENEMENT) {
            avertissements += Avertissement(RaisonAvertissement.NON_PRIS_EN_CHARGE, uid, "${rappels.size} rappels, ${Rappel.MAX_PAR_EVENEMENT} gardés")
        }
        return rappels.take(Rappel.MAX_PAR_EVENEMENT).toSet()
    }

    private fun dates(v: VEvent, nom: String, debut: Moment, uid: String): Set<Moment> =
        v.getProperties<Property>(nom).flatMap { p ->
            if (p.getParameter<Parameter>("VALUE").map { it.value }.orElse("").equals("PERIOD", ignoreCase = true) || p !is DateListProperty<*>) {
                avertissements += Avertissement(RaisonAvertissement.NON_PRIS_EN_CHARGE, uid, "$nom en période ignoré")
                emptyList()
            } else {
                val tzid = p.getParameter<TzId>("TZID").map { it.value }.orElse(null)
                p.dates.map { aligner(depuisTemporal(it, tzid, uid), debut) }
            }
        }.toSet()

    private fun moment(p: DateProperty<*>, uid: String): Moment =
        depuisTemporal(p.date, p.getParameter<TzId>("TZID").map { it.value }.orElse(null), uid)

    /**
     * Conversion d'une date lue par ical4j :
     * - date seule -> journée entière ;
     * - heure sans fuseau (« flottante ») -> fuseau par défaut ;
     * - heure UTC -> fuseau UTC ;
     * - heure avec TZID -> l'heure **telle qu'écrite** + le fuseau IANA correspondant ;
     *   si le TZID n'est pas un fuseau IANA connu, l'instant est converti dans le fuseau
     *   par défaut (même moment réel, signalé).
     */
    private fun depuisTemporal(t: Temporal, tzid: String?, uid: String): Moment = when (t) {
        is LocalDate -> Moment.Jour(t)
        is LocalDateTime -> Moment.Horaire(t, fuseauParDefaut)
        is Instant -> Moment.Horaire(LocalDateTime.ofInstant(t, ZoneOffset.UTC), UTC)
        is OffsetDateTime -> horaireAvecFuseau(t.toZonedDateTime(), tzid, uid)
        is ZonedDateTime -> horaireAvecFuseau(t, tzid, uid)
        else -> throw IllegalArgumentException("Type de date non pris en charge : ${t::class.simpleName}")
    }

    private fun horaireAvecFuseau(t: ZonedDateTime, tzid: String?, uid: String): Moment.Horaire {
        if (tzid == null) return Moment.Horaire(t.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime(), UTC)
        val iana = versIana(tzid)
        if (iana != null) return Moment.Horaire(t.toLocalDateTime(), iana)
        avertissements += Avertissement(RaisonAvertissement.FUSEAU_CONVERTI, uid, tzid)
        return Moment.Horaire(t.withZoneSameInstant(fuseauParDefaut).toLocalDateTime(), fuseauParDefaut)
    }

    /** Aligne une date sur le type du début (certains logiciels mélangent date et date-heure). */
    private fun aligner(m: Moment, debut: Moment): Moment = when {
        debut is Moment.Horaire && m is Moment.Jour -> Moment.Horaire(m.date.atTime(debut.heureLocale.toLocalTime()), debut.fuseau)
        debut is Moment.Jour && m is Moment.Horaire -> Moment.Jour(m.heureLocale.toLocalDate())
        else -> m
    }

    private fun tronquer(valeur: String?, max: Int, uid: String): String? {
        if (valeur == null || valeur.length <= max) return valeur
        avertissements += Avertissement(RaisonAvertissement.TEXTE_TRONQUE, uid)
        return valeur.take(max)
    }

    private fun texte(v: VEvent, nom: String): String? =
        v.getProperty<Property>(nom).map { it.value }.orElse(null)?.takeIf { it.isNotBlank() }

    private fun dateProp(v: VEvent, nom: String): DateProperty<*>? = v.getProperty<Property>(nom).orElse(null) as? DateProperty<*>

    private fun statut(valeur: String?) = when (valeur?.uppercase()) {
        "TENTATIVE" -> StatutEvenement.PROVISOIRE
        "CANCELLED" -> StatutEvenement.ANNULE
        else -> StatutEvenement.CONFIRME
    }

    private fun instant(t: Temporal): Instant? = when (t) {
        is Instant -> t
        is ZonedDateTime -> t.toInstant()
        is OffsetDateTime -> t.toInstant()
        is LocalDateTime -> t.toInstant(ZoneOffset.UTC)
        else -> null
    }

    private fun joursDe(d: TemporalAmount): Int = when (d) {
        is Period -> d.toTotalMonths().toInt() * 30 + d.days
        is java.time.Duration -> d.toDays().toInt()
        else -> 1
    }.coerceAtLeast(1)

    /** Valeurs d'une propriété à plusieurs éléments (« a,b,c »), virgules échappées comprises. */
    private fun decouper(valeur: String): List<String> = valeur.split(Regex("(?<!\\\\),")).map { it.replace("\\,", ",").trim() }.filter { it.isNotEmpty() }

    companion object {
        private val UTC: ZoneId = ZoneId.of("UTC")

        /**
         * Fuseau IANA correspondant à un TZID :
         * - nom IANA direct (`Europe/Paris`) ;
         * - préfixe ajouté par certains logiciels (`/mozilla.org/20050126_1/Europe/Paris`) ;
         * - nom Windows (`Romance Standard Time`), via [FuseauxWindows].
         *
         * Ne renvoie JAMAIS un identifiant interne d'ical4j (`ical4j~…`) : il n'existe que dans
         * la mémoire de cet appareil et casserait la synchronisation.
         */
        internal fun versIana(tzid: String): ZoneId? {
            val nom = tzid.trim().removeSurrounding("\"")
            fun valide(id: String?): ZoneId? =
                id?.takeIf { (it in ZoneId.getAvailableZoneIds() && !it.startsWith("ical4j")) || it == "UTC" }?.let(ZoneId::of)
            return valide(nom)
                ?: Regex("""[A-Za-z]+(?:/[A-Za-z0-9_+\-]+)+$""").find(nom)?.value?.let { suffixe ->
                    // Essaie « Europe/Paris », puis « America/Argentina/Buenos_Aires »…
                    val parties = suffixe.split("/")
                    (parties.indices).firstNotNullOfOrNull { i -> valide(parties.drop(i).joinToString("/")) }
                }
                ?: valide(FuseauxWindows.versIana(nom))
        }
    }
}
