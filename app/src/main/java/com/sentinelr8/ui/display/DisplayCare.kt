package com.sentinelr8.ui.display

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sentinelr8.domain.model.NightMode
import com.sentinelr8.domain.model.SentinelHudState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** What the display should do right now. */
data class DisplayCareState(
    val night: Boolean = false,
    /** A strong alert is live (or cleared less than [DisplayCarePolicy.BOOST_HOLD_MS] ago) and boost is on. */
    val boost: Boolean = false,
    /** Unit burn-in offset, (0, 0) when the shift is off. */
    val shift: Pair<Int, Int> = 0 to 0
)

@Composable
fun rememberDisplayCare(hudState: SentinelHudState): DisplayCareState {
    val settings = hudState.settings
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val needsClock = settings.nightMode == NightMode.AUTO || settings.burnInShiftEnabled
    LaunchedEffect(needsClock) {
        while (needsClock) {
            now = System.currentTimeMillis()
            delay(CLOCK_TICK_MS)
        }
    }
    val night = DisplayCarePolicy.isNight(settings.nightMode, hudState.currentLatitude, hudState.currentLongitude, now)

    val strong = settings.alertBrightnessBoost && hudState.isScanning && DisplayCarePolicy.isStrongAlert(hudState.topThreat)
    var boost by remember { mutableStateOf(false) }
    LaunchedEffect(strong) {
        if (strong) {
            boost = true
        } else if (boost) {
            delay(DisplayCarePolicy.BOOST_HOLD_MS)
            boost = false
        }
    }

    val shift = if (settings.burnInShiftEnabled && hudState.isScanning) DisplayCarePolicy.shiftAt(now) else 0 to 0
    return DisplayCareState(night = night, boost = boost && settings.alertBrightnessBoost, shift = shift)
}

/**
 * Applies the burn-in shift and, at night, an amber multiply tint: whites turn amber, black stays
 * black, alert reds stay red. The tint is darker unless an alert boost is lifting it.
 */
fun Modifier.displayCare(state: DisplayCareState, shiftRadius: Dp = SHIFT_RADIUS): Modifier {
    var result = this
    if (state.shift != (0 to 0)) {
        result = result.offset {
            val r = shiftRadius.toPx()
            IntOffset((state.shift.first * r).roundToInt(), (state.shift.second * r).roundToInt())
        }
    }
    if (state.night) {
        val tint = if (state.boost) NIGHT_TINT_BOOSTED else NIGHT_TINT
        result = result
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(tint, blendMode = BlendMode.Multiply)
            }
    }
    return result
}

private const val CLOCK_TICK_MS = 15_000L
private val SHIFT_RADIUS = 2.dp
/** About 55% brightness, warm: whites become a soft amber. */
private val NIGHT_TINT = Color(0xFF9C6A34)
private val NIGHT_TINT_BOOSTED = Color(0xFFFFB45A)
