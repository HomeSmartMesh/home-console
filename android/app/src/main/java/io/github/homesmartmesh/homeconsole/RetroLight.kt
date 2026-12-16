package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.json.JSONObject

internal data class RetroCurve(val master: Int, val left: Int, val middle: Int?, val right: Int) {
    fun json() = JSONObject().put("master", master).put("left", left)
        .put("middle", middle ?: JSONObject.NULL).put("right", right)

    fun shapeAt(position: Float): Float {
        val center = middle
        val shape = if (center == null) {
            left + (right - left) * position
        } else if (position <= 0.5f) {
            left + (center - left) * (2 * position)
        } else {
            center + (right - center) * (2 * position - 1)
        }
        return shape / 100f
    }

    fun outputAt(position: Float) = shapeAt(position) * master / 100f

    fun handle(index: Int) = when (index) {
        0 -> left
        1 -> middle ?: (left + right) / 2
        else -> right
    }

    fun withHandle(index: Int, level: Int): RetroCurve {
        val value = level.coerceIn(0, 100)
        return when (index) {
            0 -> copy(left = value)
            1 -> copy(middle = value)
            else -> copy(right = value)
        }
    }
}

internal data class RetroFixture(
    val id: String,
    val available: Boolean,
    val writable: Boolean,
    val curve: RetroCurve?,
)

private val CurveYellow = Color(0xFFFFD833)
private val CurveInk = Color(0xFF795C16)
private val CurveGrid = Color(0xFFD8E3D8)
private val CurvePaper = Color(0xFFF2F6EE)
private val CurveInset = 22.dp
private val HandleHitRadius = 32.dp

private fun Size.handlePosition(index: Int, inset: Float, curve: RetroCurve): Offset {
    val position = index / 2f
    return Offset(
        inset + (width - 2 * inset) * position,
        height - inset - (height - 2 * inset) * curve.shapeAt(position),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RetroLightTile(fixture: RetroFixture, model: DashboardModel) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf<RetroCurve?>(null) }
    val curve = draft ?: fixture.curve
    val enabled = model.current && fixture.writable && model.lightingPending == null
    LaunchedEffect(model.lightingPending, fixture.curve) {
        if (model.lightingPending == null) draft = null
    }

    fun commit(selection: RetroCurve) {
        if (!enabled || selection == fixture.curve) {
            draft = null
            return
        }
        draft = selection
        model.changeLighting("light", fixture.id, "curve", selection.json(), "Retro light")
    }

    val shape = RoundedCornerShape(11.dp)
    Column(
        Modifier.fillMaxWidth().revealOnExpand(expanded).clip(shape).border(1.dp, CurveGrid, shape)
            .background(if (expanded) CurvePaper else Color.Transparent).padding(horizontal = 8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide brightness curve" else "Show brightness curve") {
                        expanded = !expanded
                    },
                verticalArrangement = Arrangement.Center,
            ) {
                Text(if (expanded) "Retro light  −" else "Retro light  +", style = MaterialTheme.typography.titleSmall)
                if (!fixture.available || !model.current) {
                    Text("Unavailable", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (curve != null) {
                val colors = SliderDefaults.colors(thumbColor = CurveYellow, activeTrackColor = CurveYellow,
                    inactiveTrackColor = CurveGrid)
                Slider(
                    value = curve.master.toFloat(),
                    onValueChange = { draft = curve.copy(master = it.roundToInt()) },
                    onValueChangeFinished = { draft?.let(::commit) },
                    valueRange = 1f..100f,
                    enabled = enabled,
                    colors = colors,
                    track = { SliderDefaults.Track(sliderState = it, modifier = Modifier.height(6.dp),
                        colors = colors, enabled = enabled, drawStopIndicator = null, thumbTrackGapSize = 2.dp) },
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Retro light master brightness" },
                )
                Text("${curve.master}%", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (expanded && curve != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Curve shape", style = MaterialTheme.typography.titleSmall)
                Text(if (curve.middle == null) "2 points" else "3 points", style = MaterialTheme.typography.labelMedium)
            }
            RetroCurveCanvas(curve, enabled, preview = { draft = it }, commit = ::commit)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Left edge", style = MaterialTheme.typography.labelSmall)
                Text("Center", style = MaterialTheme.typography.labelSmall)
                Text("Right edge", style = MaterialTheme.typography.labelSmall)
            }
            Canvas(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp))
                .semantics { contentDescription = "Simulated light gradient" }) {
                val stops = (0..7).map { index ->
                    lerp(Color(0xFF252F29), Color(0xFFFFD57A), curve.outputAt(index / 7f))
                }
                drawRect(Brush.horizontalGradient(stops))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x450D1913))))
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                if (curve.middle == null) {
                    Text("Drag the middle point to shape the center", Modifier.align(Alignment.CenterStart),
                        style = MaterialTheme.typography.labelSmall)
                } else {
                    TextButton(onClick = { commit(curve.copy(middle = null)) }, enabled = enabled,
                        modifier = Modifier.align(Alignment.CenterEnd)) {
                        Text("Reset midpoint")
                    }
                }
            }
        }
    }
}

