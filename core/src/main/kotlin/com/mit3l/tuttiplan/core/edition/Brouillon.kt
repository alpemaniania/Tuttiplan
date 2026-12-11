package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Contenu du formulaire d'événement, champ par champ, tel que l'utilisateur le voit.
 *
 * - Dates et heures sont celles du **fuseau de l'événement** ([fuseau]).
 * - Journée entière : [dateFin] est le dernier jour **inclus** (« du 12 au 14 mars »), alors que
 *   le modèle stocke la fin exclue (15 mars). Les heures restent gardées : décocher « journée
 *   entière » les retrouve.
 * - [repetitionInitiale] et [recurrenceInitiale] retiennent la répétition d'origine : tant que
 *   l'utilisateur n'y touche pas, la règle d'origine est gardée à l'identique.
 */
data class Brouillon(
    val titre: String = "",
    val journeeEntiere: Boolean = false,
    val dateDebut: LocalDate,
    val heureDebut: LocalTime,
    val dateFin: LocalDate,
    val heureFin: LocalTime,
    val fuseau: ZoneId,
    val lieu: String = "",
    val description: String = "",
    val calendrierId: UUID,
    val categorie: Categorie? = null,
    val repetition: Repetition = Repetition.Aucune,
    val rappels: Set<Rappel> = emptySet(),
    val repetitionInitiale: Repetition = Repetition.Aucune,
    val recurrenceInitiale: Recurrence? = null,
) {
    val debut: Moment
        get() = if (journeeEntiere) Moment.Jour(dateDebut) else Moment.Horaire(LocalDateTime.of(dateDebut, heureDebut), fuseau)

    /** Fin au sens du modèle (exclue pour une journée entière). */
    val fin: Moment
        get() = if (journeeEntiere) Moment.Jour(dateFin.plusDays(1)) else Moment.Horaire(LocalDateTime.of(dateFin, heureFin), fuseau)

    /** La répétition a été changée par l'utilisateur. */
    val repetitionChangee: Boolean get() = repetition != repetitionInitiale

    /** Nouveau début ; la fin suit pour garder la même durée (comme dans les autres agendas). */
    fun avecDebut(date: LocalDate, heure: LocalTime = heureDebut): Brouillon {
        val duree = Duration.between(LocalDateTime.of(dateDebut, heureDebut), LocalDateTime.of(dateFin, heureFin)).coerceAtLeast(Duration.ZERO)
        val nouvelleFin = LocalDateTime.of(date, heure).plus(duree)
        // Répétition chaque semaine « le jour du début » : elle suit le nouveau jour.
        val r = repetition
        val repetitionSuivie = if (r is Repetition.Reguliere && r.frequence == Frequence.HEBDOMADAIRE && r.jours == setOf(dateDebut.dayOfWeek)) {
            r.copy(jours = setOf(date.dayOfWeek))
        } else {
            r
        }
        return copy(dateDebut = date, heureDebut = heure, dateFin = nouvelleFin.toLocalDate(), heureFin = nouvelleFin.toLocalTime(), repetition = repetitionSuivie)
    }

    fun avecFin(date: LocalDate, heure: LocalTime = heureFin): Brouillon = copy(dateFin = date, heureFin = heure)

    /** Journée entière ou non ; le rappel par défaut suit s'il n'a pas été changé. */
    fun avecJourneeEntiere(oui: Boolean): Brouillon {
        if (oui == journeeEntiere) return this
        val rappelsSuivis = if (rappels == setOf(Rappel.parDefaut(journeeEntiere))) setOf(Rappel.parDefaut(oui)) else rappels
        return copy(journeeEntiere = oui, rappels = rappelsSuivis)
    }

    /** Ce qui empêche d'enregistrer (vide si tout va bien). */
    fun erreurs(): Set<ErreurValidation> = buildSet {
        if (titre.isBlank()) add(ErreurValidation.TITRE_VIDE)
        if (titre.trim().length > Evenement.TITRE_MAX) add(ErreurValidation.TITRE_TROP_LONG)
        if (lieu.trim().length > Evenement.LIEU_MAX) add(ErreurValidation.LIEU_TROP_LONG)
        if (description.trim().length > Evenement.DESCRIPTION_MAX) add(ErreurValidation.DESCRIPTION_TROP_LONGUE)
        if (rappels.size > Rappel.MAX_PAR_EVENEMENT) add(ErreurValidation.TROP_DE_RAPPELS)
        val finAvantDebut = if (journeeEntiere) {
            dateFin.isBefore(dateDebut)
        } else {
            // Comparaison des instants : 2 h 30 -> 2 h 15 le jour du passage à l'heure d'hiver peut être valable.
            ZonedDateTime.of(dateFin, heureFin, fuseau).isBefore(ZonedDateTime.of(dateDebut, heureDebut, fuseau))
        }
        if (finAvantDebut) add(ErreurValidation.FIN_AVANT_DEBUT)
        val r = repetition
        if (r is Repetition.Reguliere) {
            if (r.frequence == Frequence.HEBDOMADAIRE && r.jours.isEmpty()) add(ErreurValidation.AUCUN_JOUR_DE_REPETITION)
            val fin = r.fin
            if (fin is FinRepetition.Le && fin.date.isBefore(dateDebut)) add(ErreurValidation.FIN_REPETITION_AVANT_DEBUT)
        }
    }

    /** Règle de répétition à enregistrer : celle d'origine si l'utilisateur n'y a pas touché. */
    fun recurrence(): Recurrence? = when (val r = repetition) {
        Repetition.Aucune -> null
        else -> if (!repetitionChangee && recurrenceInitiale != null) {
            recurrenceInitiale
        } else {
            when (r) {
                is Repetition.Personnalisee -> Recurrence(r.rrule)
                is Repetition.Reguliere -> Recurrence(Repetitions.versRrule(r, debut))
                Repetition.Aucune -> null
            }
        }
    }

    /** [base] avec les champs du formulaire (titre, dates, lieu…). Le brouillon doit être sans [erreurs]. */
    fun appliquerA(base: Evenement): Evenement = base.copy(
        calendrierId = calendrierId,
        titre = titre.trim(),
        debut = debut,
        fin = fin,
        lieu = lieu.trim().ifEmpty { null },
        description = description.trim().ifEmpty { null },
        categorie = categorie,
        rappels = rappels,
    )

    companion object {
        /** Durée proposée pour un nouvel événement. */
        val DUREE_PAR_DEFAUT: Duration = Duration.ofHours(1)

        /** Heure proposée un autre jour qu'aujourd'hui. */
        val HEURE_PAR_DEFAUT: LocalTime = LocalTime.of(9, 0)

        /**
         * Nouvel événement le [date] : à l'[heure] touchée dans la grille, sinon à l'heure pleine
         * qui suit si c'est aujourd'hui, sinon à 9 h. Une heure, rappel 30 min avant.
         */
        fun nouveau(date: LocalDate, heure: LocalTime?, calendrierId: UUID, maintenant: ZonedDateTime): Brouillon {
            val debut = heure ?: if (date == maintenant.toLocalDate()) {
                LocalTime.of(minOf(maintenant.hour + 1, 23), 0)
            } else {
                HEURE_PAR_DEFAUT
            }
            val fin = LocalDateTime.of(date, debut).plus(DUREE_PAR_DEFAUT)
            return Brouillon(
                dateDebut = date,
                heureDebut = debut,
                dateFin = fin.toLocalDate(),
                heureFin = fin.toLocalTime(),
                fuseau = maintenant.zone,
                calendrierId = calendrierId,
                rappels = setOf(Rappel.PAR_DEFAUT_HORAIRE),
            )
        }

        /**
         * Formulaire d'une occurrence existante. [serie] : la série à laquelle elle appartient
         * (pour afficher sa répétition), null pour un événement simple.
         * [fuseauParDefaut] sert aux journées entières, qui n'ont pas de fuseau.
         */
        fun depuis(occurrence: Occurrence, serie: Evenement?, fuseauParDefaut: ZoneId): Brouillon {
            val e = occurrence.evenement
            val (dateDebut, heureDebut, dateFin, heureFin, fuseau) = when (val d = occurrence.debut) {
                is Moment.Jour -> {
                    val finExclue = (occurrence.fin as Moment.Jour).date
                    Champs(d.date, HEURE_PAR_DEFAUT, finExclue.minusDays(1).coerceAtLeast(d.date), HEURE_PAR_DEFAUT.plus(DUREE_PAR_DEFAUT), fuseauParDefaut)
                }
                is Moment.Horaire -> {
                    // La fin est montrée dans le fuseau du début.
                    val f = (occurrence.fin as Moment.Horaire).dateHeure.withZoneSameInstant(d.fuseau).toLocalDateTime()
                    Champs(d.heureLocale.toLocalDate(), d.heureLocale.toLocalTime(), f.toLocalDate(), f.toLocalTime(), d.fuseau)
                }
            }
            val source = serie ?: e
            val repetition = Repetitions.depuis(source.recurrence, source.debut)
            return Brouillon(
                titre = e.titre,
                journeeEntiere = occurrence.debut is Moment.Jour,
                dateDebut = dateDebut,
                heureDebut = heureDebut,
                dateFin = dateFin,
                heureFin = heureFin,
                fuseau = fuseau,
                lieu = e.lieu.orEmpty(),
                description = e.description.orEmpty(),
                calendrierId = e.calendrierId,
                categorie = e.categorie,
                repetition = repetition,
                rappels = e.rappels,
                repetitionInitiale = repetition,
                recurrenceInitiale = source.recurrence,
            )
        }

        private data class Champs(val dateDebut: LocalDate, val heureDebut: LocalTime, val dateFin: LocalDate, val heureFin: LocalTime, val fuseau: ZoneId)

        private fun LocalDate.coerceAtLeast(min: LocalDate) = if (isBefore(min)) min else this
    }
}
