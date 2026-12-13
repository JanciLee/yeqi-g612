package local.g612.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.*
import local.g612.engine.Limits
import local.g612.engine.Phase
import kotlin.math.PI
import kotlin.math.cos

internal val MineralGradient = Brush.horizontalGradient(listOf(CeladonMist, KaresansuiGold))

@Composable
internal fun BreathingDot(phase: Phase, reconnecting: Boolean) {
    val connecting = phase == Phase.Connecting || reconnecting
    val color = when {
        phase == Phase.Uncertain -> TerracottaRed
        connecting -> CeladonMist
        phase == Phase.Ready -> MossReady
        else -> MossFaint
    }
    val halo = if (phase != Phase.Uncertain && (phase == Phase.Ready || connecting)) {
        rememberInfiniteTransition(label = "连接微光").animateFloat(0f, 1f, infiniteRepeatable(
            tween(if (connecting) 1400 else 3200, easing = Easing { ((1 - cos(PI * it)) / 2).toFloat() }),
            RepeatMode.Reverse), label = "呼吸")
    } else null
    Canvas(Modifier.size(16.dp)) {
        halo?.let { drawCircle(color.copy(alpha = .1f + .25f * it.value), 7.dp.toPx()) }
        drawCircle(color, 3.5.dp.toPx())
    }
}

internal enum class Glyph { Bed, Waves, Device, Locked, Open, Edit, Close, Delete, Arrow }

@Composable
internal fun WabiIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier.size(22.dp), description: String? = null) {
    val path = remember { Path() }
    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun point(horizontal: Int, vertical: Int) = Offset(horizontal * unit, vertical * unit)
        fun line(start: Offset, end: Offset) = drawLine(color, start, end, stroke.width, StrokeCap.Round)
        fun frame(left: Int, top: Int, width: Int, height: Int) = drawRoundRect(color,
            point(left, top), Size(width * unit, height * unit), CornerRadius(2.5f * unit), style = stroke)
        when (glyph) {
            Glyph.Bed -> {
                frame(2, 6, 20, 12)
                line(point(2, 11), point(22, 11)); line(point(12, 6), point(12, 11))
                line(point(4, 18), point(4, 20)); line(point(20, 18), point(20, 20))
            }
            Glyph.Waves -> {
                path.reset()
                for (row in listOf(7, 12, 17)) {
                    path.moveTo(2 * unit, row * unit)
                    path.cubicTo(9 * unit, (row - 7) * unit, 15 * unit, (row + 7) * unit, 22 * unit, row * unit)
                }
                drawPath(path, color, style = stroke)
            }
            Glyph.Device -> {
                frame(5, 2, 14, 20)
                drawCircle(color, 2.6f * unit, point(12, 9), style = stroke)
                line(point(10, 17), point(14, 17))
            }
            Glyph.Locked, Glyph.Open -> {
                frame(4, 10, 16, 11)
                drawArc(color, 180f, 180f, false, point(7, 2), Size(10 * unit, 10 * unit), style = stroke)
                line(point(7, 7), point(7, 10))
                if (glyph == Glyph.Locked) line(point(17, 7), point(17, 10))
                line(point(12, 14), point(12, 17))
            }
            Glyph.Edit -> {
                line(point(3, 21), point(4, 16)); line(point(3, 21), point(8, 20))
                line(point(4, 16), point(17, 3)); line(point(8, 20), point(21, 7))
                line(point(17, 3), point(21, 7)); line(point(14, 6), point(18, 10))
            }
            Glyph.Close -> {
                line(point(5, 5), point(19, 19)); line(point(19, 5), point(5, 19))
            }
            Glyph.Delete -> {
                frame(6, 6, 12, 15); line(point(3, 6), point(21, 6)); line(point(10, 3), point(14, 3))
                line(point(10, 10), point(10, 17)); line(point(14, 10), point(14, 17))
            }
            Glyph.Arrow -> {
                line(point(3, 12), point(21, 12)); line(point(14, 5), point(21, 12)); line(point(14, 19), point(21, 12))
            }
        }
    }
}

@Composable
internal fun FabricSeam(modifier: Modifier) {
    val stitch = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) }
    Canvas(modifier) {
        drawLine(SumiHairline, Offset(center.x, 0f), Offset(center.x, size.height), .75.dp.toPx(), pathEffect = stitch)
    }
}

private fun Path.mountain(width: Float, height: Float, fraction: (Int) -> Float) {
    reset()
    val gap = width / 5f
    var previous = 0f
    repeat(6) { index ->
        val end = gap * index
        val top = height * (1 - fraction(index))
        val middle = end - gap / 2
        if (index == 0) moveTo(0f, top) else cubicTo(middle, previous, middle, top, end, top)
        previous = top
    }
}

