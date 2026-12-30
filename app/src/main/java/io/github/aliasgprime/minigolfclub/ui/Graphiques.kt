package io.github.aliasgprime.minigolfclub.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Appui ou glissement horizontal : donne l'index de la mesure la plus proche. */
private fun Modifier.choisirPoint(n: Int, gauche: Float, enColonnes: Boolean, choisir: (Int) -> Unit) = this
    .pointerInput(n) { detectTapGestures { choisir(index(it.x, size.width, n, gauche, enColonnes)) } }
    .pointerInput(n) { detectHorizontalDragGestures { c, _ -> choisir(index(c.position.x, size.width, n, gauche, enColonnes)) } }

private fun index(x: Float, largeur: Int, n: Int, gauche: Float, enColonnes: Boolean): Int {
    val part = (x - gauche) / (largeur - gauche)
    val i = if (enColonnes) floor(part * n).toInt() else (part * (n - 1)).roundToInt()
    return i.coerceIn(0, n - 1)
}

/** Courbe dans le temps. Toucher un point affiche son détail au-dessus. [mobile] : moyenne mobile, tracée en avant-plan. */
@Composable
fun Courbe(points: List<Pair<String, Double>>, unite: String, mobile: List<Double>? = null) {
    if (points.isEmpty()) return Vide("Le graphique apparaîtra après une première partie terminée.")
    var choisi by remember(points) { mutableIntStateOf(points.lastIndex) }
    val c = MaterialTheme.colorScheme
    val texte = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = c.onSurfaceVariant)
    val valeurs = points.map { it.second }
    val pas = listOf(1, 2, 5, 10, 20, 50, 100).first { (valeurs.max() - valeurs.min()) / it <= 4 || it == 100 }
    val bas = floor(valeurs.min() / pas).toInt() * pas - if (valeurs.min() == valeurs.max()) pas else 0
    val haut = maxOf(ceil(valeurs.max() / pas).toInt() * pas, bas + pas)

    Text("${points[choisi].second.unDecimal()} $unite", style = MaterialTheme.typography.titleLarge)
    Discret(points[choisi].first)
    if (mobile != null) Discret("Moyenne des 10 dernières : ${mobile[choisi].unDecimal()}")
    Spacer(Modifier.height(8.dp))
    val gaucheDp = 32.dp
    val gauche = with(androidx.compose.ui.platform.LocalDensity.current) { gaucheDp.toPx() }
    Canvas(
        Modifier.fillMaxWidth().height(170.dp)
            .semantics { contentDescription = "Courbe de ${accord(points.size, "partie")}, de ${valeurs.first().unDecimal()} à ${valeurs.last().unDecimal()} $unite" }
            .choisirPoint(points.size, gauche, false) { choisi = it },
    ) {
        val marge = 8.dp.toPx()
        val h = size.height - 2 * marge
        fun y(v: Double) = marge + h * (1 - ((v - bas) / (haut - bas)).toFloat())
        val l = size.width - gauche - marge
        fun x(i: Int) = if (points.size == 1) gauche + l / 2 else gauche + l * i / (points.size - 1)
        for (v in bas..haut step pas) {
            drawLine(c.outlineVariant, Offset(gauche, y(v.toDouble())), Offset(size.width, y(v.toDouble())), 1f)
            val m = texte.measure("$v", style)
            drawText(m, topLeft = Offset(gauche - m.size.width - 6.dp.toPx(), y(v.toDouble()) - m.size.height / 2))
        }
        drawLine(c.outline, Offset(x(choisi), marge), Offset(x(choisi), size.height - marge), 1.dp.toPx())
        fun tracer(serie: List<Double>, couleur: Color, epaisseur: Dp) {
            val chemin = Path().apply { serie.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
            drawPath(chemin, couleur, style = Stroke(epaisseur.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val teinte = if (mobile == null) c.primary else c.outline
        tracer(valeurs, teinte, if (mobile == null) 2.dp else 1.dp)
        if (mobile != null) tracer(mobile, c.primary, 3.dp)
        valeurs.forEachIndexed { i, v ->
            if (i == choisi || points.size <= 25) {
                val r = if (i == choisi) 6.dp.toPx() else 4.dp.toPx()
                drawCircle(c.surfaceContainerLow, r + 2.dp.toPx(), Offset(x(i), y(v)))
                drawCircle(teinte, r, Offset(x(i), y(v)))
            }
        }
    }
    if (points.size > 1) {
        Row(Modifier.fillMaxWidth().padding(start = gaucheDp), Arrangement.SpaceBetween) {
            Discret(points.first().first.substringBefore(" ·"))
            Discret(points.last().first.substringBefore(" ·"))
        }
    }
    if (mobile != null) Row(Modifier.padding(start = gaucheDp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp, 1.dp).background(c.outline))
        Discret("Chaque partie", Modifier.padding(start = 6.dp, end = 16.dp))
        Box(Modifier.size(16.dp, 3.dp).background(c.primary))
        Discret("Moyenne sur 10 parties", Modifier.padding(start = 6.dp))
    }
}

/** Moyenne par trou, avec un trait au par. Toucher une colonne affiche son détail au-dessus. */
@Composable
fun ColonnesParTrou(moyennes: List<Double>, pars: List<Int>) {
    if (moyennes.isEmpty()) return Vide("Le graphique apparaîtra après une première partie terminée.")
    val plusDur = moyennes.indices.maxBy { moyennes[it] - pars[it] }
    var choisi by remember(moyennes) { mutableIntStateOf(plusDur) }
    val c = MaterialTheme.colorScheme
    val texte = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = c.onSurfaceVariant, fontSize = 10.sp)
    val haut = ceil(maxOf(moyennes.max(), pars.max().toDouble(), 1.0))

    Text("Trou ${choisi + 1} : ${String.format(Francais, "%.2f", moyennes[choisi])} coups", style = MaterialTheme.typography.titleLarge)
    Discret("Par ${pars[choisi]}" + if (choisi == plusDur) " · le plus difficile" else "")
    Spacer(Modifier.height(8.dp))
    Canvas(
        Modifier.fillMaxWidth().height(170.dp)
            .semantics { contentDescription = "Moyenne par trou. " + moyennes.mapIndexed { i, m -> "Trou ${i + 1} : ${m.unDecimal()}" }.joinToString() }
            .choisirPoint(moyennes.size, 0f, true) { choisi = it },
    ) {
        val pied = size.height - 18.dp.toPx()
        val bande = size.width / moyennes.size
        val l = minOf(bande - 4.dp.toPx(), 24.dp.toPx()).coerceAtLeast(2f)
        fun y(v: Double) = pied * (1 - (v / haut).toFloat())
        for (v in 1..haut.toInt()) drawLine(c.outlineVariant, Offset(0f, y(v.toDouble())), Offset(size.width, y(v.toDouble())), 1f)
        moyennes.forEachIndexed { i, m ->
            val x = bande * i + (bande - l) / 2
            val r = CornerRadius(minOf(4.dp.toPx(), l / 2))
            val barre = Path().apply { addRoundRect(RoundRect(Rect(x, y(m.coerceAtLeast(0.0)), x + l, pied), r, r, CornerRadius.Zero, CornerRadius.Zero)) }
            drawPath(barre, if (i == choisi) c.primary else c.primary.copy(alpha = 0.55f))
            drawLine(c.onSurface, Offset(bande * i + 1, y(pars[i].toDouble())), Offset(bande * (i + 1) - 1, y(pars[i].toDouble())), 2.dp.toPx())
            val t = texte.measure("${i + 1}", style)
            drawText(t, topLeft = Offset(bande * i + (bande - t.size.width) / 2, pied + 3.dp.toPx()))
        }
        drawLine(c.outline, Offset(0f, pied), Offset(size.width, pied), 1.dp.toPx())
    }
    Discret("Trait foncé : par du trou", Modifier.padding(top = 4.dp))
}

@Composable
fun Barres(lignes: List<Pair<String, Int>>) {
    val total = lignes.sumOf { it.second }
    val max = lignes.maxOf { it.second }.coerceAtLeast(1)
    lignes.forEach { (nom, n) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(nom, Modifier.width(132.dp), style = MaterialTheme.typography.bodyMedium)
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth(n.toFloat() / max).height(16.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(MaterialTheme.colorScheme.primary),
                )
            }
            Text("$n", Modifier.width(44.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
            Discret(if (total == 0) "–" else "${(n * 100.0 / total).roundToInt()} %", Modifier.width(44.dp).padding(start = 8.dp))
        }
    }
}
