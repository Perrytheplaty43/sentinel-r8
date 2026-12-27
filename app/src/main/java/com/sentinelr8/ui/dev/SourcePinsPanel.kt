package com.sentinelr8.ui.dev

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.engine.diagnostics.DevPins
import com.sentinelr8.engine.diagnostics.ListenerLink
import com.sentinelr8.engine.location.EndsGuess
import com.sentinelr8.engine.location.SourcePinBoard
import kotlinx.coroutines.delay
import kotlin.math.abs

private val Ink = Color(0xFFEFEFEF)
private val Dim = Color(0xFF9C9C9C)
private val Panel = Color(0xFF14171C)
private val Road = Color(0xFF2A2F37)
private val Other = Color(0xFF338CED)
private val AlertColor = Color(0xFFE76624)
private val TestColor = Color(0xFF00A888)

/*
 * The developer's road map, shown only in the build with the drive recorder: where the placing
 * engine puts each heard source around the car, to scale. It covers the road from 500 ft behind
 * the car to 300 ft ahead. Orange is a source the app is alerting on, green the marked test
 * transmitter, blue everything else.
 *
 * How far along the road a source lies is the engine's measured figure. Where it lies across the
 * road is a guess and is drawn as one: a filled dot off the road is a guessed side and distance;
 * two rings mirrored across the road mean the source is about that far off on one side or the
 * other, the brighter ring on the side the guess leans to. On the recordings of 25 December 2026
 * the guess committed to a side on none of 46 straight passes and on 13 of 46 where the path bent.
 *
 * In this build the map stands where the circle stood on the main screen ([SourcePinsMap]), with
 * the words for each alert under it ([SourcePinsRows]). On the upright screen it is heading-up:
 * the car's arrow points up, left is left and right is right. On the sideways screen, where
 * height is short, it is a band with the car driving to the right and the left of the road on top.
 */

/**
 * The map as the main element of the screen. Give it its size; the map takes all the height
 * left under its title line. [upright]: heading-up; otherwise the band for the sideways screen.
 */
