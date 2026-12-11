package com.mit3l.tuttiplan

import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.DepotReglages
import java.time.Clock
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Tout ce dont les écrans ont besoin, créé à un seul endroit (injection de dépendances
 * « à la main », sans bibliothèque).
 *
 * Les tests en fabriquent un avec une base en mémoire et une horloge fixe.
 *
 * @property reglages réglages de ce téléphone (thème, agendas masqués…).
 * @property horloge heure actuelle (fixe dans les tests).
 * @property fuseau fuseau de l'appareil, relu à chaque fois : il change quand on voyage.
 * @property debutSemaine premier jour de la semaine selon la langue et le pays.
 * @property notificationsAutorisees l'app peut afficher des notifications (relu à chaque fois :
 *   l'utilisateur peut le changer dans les réglages d'Android).
 */
class Conteneur(
    val depot: DepotAgenda,
    val reglages: DepotReglages,
    val horloge: Clock = Clock.systemUTC(),
    val fuseau: () -> ZoneId = ZoneId::systemDefault,
    val debutSemaine: () -> DayOfWeek = { WeekFields.of(Locale.getDefault()).firstDayOfWeek },
    val notificationsAutorisees: () -> Boolean = { true },
)
