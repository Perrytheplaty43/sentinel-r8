package com.sentinelr8.ui.dev

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.sentinelr8.engine.diagnostics.ListenerRanger
import com.sentinelr8.engine.location.EndsGuess
import com.sentinelr8.engine.location.SourcePinBoard
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val Ink = Color(0xFFEFEFEF)
private val Dim = Color(0xFF9C9C9C)

/** The lines of a plate under its heading: what is known of where the source is. */
private val Fact = Color(0xFFC9C9C9)
private val Panel = Color(0xFF14171C)
private val Road = Color(0xFF2A2F37)
private val AlertColor = Color(0xFFE76624)
private val TestColor = Color(0xFF00A888)

/** Words about a place kept from an earlier pass, and about a turn-round just found. */
private val Kept = Color(0xFFE8D27A)

/** Behind the small things that float over the map: dark, and a little of the map shows through. */
private val Float = Color(0xE608090C)

/** The stretch of road the map covers: 300 ft behind the car to 800 ft ahead, in metres. */
private const val BEHIND_M = 91.44f
private const val AHEAD_M = 243.84f
private const val SPAN_M = BEHIND_M + AHEAD_M

/** On the upright screen the road runs this far across the map from its left edge, and the small things float over this share of its right. */
private const val ROAD_AT = 0.27f
private const val FLOAT_SHARE = 0.47f

/*
 * The driving screen of the build with the drive recorder: a road map, to scale, of the sources the
 * app is alerting on, and of nothing else. It covers the road from 300 ft behind the car to 800 ft
 * ahead. Everything it draws is orange; the shape says how a place is known: a filled dot is being
 * heard now, a dot inside a white ring is a place measured from timed distances, a diamond is
 * drawn from memory, a faint ring has been passed. The bar through a symbol is the range the place
 * lies in. A thin circle round the car is a timed distance: the source lies somewhere on it. (A timed
 * distance is only known once the source has been passed; before that the plate says how fast the gap closes.)
 *
 * How far along the road a source lies is the engine's measured figure. Where it lies across the
 * road is a guess and is drawn as one, unless it is timed or from memory: a symbol off the road is
 * a guessed side and distance; two signs mirrored across the road mean the source is about that
 * far off on one side or the other.
 *
 * On the upright screen the map is the screen ([SourcePinsStage]): two short lines of status above
 * it (the receiver's cable, the timed replies), and the map itself at full width and all the
 * height there is. The road runs left of the middle, and over the map's right float what the
 * screen hands in (speed, the scan pills) and a plate for each alert. A plate says, always in the
 * same order: how far and which way, what it is, how its place is known, the range, the side and
 * the distance off the road, the timed distance and how fast it shrinks, and ahead or behind by the
 * two receivers. Nothing floats over the road. On the sideways screen, where height is short, the
 * map is a band with the car driving to the right ([SourcePinsMap]) and the words for each alert
 * are rows ([SourcePinsRows]).
 */

/**
 * The upright screen's main element: the status strip and, under it, the map with [corner] and
 * the alert plates floating over its right. Give it all the height that can be spared.
 */
@Composable
fun SourcePinsStage(modifier: Modifier = Modifier, corner: @Composable () -> Unit = {}) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Panel)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusLines(snap, Modifier.weight(1f))
            // The one switch of this screen is only offered while the car stands still.
            if (snap.standing) AskAllButton()
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Panel)
        ) {
            // Nothing is drawn under the floating things: a place further right than the clear part is drawn at its edge.
            RoadMap(snap, upright = true, modifier = Modifier.fillMaxSize().padding(6.dp), roadAt = ROAD_AT, clearTo = 1f - FLOAT_SHARE - 0.01f)
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(maxWidth * FLOAT_SHARE)
                    .fillMaxHeight()
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Float).padding(horizontal = 8.dp, vertical = 6.dp)) { corner() }
                Plates(snap)
                Spacer(Modifier.weight(1f))
                Text(
                    // Short lines: the column is narrow, and a line that wraps pushes the last one off the plate.
                    "dot = heard · faint = passed\nringed dot = timed place\ndiamond = from memory\nbar = range · circle = timed",
                    color = Dim, fontSize = 9.sp, lineHeight = 12.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Float).padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * The map as a band for the sideways screen, with the status lines above it in the same panel.
 * Give it its size; the map takes all the height left under its lines. [upright] draws it
 * heading-up instead, with the road down the middle.
 */
