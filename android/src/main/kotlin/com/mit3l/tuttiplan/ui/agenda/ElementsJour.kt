package com.mit3l.tuttiplan.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.LocalDate

/*
 * Éléments communs aux grilles (mois, semaine, jour).
 */

/** Ce que TalkBack lit pour un jour : « Aujourd'hui, mercredi 10 mars : Dentiste, Répétition ». */
@Composable
fun descriptionJour(jour: LocalDate, occurrences: List<Occurrence>, estAujourdhui: Boolean, libelles: Libelles): String {
    val nomJour = libelles.jour(jour).let { if (estAujourdhui) stringResource(R.string.aujourdhui_prefixe, it) else it }
    val contenu = if (occurrences.isEmpty()) stringResource(R.string.aucun_evenement) else occurrences.joinToString(", ") { it.evenement.titre }
    return stringResource(R.string.jour_et_evenements, nomJour, contenu)
}

/** Ce que TalkBack lit pour un événement : « Dentiste, 09:00 – 09:30, Auxerre ». */
fun descriptionEvenement(o: Occurrence, etat: EtatAgenda, libelles: Libelles): String =
    listOfNotNull(o.evenement.titre, libelles.horaire(o.debut, o.fin, etat.fuseau), o.evenement.lieu).joinToString(", ")

/** Numéro du jour, dans un disque de couleur si c'est aujourd'hui. Le disque grandit avec le texte. */
@Composable
fun NumeroJour(jour: LocalDate, estAujourdhui: Boolean, libelles: Libelles, modifier: Modifier = Modifier, taille: Dp = 24.dp) {
    val echelle = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    Box(
        modifier = modifier
            .size(taille * echelle)
            .clip(CircleShape)
            .background(if (estAujourdhui) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            libelles.numeroJour(jour),
            style = MaterialTheme.typography.labelMedium,
            color = if (estAujourdhui) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Titre d'un événement sur une pastille de la couleur de son agenda. */
@Composable
fun Pastille(o: Occurrence, etat: EtatAgenda, modifier: Modifier = Modifier) {
    val fond = Couleurs.agenda(etat.couleurs[o.evenement.calendrierId])
    Text(
        text = o.evenement.titre,
        style = MaterialTheme.typography.labelSmall,
        color = Couleurs.texteSur(fond),
        maxLines = 1,
        overflow = TextOverflow.Clip,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(3.dp))
            .background(fond)
            .then(modifier)
            .padding(horizontal = 2.dp),
    )
}
