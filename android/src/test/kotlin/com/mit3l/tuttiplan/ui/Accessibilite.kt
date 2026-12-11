package com.mit3l.tuttiplan.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.isRoot

/**
 * Vérifications d'accessibilité sur l'arbre que lit TalkBack (les outils de Google ne
 * fonctionnent pas dans Robolectric : ils ne voient rien).
 *
 * Pour chaque élément qu'on peut toucher (bouton, case, interrupteur, champ…) :
 * - il a un nom lu par TalkBack (texte ou description) ;
 * - sa zone tactile mesure au moins 48 × 48 dp (règle Android et WCAG 2.5.5).
 *
 * Zone tactile = celle que mesurent les outils de Google : Compose l'élargit lui-même autour des
 * petits éléments (un bouton-icône de 40 dp se touche sur 48 dp). Le contrôle de taille attrape
 * donc surtout un élément qui échapperait à cet élargissement.
 */
fun SemanticsNodeInteractionsProvider.problemesAccessibilite(densite: Float): List<String> {
    val problemes = mutableListOf<String>()
    val minimum = 48f * densite - 0.5f
    fun visiter(n: SemanticsNode) {
        val c = n.config
        val actionnable = SemanticsActions.OnClick in c || SemanticsProperties.ToggleableState in c || SemanticsActions.SetText in c
        val desactive = SemanticsProperties.Disabled in c
        if (actionnable && !desactive) {
            val nom = listOfNotNull(
                c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
                c.getOrNull(SemanticsProperties.Text)?.joinToString(" "),
                c.getOrNull(SemanticsProperties.EditableText)?.text,
            ).joinToString(" ").trim()
            // Élément caché en tout ou partie (à faire défiler) : vérifié quand il est visible en entier.
            val visible = n.boundsInRoot
            if (visible.width < n.size.width - 1f || visible.height < n.size.height - 1f) {
                n.children.forEach(::visiter)
                return
            }
            val decrit = nom.ifEmpty { "(${c.getOrNull(SemanticsProperties.Role) ?: "élément"} #${n.id})" }
            if (nom.isEmpty()) problemes += "$decrit : aucun nom pour TalkBack"
            val zone = n.touchBoundsInRoot
            if (zone.width < minimum || zone.height < minimum) {
                problemes += "$decrit : zone tactile de ${(zone.width / densite).toInt()} × ${(zone.height / densite).toInt()} dp, trop petite"
            }
        }
        n.children.forEach(::visiter)
    }
    onAllNodes(isRoot()).fetchSemanticsNodes().forEach(::visiter)
    return problemes
}