@Composable
internal fun PressureMountainCanvas(control: Controller, side: Int) {
    val start = side * 6
    val live = control.observe(side) { it.live.subList(start, start + 6) }
    val goals = control.observe(side) { it.settings.drop(start).take(6) }
    val ceiling = maxOf(7500, live.filterNotNull().maxOrNull() ?: 0, goals.maxOrNull() ?: 0).toFloat()
    val valid = live.all { it != null }
    val animated = if (valid) live.map { animateFloatAsState(requireNotNull(it) / ceiling, tween(420), label = "实测") }
        else emptyList()
    val curve = remember { Path() }
    val fill = remember { Path() }
    val target = remember { Path() }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) }
    val ink = remember { Brush.verticalGradient(listOf(CeladonMist.copy(alpha = .24f), Color.Transparent)) }
    Canvas(Modifier.fillMaxWidth().height(138.dp).padding(horizontal = 8.dp, vertical = 10.dp)) {
        repeat(3) { index ->
            val level = size.height * (index + 1) / 4f
            drawLine(SumiHairline.copy(alpha = .7f), Offset(0f, level), Offset(size.width, level), .5.dp.toPx())
        }
        if (valid) {
            curve.mountain(size.width, size.height) { animated[it].value }
            fill.reset(); fill.addPath(curve)
            fill.lineTo(size.width, size.height); fill.lineTo(0f, size.height); fill.close()
            drawPath(fill, ink)
            drawPath(curve, CeladonMist, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        if (goals.size == 6) {
            target.mountain(size.width, size.height) { goals[it] / ceiling }
            drawPath(target, KaresansuiGold.copy(alpha = .85f), style = Stroke(1.25.dp.toPx(), pathEffect = dash))
        }
        animated.forEachIndexed { index, value ->
            val node = Offset(size.width * index / 5f, size.height * (1 - value.value))
            drawCircle(SumiSurface, 4.dp.toPx(), node)
            drawCircle(CeladonMist, 2.5.dp.toPx(), node)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(6) { Text("${it + 1}", color = MossFaint, fontSize = 10.sp) }
    }
}

@Composable
internal fun PresetSparklineCanvas(preset: Preset) {
    val line = remember { Path() }
    val groups = remember(preset) { preset.values.chunked(6) }
    Canvas(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 4.dp, vertical = 3.dp)) {
        drawLine(SumiHairline, Offset(0f, center.y), Offset(size.width, center.y), .5.dp.toPx())
        groups.forEachIndexed { index, values ->
            val color = if (index == 1 || preset.scope == Scope.RIGHT) RightSideDot else LeftSideDot
            fun fraction(zone: Int) = ((values[zone] - 1500) / 6000f).coerceIn(0f, 1f)
            line.mountain(size.width, size.height, ::fraction)
            drawPath(line, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            repeat(6) { zone ->
                drawCircle(color, 2.dp.toPx(), Offset(zone * size.width / 5, (1 - fraction(zone)) * size.height))
            }
        }
    }
}

@Composable
internal fun OrientationDiagramCanvas(mapper: ZoneOrientationMapper) {
    Row(Modifier.fillMaxWidth().height(108.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(2) { side ->
            val first = mapper.uiToProtocol(side, 0)
            val last = mapper.uiToProtocol(side, 5)
            val origin = if (first < 6) "原左" else "原右"
            val color = if (first < 6) LeftSideDot else RightSideDot
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.weight(1f).width(74.dp).padding(4.dp)) {
                    val radius = CornerRadius(7.dp.toPx())
                    drawRoundRect(SumiElevated, cornerRadius = radius)
                    drawRoundRect(color.copy(alpha = .46f), cornerRadius = radius, style = Stroke(.75.dp.toPx()))
                    drawRoundRect(color.copy(alpha = .28f), Offset(size.width * .25f, 5.dp.toPx()),
                        Size(size.width * .5f, 7.dp.toPx()), CornerRadius(3.dp.toPx()))
                    val start = 16.dp.toPx()
                    val gap = (size.height - start - 5.dp.toPx()) / 6
                    repeat(6) { index ->
                        val depth = mapper.uiToProtocol(side, index) % 6
                        drawRoundRect(color.copy(alpha = .09f + depth * .045f), Offset(5.dp.toPx(), start + index * gap),
                            Size(size.width - 10.dp.toPx(), gap * .78f), CornerRadius(2.dp.toPx()))
                    }
                    val direction = if (first < last) 1f else -1f
                    val tail = Offset(center.x, start + gap * if (direction > 0) .5f else 5.5f)
                    val tip = tail + Offset(0f, gap * 5 * direction)
                    drawLine(color, tail, tip, 1.35.dp.toPx())
                    for (offset in listOf(-1, 1)) {
                        drawLine(color, tip, tip + Offset(offset * 5.dp.toPx(), -direction * 5.dp.toPx()), 1.35.dp.toPx())
                    }
                }
                Text("${if (side == 0) "左席" else "右席"} · $origin ${first % 6 + 1}→${last % 6 + 1}",
                    color = color, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun LimitsRuler(limits: Limits) {
    Canvas(Modifier.fillMaxWidth().height(18.dp).padding(horizontal = 4.dp)) {
        fun position(value: Int) = Offset(size.width * (value - 1500) / 6000f, center.y)
        drawLine(SumiTrack, position(1500), position(7500), 5.dp.toPx(), StrokeCap.Round)
        drawLine(MineralGradient, position(limits.low), position(limits.high), 5.dp.toPx(), StrokeCap.Round)
        for (value in 1500..7500 step 500) drawCircle(SumiSurface, 1.dp.toPx(), position(value))
        drawCircle(SumiSurface, 5.5.dp.toPx(), position(limits.low))
        drawCircle(CeladonMist, 4.dp.toPx(), position(limits.low))
        drawCircle(SumiSurface, 5.5.dp.toPx(), position(limits.high))
        drawCircle(KaresansuiGold, 4.dp.toPx(), position(limits.high))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Note("1500", MossFaint); Note("4500", MossFaint); Note("7500 Pa", MossFaint)
    }
}
