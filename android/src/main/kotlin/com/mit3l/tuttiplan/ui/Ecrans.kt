package com.mit3l.tuttiplan.ui

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/*
 * Les écrans de l'app. Ils sont sérialisables : si Android arrête l'app en arrière-plan,
 * la pile d'écrans (et donc l'endroit où était l'utilisateur) est restaurée au retour.
 * Les dates sont passées en texte (format de CodecTexte).
 */

/** Écran d'accueil : l'agenda (semaine par défaut). */
@Serializable
data object EcranAgenda : NavKey

/** Détail d'une occurrence. [dateOrigine] identifie l'occurrence dans une série. */
@Serializable
data class EcranEvenement(val id: String, val debut: String, val fin: String, val dateOrigine: String) : NavKey

/** Création d'un événement, proposé à la date [date] (`2027-03-10`) et, si choisie dans la grille, à l'[heure] (`14:00`). */
@Serializable
data class EcranNouvelEvenement(val date: String, val heure: String? = null) : NavKey

/** Modification de l'occurrence affichée par [EcranEvenement] (mêmes informations). */
@Serializable
data class EcranModifierEvenement(val id: String, val debut: String, val fin: String, val dateOrigine: String) : NavKey

@Serializable
data object EcranAgendas : NavKey

@Serializable
data object EcranReglages : NavKey
