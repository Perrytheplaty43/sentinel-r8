package com.sentinelr8.ui.dev

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.engine.diagnostics.DevPins
import com.sentinelr8.engine.location.SourcePinBoard
import kotlin.math.abs

private val Ink = Color(0xFFEFEFEF)
private val Dim = Color(0xFF9C9C9C)
private val Panel = Color(0xFF14171C)
private val Road = Color(0xFF2A2F37)
private val Other = Color(0xFF338CED)
private val AlertColor = Color(0xFFE76624)
private val TestColor = Color(0xFF00A888)

/**
 * Crude developer panel: a map, to scale, of where the placing engine puts each heard source
 * around the car. Shown only in the build with the drive recorder. The car is the white arrow
 * and drives to the right: the map runs from 500 ft behind it (left edge) to 300 ft ahead (right
 * edge), with the left side of the road towards the top and the right side towards the bottom,
 * at the same scale. Orange is a source the app is alerting on, green the marked test
 * transmitter, blue everything else.
 *
 * How far along the road a source lies is the engine's measured figure. Where it lies across the
 * road is a guess and is drawn as one: a filled dot off the road is a guessed side and distance;
 * two rings mirrored across the road mean the source is about that far off on one side or the
 * other, the brighter ring on the side the guess leans to. On this morning's recordings the
 * guess committed to a side on none of 46 straight passes and on 13 of 46 where the path bent.
 * [compact] is for the landscape screen, where height is
 * short. A tap on the title folds the panel down to its title line and back; that is kept until
 * the app is closed, and is not a stored setting.
 */
