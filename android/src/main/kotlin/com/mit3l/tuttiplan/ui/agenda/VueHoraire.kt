package com.mit3l.tuttiplan.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Bloc
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.ui.EcranEvenement
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

const val TAG_GRILLE_HORAIRE = "grille-horaire"
const val TAG_MAINTENANT = "maintenant"

/** Étiquette de test de la colonne d'un jour : `colonne-2027-03-10`. */
fun tagColonne(jour: LocalDate) = "colonne-$jour"

private val HAUTEUR_HEURE = 48.dp
private val LARGEUR_HEURES = 44.dp

/** Vue semaine : nombre de journées entières écrites par jour dans le bandeau du haut ; au-delà, « +2 ». */
private const val MAX_EN_HAUT_SEMAINE = 2

/** Heure affichée en haut quand rien d'autre n'est utile (ni aujourd'hui, ni événement). */
private const val MINUTE_PAR_DEFAUT = 8 * 60

/**
 * Vues jour et semaine : une colonne par jour, les heures de haut en bas.
 *
 * - En haut : les journées entières (et événements de 24 h ou plus).
 * - Les événements qui se chevauchent sont côte à côte (calcul dans `PlacementHoraire`).
 * - Une ligne marque l'heure actuelle ; à l'ouverture, la grille descend vers l'heure utile.
 * - Toucher un créneau vide propose un nouvel événement à cette heure.
 *
 * Texte agrandi : la hauteur des heures suit la taille du texte (jusqu'à 200 %).
 */
@Composable
fun VueHoraire(
    etat: EtatAgenda,
    maintenant: Instant,
    libelles: Libelles,
    ouvrir: (EcranEvenement) -> Unit,
    ouvrirJour: (LocalDate) -> Unit,
    creer: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val densite = LocalDensity.current
    val echelle = densite.fontScale.coerceIn(1f, 2f)
    val hauteurHeure = HAUTEUR_HEURE * echelle
    val largeurHeures = LARGEUR_HEURES * echelle
    val jours = etat.plage.jours
    val semaine = etat.plage.vue == Vue.SEMAINE
    val maintenantLocal = maintenant.atZone(etat.fuseau)
    val defilement = rememberScrollState()

    // À l'ouverture et à chaque changement de période, une fois les événements chargés.
    LaunchedEffect(etat.plage, etat.chargement) {
        if (!etat.chargement) {
            val minute = minuteEnHaut(etat, maintenantLocal.toLocalDate(), maintenantLocal.toLocalTime())
            defilement.scrollTo(with(densite) { (hauteurHeure * (minute / 60f)).roundToPx() })
        }
    }

    Column(modifier.fillMaxSize().testTag(TAG_GRILLE_HORAIRE)) {
        if (semaine) EnTetesSemaine(etat, libelles, largeurHeures, ouvrirJour)
        if (jours.any { etat.placement[it]?.enHaut.orEmpty().isNotEmpty() }) {
            BandeauHaut(etat, libelles, largeurHeures, if (semaine) MAX_EN_HAUT_SEMAINE else Int.MAX_VALUE, ouvrir, ouvrirJour)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxSize().verticalScroll(defilement)) {
            ColonneHeures(libelles, hauteurHeure, largeurHeures, echelle)
            jours.forEach { jour ->
                ColonneJour(
                    jour = jour,
                    blocs = etat.placement[jour]?.blocs.orEmpty(),
                    minuteActuelle = if (jour == maintenantLocal.toLocalDate()) maintenantLocal.toLocalTime().let { it.hour * 60 + it.minute } else null,
                    hauteurHeure = hauteurHeure,
                    etat = etat,
                    libelles = libelles,
                    ouvrir = ouvrir,
                    creer = creer,
                    modifier = Modifier.weight(1f).height(hauteurHeure * 24),
                )
            }
        }
    }
}

/**
 * Minute à amener en haut de l'écran : une heure avant l'heure actuelle si aujourd'hui est affiché,
 * sinon une demi-heure avant le premier événement, sinon 8 h.
 */
internal fun minuteEnHaut(etat: EtatAgenda, aujourdhui: LocalDate, heure: LocalTime): Int {
    val premier = etat.plage.jours.mapNotNull { etat.placement[it]?.blocs?.minOfOrNull(Bloc::debutMinutes) }.minOrNull()
    val minute = when {
        aujourdhui in etat.plage.jours -> heure.hour * 60 + heure.minute - 60
        premier != null -> premier - 30
        else -> MINUTE_PAR_DEFAUT
    }
    return minute.coerceAtLeast(0)
}

/** Vue semaine : « lun. 8 », « mar. 9 »… Toucher un jour ouvre la vue jour. */
@Composable
private fun EnTetesSemaine(etat: EtatAgenda, libelles: Libelles, largeurHeures: Dp, ouvrirJour: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(largeurHeures))
        etat.plage.jours.forEach { jour ->
            val estAujourdhui = jour == etat.aujourdhui
            val description = descriptionJour(jour, etat.parJour[jour].orEmpty(), estAujourdhui, libelles)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { ouvrirJour(jour) }
                    .semantics {
                        contentDescription = description
                        role = Role.Button
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        libelles.jourSemaineColonne(jour, LocalDensity.current.fontScale),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (estAujourdhui) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    NumeroJour(jour, estAujourdhui, libelles, taille = 28.dp)
                }
            }
        }
    }
}