@Composable
private fun RetroCurveCanvas(
    curve: RetroCurve,
    enabled: Boolean,
    preview: (RetroCurve?) -> Unit,
    commit: (RetroCurve) -> Unit,
) {
    val latest by rememberUpdatedState(curve)
    val showDraft by rememberUpdatedState(preview)
    val send by rememberUpdatedState(commit)
    val actions = if (enabled) (0..2).flatMap { index ->
        val label = listOf("left edge", "midpoint", "right edge")[index]
        listOf(-5, 5).map { difference ->
            CustomAccessibilityAction(if (difference > 0) "Raise $label" else "Lower $label") {
                send(latest.withHandle(index, latest.handle(index) + difference))
                true
            }
        }
    } else emptyList()

    Canvas(
        Modifier.fillMaxWidth().height(166.dp).clip(RoundedCornerShape(10.dp))
            .border(1.dp, CurveGrid, RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = "Brightness curve"
                customActions = actions
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    // Reserve handle drags before the surrounding Lights scroll handles movement.
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    val initial = latest
                    val inset = CurveInset.toPx()
                    val bounds = Size(size.width.toFloat(), size.height.toFloat())
                    val height = bounds.height - 2 * inset
                    if (height <= 0f) return@awaitEachGesture
                    fun distance(index: Int) =
                        (down.position - bounds.handlePosition(index, inset, initial)).getDistance()

                    val handle = (0..2).minBy(::distance)
                    if (distance(handle) > HandleHitRadius.toPx()) return@awaitEachGesture

                    down.consume()
                    var committed = false
                    try {
                        showDraft(initial.withHandle(handle, initial.handle(handle)))
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            val delta = (down.position.y - change.position.y) / height
                            val next = initial.withHandle(handle, initial.handle(handle) + (delta * 100).roundToInt())
                            change.consume()
                            if (!change.pressed) {
                                send(next)
                                committed = true
                                break
                            }
                            showDraft(next)
                        }
                    } finally {
                        if (!committed) showDraft(null)
                    }
                }
            },
    ) {
        val space = CurveInset.toPx()
        val bottom = size.height - space
        val height = bottom - space
        fun x(position: Float) = space + (size.width - 2 * space) * position
        fun y(position: Float) = bottom - height * curve.shapeAt(position)
        for (index in 0..4) {
            val row = bottom - height * index / 4
            drawLine(CurveGrid, Offset(x(0f), row), Offset(x(1f), row), strokeWidth = 1.dp.toPx())
        }
        val points = listOf(0f, 0.5f, 1f)
        for (point in points) drawLine(CurveGrid, Offset(x(point), space), Offset(x(point), bottom), strokeWidth = 1.dp.toPx())
        val outline = Path().apply {
            moveTo(x(0f), y(0f))
            lineTo(x(0.5f), y(0.5f))
            lineTo(x(1f), y(1f))
        }
        val fill = Path().apply {
            addPath(outline)
            lineTo(x(1f), bottom)
            lineTo(x(0f), bottom)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(CurveYellow.copy(alpha = 0.48f), CurveYellow.copy(alpha = 0.14f))))
        drawPath(outline, CurveInk, style = Stroke(width = 2.dp.toPx()))
        for (point in points) {
            val center = Offset(x(point), y(point))
            val ghost = point == 0.5f && curve.middle == null
            drawCircle(if (ghost) CurvePaper else CurveYellow, radius = 8.dp.toPx(), center = center)
            drawCircle(CurveInk, radius = 8.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
        }
    }
}
