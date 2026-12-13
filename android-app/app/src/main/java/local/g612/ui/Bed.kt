package local.g612.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.Scope

@Composable
internal fun Bed(control: Controller, scope: Scope, selected: Int?, switch: (Scope) -> Unit, select: (Int) -> Unit) {
    var chart by rememberSaveable { mutableStateOf(false) }
    WabiScopePicker(scope, switch)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (chart) "实时压力" else "床榻承托", Modifier.weight(1f), letterSpacing = 2.sp)
            Box(Modifier.heightIn(min = 38.dp).clip(PillShape).background(SumiSurface).border(Hairline, PillShape)
                .clickable(role = Role.Button) { chart = !chart }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center) {
                Text(if (chart) "切至舒适度" else "切至压力图", color = KaresansuiGold, fontSize = 13.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Note(if (chart) "● 实测 Pa" else "偏柔", CeladonMist)
            Spacer(Modifier.weight(1f).height(if (chart) .75.dp else 1.5.dp).then(
                if (chart) Modifier.background(SumiHairline) else Modifier.background(MineralGradient, PillShape).graphicsLayer { alpha = .38f }
            ))
            Note(if (chart) "┄ 目标 Pa" else "偏实", KaresansuiGold)
        }
    }
    WabiCard(padding = 12.dp, gap = 4.dp) {
        Spacer(Modifier.height(2.dp))
        Spacer(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(.42f).height(3.dp).background(SumiHairline, PillShape))
        Text("床头", Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp), color = MossFaint,
            fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 3.sp)
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scope != Scope.RIGHT) Side(control, 0, selected, chart, select)
                if (scope != Scope.LEFT) Side(control, 1, selected, chart, select)
            }
            if (scope == Scope.BOTH) FabricSeam(Modifier.matchParentSize())
        }
    }
    Note("轻点分区可单步微调 500 Pa")
}

@Composable
private fun RowScope.Side(control: Controller, side: Int, selected: Int?, chart: Boolean, select: (Int) -> Unit) {
    val locked = side in control.sides
    val editable = !control.locked && control.observe { it.task == null }
    Column(Modifier.weight(1f)) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(5.dp).background(if (side == 0) LeftSideDot else RightSideDot, PillShape))
            Text(if (side == 0) "左席" else "右席", Modifier.weight(1f).padding(start = 6.dp),
                letterSpacing = 2.sp, fontSize = 13.sp)
            Box(Modifier.height(40.dp).clip(PillShape).clickable(enabled = editable, role = Role.Button) {
                control.toggleSide(side)
            }, contentAlignment = Alignment.Center) {
                val color = if (locked) KaresansuiGold else MossFaint
                Row(Modifier.height(28.dp).then(if (locked) Modifier.background(GoldTint, PillShape)
                    .border(.75.dp, color, PillShape) else Modifier).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    WabiIcon(if (locked) Glyph.Locked else Glyph.Open, color, Modifier.size(14.dp))
                    Text(if (locked) "已锁" else "锁定", color = color, fontSize = 12.sp)
                }
            }
        }
        Column(Modifier.graphicsLayer { alpha = if (locked) .44f else 1f }) {
            AnimatedVisibility(chart, enter = expandVertically(tween(420)) + fadeIn(tween(420)),
                exit = shrinkVertically(tween(420)) + fadeOut(tween(420))) {
                Column { PressureMountainCanvas(control, side) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(6) { index ->
                    val zone = side * 6 + index
                    ZonePad(control, zone, chart, selected == zone && !locked, editable && !locked) { select(zone) }
                }
            }
        }
    }
}

private fun padColor(goal: Int?): Color = when {
    goal == null -> SumiElevated
    goal <= 3000 -> CeladonMist.copy(alpha = .04f + .06f * ((goal - 1500) / 1500f).coerceIn(0f, 1f)).compositeOver(SumiElevated)
    goal >= 5000 -> KaresansuiGold.copy(alpha = .05f + .09f * ((goal - 5000) / 2500f).coerceIn(0f, 1f)).compositeOver(SumiElevated)
    else -> Color(0xFF1D1B18)
}

@Composable
private fun ZonePad(control: Controller, zone: Int, chart: Boolean, active: Boolean, enabled: Boolean, select: () -> Unit) {
    val goal = control.observe(zone) { it.settings.getOrNull(zone) }
    val base = padColor(goal)
    val background by animateColorAsState(if (active) GoldTint.compositeOver(base) else base, tween(400), label = "宣纸光晕")
    val border = if (active) BorderStroke(1.dp, KaresansuiGold) else Hairline
    Column(Modifier.fillMaxWidth().clip(PadShape).background(background).border(border, PadShape)
        .semantics { selected = active }.clickable(enabled = enabled, role = Role.Button, onClick = select)
        .animateContentSize(tween(420)).heightIn(min = if (chart) 44.dp else 52.dp)
        .padding(horizontal = if (chart) 7.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(control.names[zone], Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            if (chart) LiveValue(control, zone)
            Text("${goal ?: "—"}", color = KaresansuiGold, maxLines = 1,
                fontSize = if (chart) 13.sp else 14.sp, fontWeight = FontWeight.Medium)
        }
        if (!chart) {
            val fraction = if (goal == null) 0f else (.06f + .94f * ((goal - 1500) / 6000f).coerceIn(0f, 1f))
            Box(Modifier.fillMaxWidth().height(3.dp).background(SumiTrack, PillShape)) {
                Spacer(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MineralGradient, PillShape))
            }
        }
    }
}

@Composable
private fun LiveValue(control: Controller, zone: Int) {
    val value = control.observe(zone) { it.live[zone] }
    Text("${value ?: "—"} / ", color = CeladonMist, maxLines = 1, fontSize = 12.sp)
}