@Composable
fun SourcePinsPanel(modifier: Modifier = Modifier, compact: Boolean = false) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    var folded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (folded) "PINS  test build  (tap to open)" else "PINS  test build",
                color = Dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { folded = !folded }.padding(vertical = 8.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "${snap.placedNearby} placed nearby" + if (snap.withYou > 0) "  ${snap.withYou} moving with you" else "",
                color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (!folded)
            Text(
                text = if (snap.marking) "MARKING" else "MARK TEST",
                color = if (snap.canMark) Ink else Dim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (snap.canMark) Color(0xFF0B4D41) else Road)
                    .clickable(enabled = snap.canMark) { DevPins.markHere() }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        if (folded) return@Column
        RoadMap(snap, compact)
        if (!compact) {
            Row {
                Text("500 ft behind", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(0.625f))
                Row(modifier = Modifier.weight(0.375f)) {
                    Text("you", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("300 ft ahead", color = Dim, fontSize = 10.sp)
                }
            }
            Text(
                "the two faint lines are 100 ft off the road\nfilled dot: guessed side   two rings: either side, brighter where it leans",
                color = Dim, fontSize = 9.sp, lineHeight = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        for (r in if (compact) snap.rows.take(1) else snap.rows) {
            val title = if (r.tag.isEmpty()) r.label else "${r.label}  ${r.tag}"
            if (r.withYouM > 0) {
                PinRow(
                    "WITH YOU?", AlertColor, title,
                    "level steady over ${SourcePinBoard.feet(r.withYouM)} ft of driving: it moves along with you, ahead or behind. No place on the road."
                )
            } else {
                val side = when {
                    r.side != 0 && r.sideSure -> "${if (r.side < 0) "LEFT" else "RIGHT"}? ${r.sidePct}%"
                    r.side != 0 -> "side ? (leans ${if (r.side < 0) "left" else "right"} ${r.sidePct}%)"
                    else -> "side ?"
                }
                val off = when {
                    r.offM > 0 -> "about ${SourcePinBoard.feet(r.offM)} ft off the road"
                    r.side != 0 -> "on or near the road"
                    else -> "off-road distance ?"
                }
                PinRow(
                    SourcePinBoard.where(r.alongM), AlertColor, title,
                    "${if (r.passed) "passed" else "coming up"}  $side  $off\nrange ${SourcePinBoard.range(r.lowM, r.highM)}  ${r.note}"
                )
            }
        }
        snap.test?.let { t ->
            val side = t.rightM?.let { if (abs(it) < 3) "on the road line" else if (it > 0) "${SourcePinBoard.feet(it)} ft to the right" else "${SourcePinBoard.feet(it)} ft to the left" } ?: "${SourcePinBoard.feet(t.distanceM)} ft away"
            val engine = t.pin?.let { "engine says ${SourcePinBoard.where(it.alongM)}, ${SourcePinBoard.range(it.lowM, it.highM)}" } ?: "engine: not heard yet"
            PinRow(
                big = t.aheadM?.let { SourcePinBoard.where(it) } ?: "${SourcePinBoard.feet(t.distanceM)} ft away",
                color = TestColor,
                title = "${t.label} true place, $side  passes ${t.passes}",
                detail = engine
            )
        }
        if (snap.message.isNotEmpty()) Text(snap.message, color = Ink, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PinRow(big: String, color: Color, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(big, color = color, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(132.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Dim, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RoadMap(snap: SourcePinBoard.Snapshot, compact: Boolean) {
    Box(modifier = Modifier.fillMaxWidth().height(if (compact) 84.dp else 132.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val mid = size.height / 2f
            // To scale: 800 ft of road (500 ft, 152.4 m, behind the car to 300 ft, 91.44 m, ahead) across the
            // width, and the same number of pixels per metre across the road. Places come in metres.
            val perM = w / 243.84f
            val edge = 4.dp.toPx()
            fun x(m: Float) = (m.coerceIn(-152.4f, 91.44f) + 152.4f) * perM
            fun y(rightM: Float) = (mid + rightM * perM).coerceIn(edge, size.height - edge)
            // The road, with a faint tick every 100 ft, and a faint line 100 ft off it on each side.
            drawRoundRect(Road, Offset(0f, mid - 5.dp.toPx()), Size(w, 10.dp.toPx()), CornerRadius(5.dp.toPx()))
            for (ft in listOf(-400f, -300f, -200f, -100f, 100f, 200f)) { val m = ft * 0.3048f; drawLine(Panel, Offset(x(m), mid - 5.dp.toPx()), Offset(x(m), mid + 5.dp.toPx()), 1.5.dp.toPx()) }
            for (s in listOf(-30.48f, 30.48f)) drawLine(Road.copy(alpha = 0.55f), Offset(0f, y(s)), Offset(w, y(s)), 1.dp.toPx())
            for (d in snap.dots) {
                val c = Other.copy(alpha = if (d.bluetooth) 0.55f else 0.9f)
                val px = x(d.alongM)
                when {
                    // A side the guess commits to: one filled dot there.
                    d.side != 0 && d.sideSure -> {
                        val py = y(d.side * d.offM)
                        drawLine(c.copy(alpha = 0.2f), Offset(x(d.lowM), py), Offset(x(d.highM), py), 1.5.dp.toPx(), StrokeCap.Round)
                        drawCircle(c, 3.dp.toPx(), Offset(px, py))
                    }
                    // Either side: the same place mirrored across the road as two rings, the brighter one on the side the guess leans to.
                    d.offM > 0f -> {
                        drawLine(c.copy(alpha = 0.08f), Offset(px, y(-d.offM)), Offset(px, y(d.offM)), 1.dp.toPx())
                        for (s in listOf(-1, 1)) {
                            val a = if (d.side == s) 0.9f else if (d.side == 0) 0.5f else 0.3f
                            drawCircle(c.copy(alpha = a), 2.6.dp.toPx(), Offset(px, y(s * d.offM)), style = Stroke(1.2.dp.toPx()))
                        }
                    }
                    // Nothing known across the road: on the road line.
                    else -> {
                        drawLine(c.copy(alpha = 0.2f), Offset(x(d.lowM), mid), Offset(x(d.highM), mid), 1.5.dp.toPx(), StrokeCap.Round)
                        drawCircle(c, 2.6.dp.toPx(), Offset(px, mid))
                    }
                }
            }
            // The car: a white arrow pointing the way it drives.
            val cx = x(0f)
            drawPath(
                Path().apply {
                    moveTo(cx + 7.dp.toPx(), mid)
                    lineTo(cx - 6.dp.toPx(), mid - 7.dp.toPx())
                    lineTo(cx - 2.dp.toPx(), mid)
                    lineTo(cx - 6.dp.toPx(), mid + 7.dp.toPx())
                    close()
                },
                Ink
            )
            for (r in snap.rows) {
                if (r.withYouM > 0) {
                    // It moves with the car and has no place on the road: a ring round the car.
                    drawCircle(AlertColor, 13.dp.toPx(), Offset(cx, mid), style = Stroke(2.dp.toPx()))
                    continue
                }
                val px = x(r.alongM.toFloat())
                val off = r.offM.toFloat()
                when {
                    r.side != 0 && r.sideSure -> {
                        val py = y(r.side * off)
                        drawLine(AlertColor.copy(alpha = 0.55f), Offset(x(r.lowM.toFloat()), py), Offset(x(r.highM.toFloat()), py), 3.dp.toPx(), StrokeCap.Round)
                        drawCircle(AlertColor, 6.dp.toPx(), Offset(px, py))
                    }
                    off > 0f -> {
                        drawLine(AlertColor.copy(alpha = 0.4f), Offset(x(r.lowM.toFloat()), mid), Offset(x(r.highM.toFloat()), mid), 3.dp.toPx(), StrokeCap.Round)
                        drawLine(AlertColor.copy(alpha = 0.25f), Offset(px, y(-off)), Offset(px, y(off)), 2.dp.toPx())
                        for (s in listOf(-1, 1)) {
                            val a = if (r.side == s) 1f else if (r.side == 0) 0.75f else 0.35f
                            drawCircle(AlertColor.copy(alpha = a), 6.dp.toPx(), Offset(px, y(s * off)), style = Stroke(2.5.dp.toPx()))
                        }
                    }
                    else -> {
                        drawLine(AlertColor.copy(alpha = 0.55f), Offset(x(r.lowM.toFloat()), mid), Offset(x(r.highM.toFloat()), mid), 3.dp.toPx(), StrokeCap.Round)
                        drawCircle(AlertColor, 6.dp.toPx(), Offset(px, mid))
                    }
                }
            }
            snap.test?.let { t ->
                t.pin?.let { p ->
                    drawLine(TestColor, Offset(x(p.lowM.toFloat()), mid + 11.dp.toPx()), Offset(x(p.highM.toFloat()), mid + 11.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
                    drawCircle(TestColor, 5.5.dp.toPx(), Offset(x(p.alongM.toFloat()), mid + 11.dp.toPx()))
                }
                t.aheadM?.let { a ->
                    if (a in -150..100) {
                        // The true place of the marked transmitter: a white ring where it really is.
                        val ty = t.rightM?.let { y(it.toFloat()) } ?: mid
                        drawCircle(Ink, 4.5.dp.toPx(), Offset(x(a.toFloat()), ty), style = Stroke(2.dp.toPx()))
                    }
                }
            }
        }
        Text("LEFT of road", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart))
        Text("RIGHT of road", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomStart))
        Text("across the road is a guess", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd))
    }
}