/** Journées entières en haut de chaque jour. */
@Composable
private fun BandeauHaut(
    etat: EtatAgenda,
    libelles: Libelles,
    largeurHeures: Dp,
    maxParJour: Int,
    ouvrir: (EcranEvenement) -> Unit,
    ouvrirJour: (LocalDate) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Spacer(Modifier.width(largeurHeures))
        etat.plage.jours.forEach { jour ->
            val enHaut = etat.placement[jour]?.enHaut.orEmpty()
            Column(Modifier.weight(1f).padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                enHaut.take(maxParJour).forEach { o ->
                    val description = descriptionEvenement(o, etat, libelles)
                    Pastille(
                        o,
                        etat,
                        Modifier
                            .clickable { ouvrir(versEcran(o)) }
                            .semantics {
                                contentDescription = description
                                role = Role.Button
                            },
                    )
                }
                if (enHaut.size > maxParJour) {
                    Text(
                        stringResource(R.string.et_n_autres, enHaut.size - maxParJour),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable { ouvrirJour(jour) },
                    )
                }
            }
        }
    }
}

/** « 1 h », « 2 h »… en face des lignes. Inutile pour TalkBack : chaque événement annonce son horaire. */
@Composable
private fun ColonneHeures(libelles: Libelles, hauteurHeure: Dp, largeurHeures: Dp, echelle: Float) {
    Box(Modifier.width(largeurHeures).height(hauteurHeure * 24).clearAndSetSemantics {}) {
        for (heure in 1 until 24) {
            Text(
                libelles.heureRonde(heure),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                // Centré verticalement sur la ligne de l'heure.
                modifier = Modifier.offset(y = hauteurHeure * heure - 8.dp * echelle).fillMaxWidth().padding(end = 4.dp),
            )
        }
    }
}

@Composable
private fun ColonneJour(
    jour: LocalDate,
    blocs: List<Bloc>,
    minuteActuelle: Int?,
    hauteurHeure: Dp,
    etat: EtatAgenda,
    libelles: Libelles,
    ouvrir: (EcranEvenement) -> Unit,
    creer: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier,
) {
    val couleurLignes = MaterialTheme.colorScheme.outlineVariant
    val creerAJour by rememberUpdatedState(creer)
    BoxWithConstraints(
        modifier
            .testTag(tagColonne(jour))
            .drawBehind {
                val pas = hauteurHeure.toPx()
                val epaisseur = 1.dp.toPx()
                drawLine(couleurLignes, Offset(0f, 0f), Offset(0f, size.height), epaisseur)
                for (h in 1 until 24) drawLine(couleurLignes, Offset(0f, pas * h), Offset(size.width, pas * h), epaisseur)
            }
            // Créneau vide touché : nouvel événement à cette heure (les blocs captent leurs propres touchers).
            .pointerInput(jour, hauteurHeure) {
                detectTapGestures { position ->
                    val heure = (position.y / hauteurHeure.toPx()).toInt().coerceIn(0, 23)
                    creerAJour(jour, LocalTime.of(heure, 0))
                }
            }
            // TalkBack lit un jour entier avant de passer au suivant.
            .semantics { isTraversalGroup = true },
    ) {
        val largeur = maxWidth
        blocs.forEach { BlocEvenement(it, largeur, hauteurHeure, etat, libelles, ouvrir) }
        if (minuteActuelle != null) LigneMaintenant(hauteurHeure * (minuteActuelle / 60f))
    }
}

@Composable
private fun BlocEvenement(b: Bloc, largeurJour: Dp, hauteurHeure: Dp, etat: EtatAgenda, libelles: Libelles, ouvrir: (EcranEvenement) -> Unit) {
    val o = b.occurrence
    val fond = Couleurs.agenda(etat.couleurs[o.evenement.calendrierId])
    val couleurTexte = Couleurs.texteSur(fond)
    val description = descriptionEvenement(o, etat, libelles)
    val largeur = largeurJour / b.colonnes
    val minutesAffichees = b.finAffichage - b.debutMinutes
    Column(
        modifier = Modifier
            .offset(x = largeur * b.colonne, y = hauteurHeure * (b.debutMinutes / 60f))
            .size(largeur, hauteurHeure * (minutesAffichees / 60f))
            .padding(horizontal = 1.dp, vertical = 0.5.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(fond)
            .clickable { ouvrir(versEcran(o)) }
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .padding(horizontal = 3.dp, vertical = 1.dp),
    ) {
        Column(Modifier.clearAndSetSemantics {}) {
            Text(
                o.evenement.titre,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = couleurTexte,
                maxLines = if (minutesAffichees < 45) 1 else 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (minutesAffichees >= 45 && !b.commenceAvant) {
                Text(
                    libelles.heure(LocalTime.of(b.debutMinutes / 60, b.debutMinutes % 60)),
                    style = MaterialTheme.typography.labelSmall,
                    color = couleurTexte,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Trait de couleur à l'heure actuelle, avec un point au début. */
@Composable
private fun LigneMaintenant(y: Dp) {
    val couleur = MaterialTheme.colorScheme.error
    Box(Modifier.testTag(TAG_MAINTENANT).clearAndSetSemantics {}.fillMaxWidth().offset(y = y - 4.dp).height(8.dp)) {
        Box(Modifier.fillMaxWidth().height(2.dp).align(Alignment.CenterStart).background(couleur))
        Box(Modifier.size(8.dp).clip(CircleShape).background(couleur))
    }
}
