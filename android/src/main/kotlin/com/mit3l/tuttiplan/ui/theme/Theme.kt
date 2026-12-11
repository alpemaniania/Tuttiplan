package com.mit3l.tuttiplan.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Thème de l'app.
 * - Clair ou sombre : comme le téléphone, ou choisi dans les réglages.
 * - Sur Android 12+, reprend les couleurs du fond d'écran (« Material You »), sauf si
 *   l'utilisateur l'a désactivé dans les réglages.
 * - Sinon, palettes Material 3 par défaut (les couleurs de la marque viendront plus tard).
 */
@Composable
fun TuttiplanTheme(
    sombre: Boolean = isSystemInDarkTheme(),
    couleursDynamiques: Boolean = true,
    contenu: @Composable () -> Unit,
) {
    val couleurs = when {
        couleursDynamiques && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val contexte = LocalContext.current
            if (sombre) dynamicDarkColorScheme(contexte) else dynamicLightColorScheme(contexte)
        }
        sombre -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = couleurs, content = contenu)
}
