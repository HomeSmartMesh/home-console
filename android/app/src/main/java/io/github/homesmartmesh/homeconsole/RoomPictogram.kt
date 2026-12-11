package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun RoomPictogram(room: String, size: Dp = 44.dp) {
    val path = when (room) {
        "livingroom" -> "M4 13V9Q4 6 7 6H17Q20 6 20 9V13 M5 18V20 M19 18V20 M3 12Q5 11 6 14H18Q19 11 21 12V17Q21 18 20 18H4Q3 18 3 17Z"
        "bedroom" -> "M3 19V7 M21 19V13Q21 11 19 11H10V17 M3 17H21 M3 11H10 M5 11V9H8V11"
        "office" -> "M4 5H20Q21 5 21 6V15Q21 16 20 16H4Q3 16 3 15V6Q3 5 4 5Z M12 16V20 M8 20H16 M3 13H21"
        "kitchen" -> "M3 10H21 M5 10V17Q5 19 7 19H17Q19 19 19 17V10 M7 10V8H17V10 M10 8V5H14V8 M3 13H5 M19 13H21"
        "hallway" -> "M5 21V4H19V21 M3 21H21 M9 21V8H15V21 M12 8V21"
        "corridor" -> "M3 4L9 8V16L3 20Z M21 4L15 8V16L21 20Z M9 8H15 M9 16H15 M12 13H12.1"
        "toilet" -> "M4 4H10V12H4Z M10 11H20V13Q20 17 15 18V20H8V17Q5 15 5 12 M6 7H8"
        "bathroom" -> "M3 12H21 M5 12V7Q5 4 8 4Q11 4 11 7 M4 12V15Q4 18 7 18H17Q20 18 20 15V12 M7 18L6 20 M17 18L18 20 M10 8H13"
        else -> "M9 17H15 M10 20H14 M9 17V15Q5 12 6 8Q7 4 12 4Q17 4 18 8Q19 12 15 15V17"
    }
    val shade = Brush.linearGradient(listOf(Color(0xFFEDF0E8), Color(0xFFD8E1D6)))
    ControlPictogram(path, Color(0xFF39564A),
        Modifier.size(size).background(shade, RoundedCornerShape(size * (12f / 44f)))
            .padding(size * (8f / 44f)))
}

@Composable
internal fun ControlPictogram(path: String, color: Color, modifier: Modifier) {
    val outline = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(outline, color, style = Stroke(width = 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