@Composable
fun SourcePinsMap(modifier: Modifier = Modifier, upright: Boolean = true) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    // The made-up sources end by themselves after half a minute.
    LaunchedEffect(snap.sample) {
        if (snap.sample) {
            delay(30_000)
            DevPins.sample(false)
        }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A long press on the title shows made-up sources, to check the symbols at a standstill; another ends it.
            Column(modifier = Modifier.weight(1f).pointerInput(Unit) { detectTapGestures(onLongPress = { DevPins.sample(!DevPins.state.value.sample) }) }) {
                Text(if (snap.sample) "SAMPLE DATA" else "ROAD MAP", color = if (snap.sample) AlertColor else Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    "${snap.placedNearby} placed" + if (snap.withYou > 0) " · ${snap.withYou} with you" else "",
                    color = Dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                // The cable to the listening box in the car: off, no cable, connecting, no answer, or live with its readings a minute.
                val router by ListenerLink.status.collectAsStateWithLifecycle()
                Text(router, color = if (router.startsWith("ROUTER: live")) Ink else AlertColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Every place on the map hangs on the car's own position: say so when that is rough or missing.
                if (snap.fixNote.isNotEmpty()) Text(snap.fixNote, color = AlertColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // Whether the receivers at the two ends of the car tell ahead from behind in this car, as measured on this drive.
                snap.endsCheck?.let { c ->
                    Text(
                        SourcePinBoard.endsCheckWords(c),
                        color = if (c.standing == EndsGuess.Standing.ALIKE) AlertColor else if (c.standing == EndsGuess.Standing.WORKS) Ink else Dim,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            MarkButton(snap)
        }
        RoadMap(snap, upright = upright, modifier = Modifier.fillMaxWidth().weight(1f))
        Text(
            if (upright) "left or right is a guess · lines every 100 ft\ndot = guessed side · 2 rings = either side"
            else "which side of the road is a guess · lines every 100 ft · dot = guessed side · 2 rings = either side",
            color = Dim, fontSize = 9.sp, lineHeight = 12.sp, maxLines = if (upright) 2 else 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The first alert on the map as a few short lines, for the narrow space beside the map: how far
 * ahead or behind, which side, how far off the road. Nothing when no alert is showing.
 */
@Composable
fun SourcePinsReadout(modifier: Modifier = Modifier) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    val r = snap.rows.firstOrNull()
    val title: String
    val big: String
    val lines: List<String>
    when {
        r == null && snap.unplaced.isEmpty() -> return
        r == null -> {
            title = snap.unplaced.first(); big = "NO PLACE YET"; lines = listOf("too few readings", "to put it on the road")
        }
        r.withYouM > 0 -> {
            // A source that rides along has no place on the road; ahead or behind is all there is to say of it.
            title = r.label; big = "WITH YOU?"; lines = listOf("moves along with you,", SourcePinBoard.endsWords(r).ifEmpty { "ahead or behind" })
        }
        else -> {
            title = r.label
            big = SourcePinBoard.whereWords(r)
            lines = listOfNotNull(
                // Ahead or behind by the phone against the rear receiver, when both heard it: first, it is the newest thing the map knows.
                SourcePinBoard.endsWords(r).takeIf { it.isNotEmpty() },
                // Drawn where an earlier pass put it: say so, because it is where the source was, not where it was just heard.
                SourcePinBoard.memoryWords(r).takeIf { it.isNotEmpty() },
                when {
                    r.remembered && r.side != 0 -> "${if (r.side < 0) "left" else "right"} of straight ahead"
                    r.remembered -> "on the road you drove"
                    r.side != 0 && r.sideSure -> "${if (r.side < 0) "LEFT" else "RIGHT"}?  ${r.sidePct}%"
                    r.side != 0 -> "side ?  leans ${if (r.side < 0) "left" else "right"} ${r.sidePct}%"
                    else -> "side ?"
                },
                when {
                    r.offM > 0 -> "about ${SourcePinBoard.feet(r.offM)} ft off road"
                    r.side != 0 -> "on or near the road"
                    else -> "off-road distance ?"
                }
            )
        }
    }
    val more = snap.rows.size + snap.unplaced.size - 1
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(if (r != null && r.tag.isNotEmpty()) "$title  ${r.tag}" else title, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(big, color = AlertColor, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        for (l in lines) Text(l, color = Ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (more > 0) Text("+$more more below", color = Dim, fontSize = 10.sp, maxLines = 1)
    }
}

/** The words for each alert on the map, the test transmitter and the last message: under the map, at full width. Nothing when there is nothing to say. */
@Composable
fun SourcePinsRows(modifier: Modifier = Modifier) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    if (snap.rows.isEmpty() && snap.unplaced.isEmpty() && snap.test == null && snap.message.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PinRows(snap, compact = false)
    }
}

@Composable
private fun MarkButton(snap: SourcePinBoard.Snapshot) {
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

/** One row of words for each alert on the map, then the test transmitter, then the last message. */
@Composable
private fun PinRows(snap: SourcePinBoard.Snapshot, compact: Boolean) {
    for (r in if (compact) snap.rows.take(1) else snap.rows) {
        val tag = if (r.tag.isEmpty()) "" else "${r.tag}  "
        val ends = SourcePinBoard.endsWords(r).let { if (it.isEmpty()) "" else "$it  " }
        if (r.withYouM > 0) {
            PinRow(
                "WITH YOU?", AlertColor, r.label,
                "$ends${tag}level steady over ${SourcePinBoard.feet(r.withYouM)} ft of driving: it moves along with you${if (ends.isEmpty()) ", ahead or behind" else ""}. No place on the road."
            )
        } else {
            val side = when {
                r.remembered && r.side != 0 -> "${if (r.side < 0) "left" else "right"} of straight ahead"
                r.remembered -> "on the road you drove"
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
                SourcePinBoard.whereWords(r), AlertColor, r.label,
                "$ends$tag${if (r.passed) "passed" else if (r.remembered) "FROM MEMORY" else "coming up"}  $side  $off  range ${SourcePinBoard.range(r.lowM, r.highM)}  ${r.note}"
            )
        }
    }
    for (label in if (compact) emptyList() else snap.unplaced) {
        PinRow("NO PLACE YET", AlertColor, label, "heard, but too few readings to put it on the road")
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
    if (snap.message.isNotEmpty()) Text(snap.message, color = Ink, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun PinRow(big: String, color: Color, title: String, detail: String) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(big, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
        }
        Text(detail, color = Dim, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The map itself, to scale: 800 ft of road along the long side of the canvas, and the same
 * number of pixels per metre across the road. [upright]: the car's arrow points up, left is left;
 * otherwise the car drives to the right and the left side of the road is towards the top.
 */
@Composable
private fun RoadMap(snap: SourcePinBoard.Snapshot, upright: Boolean, modifier: Modifier) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // A fault in drawing this experimental map must never stop the app, and every alert with it. On
            // 26 December 2026 two such faults half a minute apart kept the app down for 23 minutes: an app that
            // stops twice in a row is not started again until its owner opens it.
            try {
                roadMap(snap, upright)
            } catch (e: Exception) {
                DevPins.drawFault(e)
            }
        }
        if (upright) {
            Text("LEFT", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart))
            Text("RIGHT", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd))
            Text("300 ft ahead", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopCenter))
            Text("500 ft behind", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomCenter))
        } else {
            Text("LEFT of road · 500 ft behind", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart))
            Text("RIGHT of road", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomStart))
            Text("300 ft ahead", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

/** The drawing of [RoadMap]. Kept apart so that the canvas can catch whatever goes wrong in it. */
private fun DrawScope.roadMap(snap: SourcePinBoard.Snapshot, upright: Boolean) {
    val edge = 4.dp.toPx()
    // No room to draw in: the notices above can take the whole column on the sideways screen and leave the map
    // no height. Keeping a point "inside" such a canvas is impossible and stopped the app (five times on 25 and
    // 26 December 2026), so nothing is drawn until there is room again.
    if (size.width <= 2 * edge + 1f || size.height <= 2 * edge + 1f) return
    // 500 ft (152.4 m) behind the car to 300 ft (91.44 m) ahead. Places come in metres.
    val perM = (if (upright) size.height else size.width) / 243.84f
    val car = if (upright) Offset(size.width / 2f, 91.44f * perM) else Offset(152.4f * perM, size.height / 2f)
    /** A point given in pixels ahead of the car and pixels to its right. */
    fun rel(aheadPx: Float, rightPx: Float) = if (upright) Offset(car.x + rightPx, car.y - aheadPx) else Offset(car.x + aheadPx, car.y + rightPx)
    /** A place given in metres ahead of the car and metres to its right, kept inside the canvas. */
    fun pt(aheadM: Float, rightM: Float): Offset {
        val o = rel(aheadM.coerceIn(-152.4f, 91.44f) * perM, rightM * perM)
        return Offset(o.x.coerceIn(edge, size.width - edge), o.y.coerceIn(edge, size.height - edge))
    }
    val half = 5.dp.toPx()
    // The road, with a tick every 100 ft along it, and a faint line every 100 ft off it on each side.
    if (upright) drawRoundRect(Road, Offset(car.x - half, 0f), Size(2 * half, size.height), CornerRadius(half))
    else drawRoundRect(Road, Offset(0f, car.y - half), Size(size.width, 2 * half), CornerRadius(half))
    for (ft in listOf(-400f, -300f, -200f, -100f, 100f, 200f)) {
        val c = rel(ft * 0.3048f * perM, 0f)
        drawLine(Panel, if (upright) Offset(c.x - half, c.y) else Offset(c.x, c.y - half), if (upright) Offset(c.x + half, c.y) else Offset(c.x, c.y + half), 1.5.dp.toPx())
    }
    val room = (if (upright) size.width else size.height) / 2f - edge
    for (k in 1..4) {
        val off = k * 30.48f
        if (off * perM >= room) break
        for (s in listOf(-1f, 1f)) drawLine(Road.copy(alpha = 0.55f), pt(-152.4f, s * off), pt(91.44f, s * off), 1.dp.toPx())
    }
    for (d in snap.dots) {
        val c = Other.copy(alpha = if (d.bluetooth) 0.55f else 0.9f)
        when {
            // A side the guess commits to: one filled dot there.
            d.side != 0 && d.sideSure -> {
                val r = d.side * d.offM
                drawLine(c.copy(alpha = 0.2f), pt(d.lowM, r), pt(d.highM, r), 1.5.dp.toPx(), StrokeCap.Round)
                drawCircle(c, 3.dp.toPx(), pt(d.alongM, r))
            }
            // Either side: the same place mirrored across the road as two rings, the brighter one on the side the guess leans to.
            d.offM > 0f -> {
                drawLine(c.copy(alpha = 0.08f), pt(d.alongM, -d.offM), pt(d.alongM, d.offM), 1.dp.toPx())
                for (s in listOf(-1, 1)) {
                    val a = if (d.side == s) 0.9f else if (d.side == 0) 0.5f else 0.3f
                    drawCircle(c.copy(alpha = a), 2.6.dp.toPx(), pt(d.alongM, s * d.offM), style = Stroke(1.2.dp.toPx()))
                }
            }
            // Nothing known across the road: on the road line.
            else -> {
                drawLine(c.copy(alpha = 0.2f), pt(d.lowM, 0f), pt(d.highM, 0f), 1.5.dp.toPx(), StrokeCap.Round)
                drawCircle(c, 2.6.dp.toPx(), pt(d.alongM, 0f))
            }
        }
    }
    // The car: a white arrow pointing the way it drives.
    val u = if (upright) 1.5f else 1f
    val tip = rel(7.dp.toPx() * u, 0f)
    val wingL = rel(-6.dp.toPx() * u, -7.dp.toPx() * u)
    val notch = rel(-2.dp.toPx() * u, 0f)
    val wingR = rel(-6.dp.toPx() * u, 7.dp.toPx() * u)
    drawPath(
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(wingL.x, wingL.y)
            lineTo(notch.x, notch.y)
            lineTo(wingR.x, wingR.y)
            close()
        },
        Ink
    )
    // An alert that is showing but has no place yet: a broken ring round the car.
    if (snap.unplaced.isNotEmpty()) {
        drawCircle(AlertColor.copy(alpha = 0.8f), 20.dp.toPx() * u, car, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
    }
    for (r in snap.rows) {
        if (r.withYouM > 0) {
            // It moves with the car and has no place on the road: a ring round the car.
            drawCircle(AlertColor, 13.dp.toPx() * u, car, style = Stroke(2.dp.toPx()))
            continue
        }
        val along = r.alongM.toFloat()
        val off = r.offM.toFloat()
        when {
            r.side != 0 && r.sideSure -> {
                drawLine(AlertColor.copy(alpha = 0.55f), pt(r.lowM.toFloat(), r.side * off), pt(r.highM.toFloat(), r.side * off), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(AlertColor, 6.dp.toPx(), pt(along, r.side * off))
            }
            off > 0f -> {
                drawLine(AlertColor.copy(alpha = 0.4f), pt(r.lowM.toFloat(), 0f), pt(r.highM.toFloat(), 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(AlertColor.copy(alpha = 0.25f), pt(along, -off), pt(along, off), 2.dp.toPx())
                for (s in listOf(-1, 1)) {
                    val a = if (r.side == s) 1f else if (r.side == 0) 0.75f else 0.35f
                    drawCircle(AlertColor.copy(alpha = a), 6.dp.toPx(), pt(along, s * off), style = Stroke(2.5.dp.toPx()))
                }
            }
            else -> {
                drawLine(AlertColor.copy(alpha = 0.55f), pt(r.lowM.toFloat(), 0f), pt(r.highM.toFloat(), 0f), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(AlertColor, 6.dp.toPx(), pt(along, 0f))
            }
        }
    }
    snap.test?.let { t ->
        // The engine's pin for the marked transmitter, drawn just beside the road line so that it does not hide an alert.
        val aside = 11.dp.toPx() / perM
        t.pin?.let { p ->
            drawLine(TestColor, pt(p.lowM.toFloat(), aside), pt(p.highM.toFloat(), aside), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(TestColor, 5.5.dp.toPx(), pt(p.alongM.toFloat(), aside))
        }
        // Its true place: a white ring where it really is.
        t.aheadM?.let { a ->
            if (a in -150..100) drawCircle(Ink, 4.5.dp.toPx(), pt(a.toFloat(), t.rightM?.toFloat() ?: 0f), style = Stroke(2.dp.toPx()))
        }
    }
}
