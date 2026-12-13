package local.g612.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.Scope

@Composable
internal fun Bed(control: Controller, scope: Scope, selected: Int?, switch: (Scope) -> Unit, select: (Int) -> Unit) {
    var chart by rememberSaveable { mutableStateOf(false) }
    ScopePicker(scope, switch)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (chart) "实时压力" else "舒适度档位", fontSize = 19.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        TextButton(onClick = { chart = !chart }) { Text(if (chart) "查看舒适度  ↗" else "查看压力图  ↗") }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (chart) "● 实测 / Pa" else "柔软", color = Moon, fontSize = 13.sp)
        Text(if (chart) "┄ 目标 / Pa" else "设定 / Pa   ·   偏硬", color = Amber, fontSize = 13.sp)
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (scope != Scope.RIGHT) Side(control, 0, selected, chart, select)
        if (scope == Scope.BOTH) VerticalDivider(color = Line)
        if (scope != Scope.LEFT) Side(control, 1, selected, chart, select)
    }
    Text("轻点分区，单次调节 500 Pa  ·  长按不连发", color = Muted, fontSize = 12.sp)
}

@Composable
private fun RowScope.Side(control: Controller, side: Int, selected: Int?, chart: Boolean, select: (Int) -> Unit) {
    val locked = side in control.sides
    val state = control.status
    val zones = (side * 6 until side * 6 + 6).toList()
    Column(Modifier.weight(1f).background(Panel, Round).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (side == 0) "左侧" else "右侧", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { control.toggleSide(side) }, enabled = !control.locked && state.task == null,
                contentPadding = PaddingValues(6.dp)) {
                Icon(Icons.Default.Lock, null, Modifier.size(14.dp), tint = if (locked) Amber else Muted)
                Text(if (locked) " 已锁" else " 锁定", fontSize = 12.sp, color = if (locked) Amber else Muted)
            }
        }
        if (chart) Pressure(zones.map { state.live[it] }, zones.map { state.settings.getOrNull(it) })
        zones.forEach { zone ->
            val goal = state.settings.getOrNull(zone)
            val live = state.live[zone]
            val active = selected == zone && !locked
            val shape = RoundedCornerShape(12.dp)
            Surface(onClick = { select(zone) }, enabled = !control.locked && !locked && state.task == null,
                color = if (active) Amber.copy(alpha = .11f) else Color(0xFF14191F), shape = shape,
                border = if (active) BorderStroke(1.dp, Amber) else null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(control.names[zone], Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (locked) Muted else Ink, fontSize = 14.sp)
                        if (chart) Text("${live ?: "—"} / ", color = Moon, fontSize = 13.sp)
                        Text("${goal ?: "—"}", color = if (locked) Muted else Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (!chart) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(13) { index ->
                            val filled = goal != null && goal >= 1500 + index * 500
                            val color = if (!filled || locked) Line else if (index < 5) Moon else Amber
                            Box(Modifier.weight(1f).height(5.dp).background(color, Round))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pressure(live: List<Int?>, targets: List<Int?>) {
    val ceiling = maxOf(7500, (live + targets).filterNotNull().maxOrNull() ?: 0).toFloat()
    val animated = live.map { animateFloatAsState((it ?: 0) / ceiling, tween(450), label = "pressure") }
    Canvas(Modifier.fillMaxWidth().height(126.dp).padding(9.dp)) {
        val gap = size.width / 5f
        repeat(4) { index ->
            val height = size.height * index / 3f
            drawLine(Line, Offset(0f, height), Offset(size.width, height), 1.dp.toPx())
        }
        fun point(index: Int, fraction: Float) = Offset(index * gap, size.height * (1 - fraction))
        if (live.all { it != null }) {
            val curve = Path()
            animated.forEachIndexed { index, value ->
                val end = point(index, value.value)
                drawLine(Moon.copy(alpha = .18f), end, Offset(end.x, size.height), gap * .46f, StrokeCap.Round)
                if (index == 0) curve.moveTo(end.x, end.y)
                else {
                    val middle = end.x - gap / 2
                    curve.cubicTo(middle, point(index - 1, animated[index - 1].value).y, middle, end.y, end.x, end.y)
                }
                drawCircle(Moon, 3.dp.toPx(), end)
            }
            drawPath(curve, Moon, style = Stroke(2.dp.toPx()))
        }
        if (targets.all { it != null }) {
            val path = Path()
            targets.forEachIndexed { index, value ->
                val point = point(index, value!! / ceiling)
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, Amber, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(6) { Text("${it + 1}", color = Muted, fontSize = 11.sp) }
    }
}
