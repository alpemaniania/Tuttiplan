package com.mit3l.tuttiplan.ui.commun

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mit3l.tuttiplan.donnees.DepotAgenda

/** Couleurs des agendas (`#RRGGBB`) et texte lisible par-dessus. */
object Couleurs {

    private val PAR_DEFAUT = depuisHex(DepotAgenda.COULEUR_PAR_DEFAUT)!!

    /** Couleur `#RRGGBB` ; couleur par défaut si absente ou mal écrite. */
    fun agenda(hex: String?): Color = hex?.let(::depuisHex) ?: PAR_DEFAUT

    private fun depuisHex(hex: String): Color? {
        if (!Regex("^#[0-9A-Fa-f]{6}$").matches(hex)) return null
        return Color(0xFF000000 or hex.substring(1).toLong(16))
    }

    /**
     * Texte noir ou blanc, celui qui contraste le plus avec [fond] (règles d'accessibilité WCAG :
     * le noir l'emporte dès que la luminance du fond dépasse environ 0,18).
     */
    fun texteSur(fond: Color): Color = if (fond.luminance() > 0.179f) Color.Black else Color.White
}
