package com.sentinelr8.ui.dev

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
 * Crude developer panel: where the placing engine puts each heard source along the road,
 * relative to the car. Shown only in the build with the drive recorder. The strip runs from
 * 500 ft behind the car (left) to 300 ft ahead (right). Orange is a source the app is alerting
 * on, green the marked test transmitter (its true place as a tick, the engine's pin as a dot),
 * blue everything else. Every dot is on the road: the engine cannot tell how far off the road
 * a source is, or on which side. [compact] is for the landscape screen, where height is short:
 * one alert row, no scale labels. A tap on the title folds the panel down to its title line and
 * back; that is kept until the app is closed, and is not a stored setting.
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
            Text("${snap.placedNearby} placed nearby", color = Dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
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
        Strip(snap)
        if (!compact) Row {
            Text("500 ft behind", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(0.625f))
            Row(modifier = Modifier.weight(0.375f)) {
                Text("you", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("300 ft ahead", color = Dim, fontSize = 10.sp)
            }
        }
        for (r in if (compact) snap.rows.take(1) else snap.rows) {
            PinRow(SourcePinBoard.where(r.alongM), AlertColor, r.label, "range ${SourcePinBoard.range(r.lowM, r.highM)}  ${r.note}")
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
            Text(detail, color = Dim, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Strip(snap: SourcePinBoard.Snapshot) {
    Canvas(modifier = Modifier.fillMaxWidth().height(38.dp)) {
        val w = size.width
        val mid = size.height / 2f
        // The strip is 800 ft long: 500 ft (152.4 m) behind the car to 300 ft (91.44 m) ahead. Places come in metres.
        fun x(m: Float) = ((m.coerceIn(-152.4f, 91.44f) + 152.4f) / 243.84f) * w
        // The road, with a faint tick every 100 ft.
        drawRoundRect(Road, Offset(0f, mid - 5.dp.toPx()), Size(w, 10.dp.toPx()), CornerRadius(5.dp.toPx()))
        for (ft in listOf(-400f, -300f, -200f, -100f, 100f, 200f)) { val m = ft * 0.3048f; drawLine(Panel, Offset(x(m), mid - 5.dp.toPx()), Offset(x(m), mid + 5.dp.toPx()), 1.5.dp.toPx()) }
        for (d in snap.dots) {
            val c = Other.copy(alpha = if (d.bluetooth) 0.55f else 0.9f)
            drawLine(c.copy(alpha = 0.28f), Offset(x(d.lowM), mid), Offset(x(d.highM), mid), 2.dp.toPx(), StrokeCap.Round)
            drawCircle(c, 2.6.dp.toPx(), Offset(x(d.alongM), mid))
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
            drawLine(AlertColor, Offset(x(r.lowM.toFloat()), mid - 11.dp.toPx()), Offset(x(r.highM.toFloat()), mid - 11.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(AlertColor, 5.5.dp.toPx(), Offset(x(r.alongM.toFloat()), mid - 11.dp.toPx()))
        }
        snap.test?.let { t ->
            t.pin?.let { p ->
                drawLine(TestColor, Offset(x(p.lowM.toFloat()), mid + 11.dp.toPx()), Offset(x(p.highM.toFloat()), mid + 11.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
                drawCircle(TestColor, 5.5.dp.toPx(), Offset(x(p.alongM.toFloat()), mid + 11.dp.toPx()))
            }
            t.aheadM?.let { a ->
                if (a in -150..100) drawLine(Ink, Offset(x(a.toFloat()), mid + 3.dp.toPx()), Offset(x(a.toFloat()), size.height), 2.5.dp.toPx())
            }
        }
    }
}