@Composable
fun SourcePinsMap(modifier: Modifier = Modifier, upright: Boolean = true, status: Boolean = !upright) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (status) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusLines(snap, Modifier.weight(1f))
                if (snap.standing) AskAllButton()
                MarkButton(snap)
            }
        }
        RoadMap(snap, upright = upright, modifier = Modifier.fillMaxWidth().weight(1f))
        Text(
            if (upright) "dot = heard now · ringed = timed place\ndiamond = memory · circle = timed distance"
            else "dot = heard now · ringed dot = timed place · diamond = from memory · faint = passed · bar = range · thin circle = timed distance",
            color = Dim, fontSize = 9.sp, lineHeight = 12.sp, maxLines = if (upright) 2 else 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatusLines(snap: SourcePinBoard.Snapshot, modifier: Modifier) {
    // The made-up sources end by themselves after half a minute.
    LaunchedEffect(snap.sample) {
        if (snap.sample) {
            delay(30_000)
            DevPins.sample(false)
        }
    }
    // A long press shows made-up sources, to check the symbols at a standstill; another ends it.
    Column(modifier = modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { DevPins.sample(!DevPins.state.value.sample) }) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The cable to the listening box in the car: off, no cable, connecting, no answer, or live with its readings a minute.
            val router by ListenerLink.status.collectAsStateWithLifecycle()
            Text(router, color = if (router.startsWith("ROUTER: live")) Ink else AlertColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (snap.sample) Text("   SAMPLE DATA", color = AlertColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        // The timed replies: how many were asked for and how many came back, and whether the test that asks every router is on.
        val timed by ListenerRanger.status.collectAsStateWithLifecycle()
        Text(timed, color = if (timed.contains("TEST")) AlertColor else Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Every place on the map hangs on the car's own position: say so when that is rough or missing.
        if (snap.fixNote.isNotEmpty()) Text(snap.fixNote, color = AlertColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        // A turn-round the engine has just found: shown for 20 s, so that one found at an ordinary corner is seen as it happens.
        if (snap.turnAgoS in 0..20) Text("TURNED ROUND ${snap.turnAgoS} s ago", color = Kept, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        // "Ahead?" and "behind?" on the plates come from comparing the two receivers. Said only when, in this car on this drive, they cannot tell.
        snap.endsCheck?.let { c ->
            if (c.standing == EndsGuess.Standing.ALIKE) Text(SourcePinBoard.endsCheckWords(c), color = AlertColor, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * The test switch: with it on, ordinary routers are asked for timed replies too, since sources the app alerts on
 * are too rare to measure the asking on. Off whenever the app starts; offered, and taken, only at a standstill.
 */
@Composable
private fun AskAllButton() {
    val on by ListenerRanger.askAll.collectAsStateWithLifecycle()
    Text(
        text = if (on) "TEST: ASK ALL ON" else "TEST: ASK ALL OFF",
        color = if (on) Color.Black else Dim,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .padding(start = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (on) AlertColor else Road)
            .clickable { ListenerRanger.setAskAll(!on) }
            .padding(horizontal = 8.dp, vertical = 7.dp)
    )
}

/**
 * One plate for each alert: the distance first and large, then what it is, then how its place is
 * known, and under that, always in the same order, the range the place lies in, its side and
 * distance off the road, the timed distance, and ahead or behind by the two receivers. An alert
 * without a place still gets a plate, with whatever is known of it. Nothing when no alert is showing.
 */
@Composable
private fun Plates(snap: SourcePinBoard.Snapshot) {
    val rows = snap.rows.take(3)
    val bare = snap.bare.take(3 - rows.size)
    rows.forEachIndexed { i, r -> Plate(r, full = i < 2) }
    bare.forEachIndexed { i, r -> BarePlate(r, full = rows.size + i < 2) }
    // A snapshot made without rows for its placeless alerts has their names only.
    val named = if (snap.bare.isEmpty()) snap.unplaced.take(3 - rows.size) else emptyList()
    for (label in named) Plate("NO PLACE YET", label, "too few readings to put it on the road", Dim, emptyList(), full = false)
    val more = snap.rows.size + snap.unplaced.size - rows.size - bare.size - named.size
    if (more > 0) Text("+$more more", color = Dim, fontSize = 10.sp, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Float).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
private fun Plate(r: SourcePinBoard.Row, full: Boolean) {
    val title = if (r.tag.isNotEmpty()) "${r.label}  ${r.tag}" else r.label
    val ends = SourcePinBoard.endsWords(r).takeIf { it.isNotEmpty() }
    val timed = SourcePinBoard.timedWords(r).takeIf { it.isNotEmpty() }
    if (r.withYouM > 0) {
        // A source that rides along has no place on the road; ahead or behind is all there is to say of it.
        Plate("WITH YOU?", title, "moves along with you", Ink, listOfNotNull(timed, ends ?: "ahead or behind ?"), full)
        return
    }
    // What the timed distances say the source does goes before how its place is known: a source that moves has no place to speak of.
    val moving = r.timedKind == "ONCOMING" || r.timedKind == "WITH_YOU" || r.timedKind == "MOVING"
    val state = when {
        moving -> SourcePinBoard.timedKindWords(r)
        r.timedPlace -> "TIMED PLACE · it stands still"
        r.remembered -> "FROM MEMORY · ${r.note}"
        r.passed -> "PASSED"
        else -> "HEARD NOW · coming up"
    }
    val stateColor = if (moving) AlertColor else if (r.remembered && !r.timedPlace) Kept else if (r.passed) Dim else Ink
    val more = if (!full) listOfNotNull(timed) else listOfNotNull(
        "range ${rangeShort(r.lowM, r.highM)}",
        sideWords(r),
        timed,
        ends,
        r.note.takeIf { !r.remembered && it.isNotEmpty() }
    )
    Plate(SourcePinBoard.whereWords(r), title, state, stateColor, more, full)
}

/** The plate of an alert that has no place on the road: its timed distance if there is one, and ahead or behind if that is known. */
@Composable
private fun BarePlate(r: SourcePinBoard.Row, full: Boolean) {
    val kind = SourcePinBoard.timedKindWords(r)
    Plate(
        bareBig(r), r.label,
        kind.ifEmpty { "no place on the road yet" }, if (kind.isEmpty()) Dim else AlertColor,
        listOfNotNull(SourcePinBoard.timedWords(r).takeIf { it.isNotEmpty() }, SourcePinBoard.endsWords(r).takeIf { it.isNotEmpty() }),
        full
    )
}

/**
 * The heading of an alert without a place: how fast the gap to it closes if the timed readings say, else ahead
 * or behind by the two receivers, else that there is nothing yet. There is no distance to give: a timed reading
 * only becomes one once the source has been passed.
 */
private fun bareBig(r: SourcePinBoard.Row): String {
    val mph = if (r.closingMps.isNaN() || r.timedAgeS > SourcePinBoard.TIMED_FRESH_S) 0 else (r.closingMps * 2.23694f).roundToInt()
    return when {
        mph >= 3 -> "CLOSING $mph mph"
        mph <= -3 -> "GOING AWAY ${-mph} mph"
        r.ends > 0 -> "AHEAD?"
        r.ends < 0 -> "BEHIND?"
        else -> "NO PLACE YET"
    }
}

@Composable
private fun Plate(big: String, title: String, state: String, stateColor: Color, more: List<String>, full: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Float)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(big, color = AlertColor, fontSize = if (full) 24.sp else 18.sp, lineHeight = if (full) 26.sp else 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(title, color = Ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = if (full) 2 else 1, overflow = TextOverflow.Ellipsis)
        Text(state, color = stateColor, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        for (l in more) Text(l, color = Fact, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A range in the fewest words, feet: "390-600 ft ahead", "45-80 ft behind", "80 ft behind to 180 ft ahead". */
private fun rangeShort(lowM: Int, highM: Int): String = when {
    lowM >= 0 -> "${SourcePinBoard.feet(lowM)}-${SourcePinBoard.feet(highM)} ft ahead"
    highM <= 0 -> "${SourcePinBoard.feet(highM)}-${SourcePinBoard.feet(lowM)} ft behind"
    else -> SourcePinBoard.range(lowM, highM)
}

/** Which side of the road and how far off it, as far as the map knows either. */
private fun sideWords(r: SourcePinBoard.Row): String {
    // A place from timed distances has a measured distance off the road; its side only where the car's path bent.
    if (r.timedPlace) return when {
        r.offM == 0 -> "on or near the road (timed)"
        r.sideSure && r.side != 0 -> "${if (r.side < 0) "LEFT" else "RIGHT"} · ${SourcePinBoard.feet(r.offM)} ft off the road (timed)"
        else -> "${SourcePinBoard.feet(r.offM)} ft off the road (timed) · side ?"
    }
    // A place drawn from memory has a true position across the car's path: there is no guess to word.
    if (r.remembered) return if (r.side != 0) "${if (r.side < 0) "left" else "right"} of straight ahead" else "on the road you drove"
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
    return "$side · $off"
}

/**
 * Words under the map, at full width: the test transmitter and the last message, and with
 * [alerts] a row for each alert on the map (the sideways screen, which has no plates). Nothing
 * when there is nothing to say.
 */
@Composable
fun SourcePinsRows(modifier: Modifier = Modifier, alerts: Boolean = true) {
    if (!DevPins.enabled) return
    val snap by DevPins.state.collectAsStateWithLifecycle()
    val any = alerts && (snap.rows.isNotEmpty() || snap.unplaced.isNotEmpty())
    if (!any && snap.test == null && snap.message.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Panel)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PinRows(snap, alerts)
    }
}

@Composable
private fun MarkButton(snap: SourcePinBoard.Snapshot) {
    Text(
        text = if (snap.marking) "MARKING" else "MARK TEST",
        color = if (snap.canMark) Ink else Dim,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (snap.canMark) Color(0xFF0B4D41) else Road)
            .clickable(enabled = snap.canMark) { DevPins.markHere() }
            .padding(horizontal = 10.dp, vertical = 7.dp)
    )
}

/** With [alerts], one row of words for each alert on the map; then the test transmitter, then the last message. */
@Composable
private fun PinRows(snap: SourcePinBoard.Snapshot, alerts: Boolean) {
    for (r in if (alerts) snap.rows else emptyList()) {
        val tag = if (r.tag.isEmpty()) "" else "${r.tag}  "
        val ends = SourcePinBoard.endsWords(r).let { if (it.isEmpty()) "" else "$it  " }
        val timed = listOf(SourcePinBoard.timedKindWords(r), SourcePinBoard.timedWords(r)).filter { it.isNotEmpty() }.joinToString(" · ").let { if (it.isEmpty()) "" else "$it  " }
        if (r.withYouM > 0) {
            PinRow(
                "WITH YOU?", AlertColor, r.label,
                "$timed$ends${tag}level steady over ${SourcePinBoard.feet(r.withYouM)} ft of driving: it moves along with you${if (ends.isEmpty()) ", ahead or behind" else ""}. No place on the road."
            )
        } else {
            PinRow(
                SourcePinBoard.whereWords(r), AlertColor, r.label,
                "$timed$ends$tag${if (r.timedPlace) "" else if (r.passed) "PASSED  " else if (r.remembered) "FROM MEMORY  " else "HEARD NOW  "}${sideWords(r)}  range ${SourcePinBoard.range(r.lowM, r.highM)}  ${r.note}"
            )
        }
    }
    if (alerts && snap.bare.isNotEmpty()) {
        for (r in snap.bare) {
            val known = listOf(SourcePinBoard.timedKindWords(r), SourcePinBoard.timedWords(r), SourcePinBoard.endsWords(r)).filter { it.isNotEmpty() }.joinToString("  ")
            PinRow(bareBig(r), AlertColor, r.label, known.ifEmpty { "heard, but too few readings to put it on the road" })
        }
    } else if (alerts) {
        for (label in snap.unplaced) PinRow("NO PLACE YET", AlertColor, label, "heard, but too few readings to put it on the road")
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
 * The map itself, to scale: 1,100 ft of road along the long side of the canvas, and the same
 * number of pixels per metre across the road. [upright]: the car's arrow points up, left is left,
 * and the road runs [roadAt] of the way across from the left edge; otherwise the car drives to
 * the right and the left side of the road is towards the top.
 */
@Composable
private fun RoadMap(snap: SourcePinBoard.Snapshot, upright: Boolean, modifier: Modifier, roadAt: Float = 0.5f, clearTo: Float = 1f) {
    BoxWithConstraints(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // A fault in drawing this experimental map must never stop the app, and every alert with it. On
            // 26 December 2026 two such faults half a minute apart kept the app down for 23 minutes: an app that
            // stops twice in a row is not started again until its owner opens it.
            try {
                roadMap(snap, upright, roadAt, clearTo)
            } catch (e: Exception) {
                DevPins.drawFault(e)
            }
        }
        if (upright) {
            val roadX = maxWidth * roadAt
            Text("LEFT", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart))
            Text("RIGHT", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart).offset(x = roadX + 52.dp))
            Text("300 ft behind", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomStart).offset(x = roadX + 14.dp))
            // How far ahead, read off the road: a figure at every second tick, clear of the road line.
            for (ft in listOf(200, 400, 600)) {
                Text(
                    if (ft == 200) "200 ft" else "$ft", color = Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).offset(x = roadX + 14.dp, y = maxHeight * ((AHEAD_M - ft * 0.3048f) / SPAN_M) - 7.dp)
                )
            }
            Text("800", color = Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopStart).offset(x = roadX + 14.dp))
        } else {
            Text("LEFT of road · 300 ft behind", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart))
            Text("RIGHT of road", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomStart))
            Text("800 ft ahead", color = Dim, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd))
            for (ft in listOf(200, 400, 600)) {
                Text(
                    "$ft", color = Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = maxWidth * ((BEHIND_M + ft * 0.3048f) / SPAN_M) - 9.dp, y = 14.dp)
                )
            }
        }
    }
}

/** A diamond outline: the sign of a place drawn from memory. */
private fun DrawScope.diamond(c: Offset, r: Float, color: Color, stroke: Float) {
    drawPath(
        Path().apply {
            moveTo(c.x, c.y - r)
            lineTo(c.x + r, c.y)
            lineTo(c.x, c.y + r)
            lineTo(c.x - r, c.y)
            close()
        },
        color, style = Stroke(stroke)
    )
}

/** The drawing of [RoadMap]. Kept apart so that the canvas can catch whatever goes wrong in it. */
private fun DrawScope.roadMap(snap: SourcePinBoard.Snapshot, upright: Boolean, roadAt: Float, clearTo: Float) {
    val edge = 4.dp.toPx()
    // No room to draw in: the notices above can take the whole column on the sideways screen and leave the map
    // no height. Keeping a point "inside" such a canvas is impossible and stopped the app (five times on 25 and
    // 26 December 2026), so nothing is drawn until there is room again.
    if (size.width <= 2 * edge + 1f || size.height <= 2 * edge + 1f) return
    // The part of the width that nothing floats over: places are kept inside it.
    val right = if (upright) size.width * clearTo.coerceIn(0.3f, 1f) else size.width
    // Places come in metres.
    val perM = (if (upright) size.height else size.width) / SPAN_M
    val car = if (upright) Offset(size.width * roadAt.coerceIn(0.1f, 0.9f), AHEAD_M * perM) else Offset(BEHIND_M * perM, size.height / 2f)
    /** A point given in pixels ahead of the car and pixels to its right. */
    fun rel(aheadPx: Float, rightPx: Float) = if (upright) Offset(car.x + rightPx, car.y - aheadPx) else Offset(car.x + aheadPx, car.y + rightPx)
    /** A place given in metres ahead of the car and metres to its right, kept inside the canvas. */
    fun pt(aheadM: Float, rightM: Float): Offset {
        val o = rel(aheadM.coerceIn(-BEHIND_M, AHEAD_M) * perM, rightM * perM)
        return Offset(o.x.coerceIn(edge, maxOf(edge + 1f, right - edge)), o.y.coerceIn(edge, size.height - edge))
    }
    val half = 5.dp.toPx()
    // The road, with a tick every 100 ft along it (a longer one where a figure stands), and a faint line every 100 ft off it on each side.
    if (upright) drawRoundRect(Road, Offset(car.x - half, 0f), Size(2 * half, size.height), CornerRadius(half))
    else drawRoundRect(Road, Offset(0f, car.y - half), Size(size.width, 2 * half), CornerRadius(half))
    for (ft in listOf(-200, -100, 100, 200, 300, 400, 500, 600, 700)) {
        val c = rel(ft * 0.3048f * perM, 0f)
        val figure = ft == 200 || ft == 400 || ft == 600
        val reach = if (figure) half + 5.dp.toPx() else half
        drawLine(if (figure) Dim.copy(alpha = 0.7f) else Panel, if (upright) Offset(c.x - reach, c.y) else Offset(c.x, c.y - reach), if (upright) Offset(c.x + reach, c.y) else Offset(c.x, c.y + reach), 1.5.dp.toPx())
    }
    for (s in listOf(-1f, 1f)) {
        // The room on that side of the road: the road need not run down the middle.
        val room = (if (upright) (if (s < 0f) car.x else right - car.x) else size.height / 2f) - edge
        for (k in 1..8) {
            val off = k * 30.48f
            if (off * perM >= room) break
            drawLine(Road.copy(alpha = 0.55f), pt(-BEHIND_M, s * off), pt(AHEAD_M, s * off), 1.dp.toPx())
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
    // The timed distance to an alert: a thin circle round the car, on which the source lies. Broken while the source has no place.
    for (r in snap.rows + snap.bare) {
        if (r.timedM <= 0) continue
        val rad = r.timedM * perM
        if (rad < 12.dp.toPx()) continue
        drawCircle(
            AlertColor.copy(alpha = if (r.placed) 0.4f else 0.85f), rad, car,
            style = Stroke(1.5.dp.toPx(), pathEffect = if (r.placed) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        )
    }
    // An alert that is showing and has neither a place nor a timed distance: a broken ring round the car.
    if (snap.unplaced.isNotEmpty() && snap.bare.none { it.timedM > 0 }) {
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
        /** An alert at a point: a dot in a white ring for a timed place, a ring once passed, a diamond from memory, a filled dot while it is heard. */
        fun sign(at: Offset, alpha: Float = 1f) {
            when {
                r.timedPlace -> {
                    val a = alpha * (if (r.passed) 0.6f else 1f)
                    drawCircle(AlertColor.copy(alpha = a), 7.dp.toPx(), at)
                    drawCircle(Ink.copy(alpha = a), 10.5.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                }
                r.remembered -> {
                    diamond(at, 9.dp.toPx(), AlertColor, 3.dp.toPx())
                    drawCircle(AlertColor, 2.dp.toPx(), at)
                }
                r.passed -> drawCircle(AlertColor.copy(alpha = 0.7f), 6.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
                else -> drawCircle(AlertColor, 7.dp.toPx(), at)
            }
        }
        when {
            r.side != 0 && r.sideSure -> {
                drawLine(AlertColor.copy(alpha = 0.55f), pt(r.lowM.toFloat(), r.side * off), pt(r.highM.toFloat(), r.side * off), 3.dp.toPx(), StrokeCap.Round)
                sign(pt(along, r.side * off))
            }
            // A measured distance off the road, the side not known: the same sign on both sides.
            off > 0f && r.timedPlace -> {
                drawLine(AlertColor.copy(alpha = 0.4f), pt(r.lowM.toFloat(), 0f), pt(r.highM.toFloat(), 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(AlertColor.copy(alpha = 0.25f), pt(along, -off), pt(along, off), 2.dp.toPx())
                for (sd in listOf(-1, 1)) sign(pt(along, sd * off), 0.8f)
            }
            off > 0f && !r.remembered -> {
                drawLine(AlertColor.copy(alpha = 0.4f), pt(r.lowM.toFloat(), 0f), pt(r.highM.toFloat(), 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(AlertColor.copy(alpha = 0.25f), pt(along, -off), pt(along, off), 2.dp.toPx())
                for (sd in listOf(-1, 1)) {
                    val a = (if (r.side == sd) 1f else if (r.side == 0) 0.75f else 0.35f) * (if (r.passed) 0.6f else 1f)
                    drawCircle(AlertColor.copy(alpha = a), 6.dp.toPx(), pt(along, sd * off), style = Stroke(2.5.dp.toPx()))
                }
            }
            else -> {
                drawLine(AlertColor.copy(alpha = 0.55f), pt(r.lowM.toFloat(), 0f), pt(r.highM.toFloat(), 0f), 3.dp.toPx(), StrokeCap.Round)
                sign(pt(along, 0f))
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
            if (a.toFloat() in -BEHIND_M..AHEAD_M) drawCircle(Ink, 4.5.dp.toPx(), pt(a.toFloat(), t.rightM?.toFloat() ?: 0f), style = Stroke(2.dp.toPx()))
        }
    }
}
