package com.sentinelr8.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.ThreatCategory

object SentinelColors {
    val PitchBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF0D1117)
    val ElevatedCard = Color(0xFF161B22)
    val BorderSubtle = Color(0xFF262D36)
    val BorderActive = Color(0xFF3B4452)

    val PatrolCrimson = Color(0xFFFF2A3B)
    val PatrolCrimsonDim = Color(0xFF4A0D14)
    val RouterAmber = Color(0xFFFFB020)
    val RouterAmberDim = Color(0xFF452E06)
    val FixedAlprCyan = Color(0xFF00E5FF)
    val FixedAlprCyanDim = Color(0xFF053840)
    val CrowdBlue = Color(0xFF3B82F6)
    val CrowdBlueDim = Color(0xFF0F264A)
    val CustomPurple = Color(0xFFA855F7)
    val CustomPurpleDim = Color(0xFF2E1447)
    val RadarBandMagenta = Color(0xFFFF3DF0)
    val RadarBandMagentaDim = Color(0xFF2D0A2A)
    /** Police aircraft (ADS-B): a violet clearly apart from CustomPurple and the radar magenta. */
    val AviationViolet = Color(0xFFB794F6)
    val AviationVioletDim = Color(0xFF241A3D)

    val ArmedGreen = Color(0xFF22C55E)
    val ArmedGreenDim = Color(0xFF09361B)

    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFFD1D5DB)
    val TextMuted = Color(0xFF9CA3AF)
    val TextDim = Color(0xFF6B7280)
}

fun ThreatCategory.accentColor(): Color = when (this) {
    ThreatCategory.MOBILE_PATROL_BLE -> SentinelColors.PatrolCrimson
    ThreatCategory.MOBILE_PATROL_ROUTER -> SentinelColors.RouterAmber
    ThreatCategory.FIXED_ALPR -> SentinelColors.FixedAlprCyan
    ThreatCategory.CROWD_POLICE -> SentinelColors.CrowdBlue
    ThreatCategory.RADAR_BAND -> SentinelColors.RadarBandMagenta
    ThreatCategory.POLICE_AIRCRAFT -> SentinelColors.AviationViolet
    ThreatCategory.CUSTOM -> SentinelColors.CustomPurple
}

fun ThreatCategory.dimBackgroundColor(): Color = when (this) {
    ThreatCategory.MOBILE_PATROL_BLE -> SentinelColors.PatrolCrimsonDim
    ThreatCategory.MOBILE_PATROL_ROUTER -> SentinelColors.RouterAmberDim
    ThreatCategory.FIXED_ALPR -> SentinelColors.FixedAlprCyanDim
    ThreatCategory.CROWD_POLICE -> SentinelColors.CrowdBlueDim
    ThreatCategory.RADAR_BAND -> SentinelColors.RadarBandMagentaDim
    ThreatCategory.POLICE_AIRCRAFT -> SentinelColors.AviationVioletDim
    ThreatCategory.CUSTOM -> SentinelColors.CustomPurpleDim
}

fun ThreatCategory.shortLabel(): String = when (this) {
    ThreatCategory.MOBILE_PATROL_BLE -> "PATROL BLE"
    ThreatCategory.MOBILE_PATROL_ROUTER -> "PATROL ROUTER"
    ThreatCategory.FIXED_ALPR -> "FIXED ALPR"
    ThreatCategory.CROWD_POLICE -> "CROWD POLICE"
    ThreatCategory.RADAR_BAND -> "R8 RADAR"
    ThreatCategory.POLICE_AIRCRAFT -> "POLICE AIR"
    ThreatCategory.CUSTOM -> "CUSTOM RF"
}

fun ConfidenceLevel.accentColor(): Color = when (this) {
    ConfidenceLevel.HIGH -> SentinelColors.PatrolCrimson
    ConfidenceLevel.MEDIUM -> SentinelColors.RouterAmber
    ConfidenceLevel.LOW -> SentinelColors.FixedAlprCyan
}

object SentinelTextStyles {
    val SpeedReadout = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Black,
        fontSize = 44.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum"
    )
    val SpeedUnit = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 1.5.sp
    )
    val TelemetryMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum"
    )
    val TelemetryMonoSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum"
    )
    val BannerTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.4.sp
    )
    val PillLabel = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp
    )
}

private val SentinelDarkColorScheme = darkColorScheme(
    primary = SentinelColors.FixedAlprCyan,
    onPrimary = SentinelColors.PitchBlack,
    primaryContainer = SentinelColors.FixedAlprCyanDim,
    onPrimaryContainer = SentinelColors.FixedAlprCyan,
    secondary = SentinelColors.ArmedGreen,
    onSecondary = SentinelColors.PitchBlack,
    secondaryContainer = SentinelColors.ArmedGreenDim,
    onSecondaryContainer = SentinelColors.ArmedGreen,
    tertiary = SentinelColors.RouterAmber,
    onTertiary = SentinelColors.PitchBlack,
    error = SentinelColors.PatrolCrimson,
    onError = Color.White,
    errorContainer = SentinelColors.PatrolCrimsonDim,
    onErrorContainer = SentinelColors.PatrolCrimson,
    background = SentinelColors.PitchBlack,
    onBackground = SentinelColors.TextPrimary,
    surface = SentinelColors.SurfaceDark,
    onSurface = SentinelColors.TextPrimary,
    surfaceVariant = SentinelColors.ElevatedCard,
    onSurfaceVariant = SentinelColors.TextMuted,
    outline = SentinelColors.BorderSubtle,
    outlineVariant = SentinelColors.BorderActive
)

private val SentinelTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        letterSpacing = 0.5.sp,
        color = SentinelColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        letterSpacing = 0.3.sp,
        color = SentinelColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        letterSpacing = 0.2.sp,
        color = SentinelColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = SentinelColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        color = SentinelColors.TextMuted
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        color = SentinelColors.TextSecondary
    )
)

@Composable
fun SentinelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SentinelDarkColorScheme,
        typography = SentinelTypography,
        content = content
    )
}
