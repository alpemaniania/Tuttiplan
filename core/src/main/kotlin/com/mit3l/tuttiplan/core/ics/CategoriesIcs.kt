package com.mit3l.tuttiplan.core.ics

import com.mit3l.tuttiplan.core.modele.Categorie
import java.text.Normalizer

/**
 * Correspondance entre nos catégories et la propriété CATEGORIES des fichiers ICS.
 * On écrit des mots anglais (les plus répandus) et on lit aussi le français.
 */
internal object CategoriesIcs {

    private val ecriture = mapOf(
        Categorie.PERSO to "PERSONAL",
        Categorie.TRAVAIL to "WORK",
        Categorie.FAMILLE to "FAMILY",
        Categorie.SPORT to "SPORT",
        Categorie.MUSIQUE to "MUSIC",
        Categorie.SANTE to "HEALTH",
        Categorie.AUTRE to "OTHER",
    )

    private val lecture: Map<String, Categorie> = buildMap {
        ecriture.forEach { (categorie, mot) -> put(mot, categorie); put(categorie.name, categorie) }
        put("BUSINESS", Categorie.TRAVAIL)
        put("PERSONNEL", Categorie.PERSO)
        put("MEDICAL", Categorie.SANTE)
    }

    fun versIcs(categorie: Categorie): String = ecriture.getValue(categorie)

    /** Première catégorie reconnue parmi [mots] (ex. « Travail », « work »), sinon null. */
    fun depuisIcs(mots: List<String>): Categorie? = mots.firstNotNullOfOrNull { lecture[normaliser(it)] }

    private fun normaliser(mot: String): String =
        Normalizer.normalize(mot.trim(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").uppercase()
}
