package io.github.homesmartmesh.homeconsole

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/**
 * Slate theme. Brand colours (accent, tints, surfaces, greys) live here; colours that carry meaning
 * (fresh, stale, lights on, humidity, temperature) stay fixed whatever the theme.
 */
internal object HomeColors {
    val Accent = Color(0xFF3A5878)
    val Tint = Color(0xFFDFE6EE)
    val Inset = Color(0xFFEEF2F6)
    val Screen = Color(0xFFF2F4F6)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF1A2230)
    val Muted = Color(0xFF56606D)
    val Divider = Color(0xFFDEE3E9)
    val Outline = Color(0xFFA3AFBD)
    val Weather = Color(0xFFE7ECF2)

    val Fresh = Color(0xFF12A65B)
    val Stale = Color(0xFF8A8F93)
    val LightOn = Color(0xFFFFD833)
    val Humidity = Color(0xFF246A9B)
    val Temperature = Color(0xFFA5343C)
    val Warning = Color(0xFF90501F)
    val WarningTint = Color(0xFFF9EBDD)
}

internal val ScreenMargin = 16.dp
internal val CardGap = 8.dp
internal val CardPadding = 12.dp
internal val CardShape = RoundedCornerShape(12.dp)
internal val InsetShape = RoundedCornerShape(10.dp)

internal fun homeColorScheme() = lightColorScheme(
    primary = HomeColors.Accent, onPrimary = Color.White,
    primaryContainer = HomeColors.Tint, onPrimaryContainer = HomeColors.Ink,
    secondary = HomeColors.Accent, onSecondary = Color.White,
    secondaryContainer = HomeColors.Tint, onSecondaryContainer = HomeColors.Ink,
    tertiary = HomeColors.Accent, onTertiary = Color.White,
    tertiaryContainer = HomeColors.Tint, onTertiaryContainer = HomeColors.Ink,
    background = HomeColors.Screen, onBackground = HomeColors.Ink,
    surface = HomeColors.Screen, onSurface = HomeColors.Ink,
    surfaceVariant = HomeColors.Inset, onSurfaceVariant = HomeColors.Muted,
    surfaceContainerLowest = HomeColors.Card, surfaceContainerLow = HomeColors.Card,
    surfaceContainer = HomeColors.Card, surfaceContainerHigh = HomeColors.Inset,
    surfaceContainerHighest = HomeColors.Divider,
    outline = HomeColors.Outline, outlineVariant = HomeColors.Divider,
)

/** The one list card: white, 12 dp corners, a light shadow and no outline. */
@Composable
internal fun HomeCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(), shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = HomeColors.Card, contentColor = HomeColors.Ink),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        content = content,
    )
}

/** The one surface for expanded details, inside its card under the header row. */
@Composable
internal fun ExpandedInset(
    modifier: Modifier = Modifier,
    spacing: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().background(HomeColors.Inset, InsetShape).padding(CardPadding),
        verticalArrangement = Arrangement.spacedBy(spacing), content = content,
    )
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 4.dp), color = HomeColors.Muted,
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

private const val ChevronPath = "M7.4 8.6L12 13.2L16.6 8.6L18 10L12 16L6 10Z"

/**
 * The one expand control: a chevron, always the last item of a header row, upside down when open.
 * With [onClick] it is its own 40 dp target; without, the surrounding header handles the tap.
 */
@Composable
internal fun ExpandChevron(expanded: Boolean, modifier: Modifier = Modifier, label: String? = null, onClick: (() -> Unit)? = null) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val outline = remember { PathParser().parsePathString(ChevronPath).toPath() }
    val target = if (onClick != null) {
        modifier.size(40.dp).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label ?: if (expanded) "Hide details" else "Show details" }
    } else {
        modifier.size(24.dp).semantics { hideFromAccessibility() }
    }
    Box(target, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp).rotate(turn)) {
            scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(outline, HomeColors.Muted)
            }
        }
    }
}

/** Something new that nobody has opened yet. */
@Composable
internal fun NewsDot(description: String) = Box(Modifier.padding(start = 5.dp).size(6.dp)
    .background(HomeColors.Accent, CircleShape).semantics { contentDescription = description })

/** Freshness dot placed right after the item it describes: green fresh, grey stale or unknown. */
@Composable
internal fun FreshDot(fresh: Boolean, description: String? = null, modifier: Modifier = Modifier) {
    Box(modifier.size(7.dp).background(if (fresh) HomeColors.Fresh else HomeColors.Stale, CircleShape)
        .semantics { if (description != null) contentDescription = description })
}

/**
 * Number and unit written one way at every size: the unit is about 55 % of the number, muted, on the
 * same baseline after a thin space.
 */
@Composable
internal fun ValueText(
    value: String?,
    unit: String?,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
) {
    val size = style.fontSize.takeIf { it.isSpecified } ?: 16.sp
    val unitSize: TextUnit = maxOf(size.value * 0.55f, 11f).sp
    Text(
        buildAnnotatedString {
            append(value ?: "—")
            if (value != null && unit != null) {
                withStyle(SpanStyle(fontSize = unitSize, color = HomeColors.Muted, fontWeight = FontWeight.Normal)) {
                    append(" $unit")
                }
            }
        },
        modifier, color = color, style = style, fontWeight = fontWeight, maxLines = 1,
    )
}

/**
 * The one switch. Live knobs are raised with a small shadow; a switch the app cannot operate is flat and pale
 * but keeps its on or off position. Yellow means on.
 */
@Composable
internal fun HomeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
) {
    val knob by animateDpAsState(if (checked || thumbContent != null) 24.dp else 16.dp, label = "knob")
    val center by animateDpAsState(if (checked) 36.dp else 16.dp, label = "center")
    val track = when {
        enabled && checked -> HomeColors.LightOn
        enabled -> Color(0xFFE4E7EB)
        checked -> Color(0xFFF4E6A0)
        else -> Color(0xFFEEF0F3)
    }
    val border = when {
        checked -> track
        enabled -> Color(0xFF76808C)
        else -> Color(0xFFD3D8DE)
    }
    val thumb = when {
        enabled && checked -> Color.White
        enabled -> Color(0xFF76808C)
        checked -> Color(0xFFFBFAF4)
        else -> Color(0xFFB6BEC8)
    }
    Box(
        modifier.minimumInteractiveComponentSize()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.requiredSize(52.dp, 32.dp).background(track, CircleShape).border(2.dp, border, CircleShape),
            contentAlignment = Alignment.CenterStart) {
            Box(
                Modifier.offset(x = center - knob / 2)
                    .size(knob)
                    .shadow(if (enabled) 2.dp else 0.dp, CircleShape)
                    .background(thumb, CircleShape),
                contentAlignment = Alignment.Center,
            ) { thumbContent?.invoke() }
        }
    }
}

/** Display name in sentence case; the raw device name stays in the expanded details. */
internal fun displayName(raw: String): String {
    val words = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return raw
    return words.mapIndexed { index, word ->
        val titled = word.length > 1 && word[0].isUpperCase() && word.drop(1).all { !it.isLetter() || it.isLowerCase() }
        val lowered = if (index > 0 && titled) word.lowercase() else word
        if (index == 0) lowered.replaceFirstChar { it.uppercaseChar() } else lowered
    }.joinToString(" ")
}
