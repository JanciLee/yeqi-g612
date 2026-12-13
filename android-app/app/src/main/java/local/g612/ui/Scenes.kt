package local.g612.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import local.g612.*
import local.g612.engine.Plan

@Composable
internal fun Scenes(control: Controller, scope: Scope, changeScope: (Scope) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    var target by rememberSaveable(control.limits) { mutableIntStateOf(4000.coerceIn(control.limits.low, control.limits.high)) }
    val enabled = control.status.ready && !control.locked
    val editable = !control.locked && control.status.task == null
    ScopePicker(scope, changeScope)
    PanelBox {
        Text("基线软硬度 · ${scope.label}", fontWeight = FontWeight.Bold)
        val limits = control.limits
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Firmness.entries.forEach { level ->
                OutlinedButton(
                    onClick = { control.preview(level.targets(scope)) },
                    enabled = enabled && level.pressure in limits.low..limits.high,
                    modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)
                ) {
                    Text("${level.label} · ${level.pressure} Pa", fontSize = 13.sp)
                }
            }
        }
        Text("点选后预览，长按确认本批。超出软限位 ${limits.low}–${limits.high} Pa 的档位不可选。", color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
    }
    PanelBox {
        Text("一键等压 · ${scope.label}", fontWeight = FontWeight.Bold)
        Stepper(target, control.limits.low, control.limits.high, editable) { target = it }
        Button(onClick = { control.preview(scope.zones.associateWith { target }) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text("预览齐平到 $target Pa")
        }
        OutlinedButton(onClick = control::restore, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("恢复刚才的设置") }
        Text("恢复仅针对上批已确认改动的分区，不受上方范围选择影响。", color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
    }
    PanelBox {
        Text("保存当前设定 · ${scope.label}", fontWeight = FontWeight.Bold)
        OutlinedTextField(value = name, onValueChange = { name = it.take(20) }, modifier = Modifier.fillMaxWidth(),
            enabled = editable, label = { Text("预设名称") }, singleLine = true)
        val exists = control.presets.any { it.name == name.trim() && it.scope == scope }
        Button(onClick = { control.save(name, scope); name = ""; focus.clearFocus() }, enabled = enabled && name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(if (exists) "覆盖同名预设" else "保存为预设")
        }
    }
    Text("我的预设  ·  ${control.presets.size}", color = Muted)
    control.presets.forEach { preset ->
        PanelBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(preset.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(preset.scope.label, color = Moon)
                IconButton(onClick = { control.delete(preset) }, enabled = editable) { Icon(Icons.Default.Delete, "删除预设") }
            }
            preset.targets().entries.chunked(6).forEach { entries ->
                Text((if (entries.first().key < 6) "左  " else "右  ") + entries.joinToString("  ") { it.value.toString() }, color = Muted, fontSize = 13.sp)
            }
            OutlinedButton(onClick = { control.preview(preset.targets()) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text("预览应用 · ${preset.scope.label}")
            }
        }
    }
}

@Composable
internal fun Stepper(value: Int, min: Int, max: Int, enabled: Boolean, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        OutlinedButton(onClick = { change(value - 500) }, enabled = enabled && value > min) { Text("−", fontSize = 21.sp) }
        Text("$value Pa", color = Amber, fontSize = 20.sp)
        OutlinedButton(onClick = { change(value + 500) }, enabled = enabled && value < max) { Text("+", fontSize = 21.sp) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DifferenceSheet(control: Controller, plan: Plan) {
    val state = control.status
    val count = plan.steps.size
    val allowed = state.remaining >= count && state.waitSeconds == 0
    val scope = when {
        plan.targets.keys.all { it < 6 } -> "仅左侧"
        plan.targets.keys.all { it >= 6 } -> "仅右侧"
        else -> "整床"
    }
    ModalBottomSheet(onDismissRequest = control::dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("确认调节  ·  $scope", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("本批 $count 步，约 ${(count * 3 + 1) / 2} 秒  ·  共 ${plan.total} 步", color = Amber)
            if (plan.total > count) Text("分侧分批执行；余下 ${plan.total - count} 步需再次预览确认。", color = Muted)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.targets.toSortedMap().filter { (zone, value) -> plan.baseline[zone] != value }.forEach { (zone, value) ->
                    val next = plan.batch[zone]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${label(zone)} · ${control.names[zone]}", Modifier.weight(1f), fontSize = 14.sp)
                        Text("${plan.baseline[zone]} → ${next ?: value} Pa", color = if (next != null) Ink else Muted)
                        Text(when (next) { null -> "  后续"; value -> "  本批"; else -> "  终值 $value" }, color = Moon, fontSize = 12.sp)
                    }
                }
            }
            Text("每步等待设定回读。执行前保存完整快照。", color = Muted, fontSize = 13.sp)
            var pressed by remember(plan) { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().height(58.dp).clip(Round).background(if (allowed) Amber else Line)
                .pointerInput(plan, allowed) {
                    if (allowed) detectTapGestures(onPress = {
                        pressed = true
                        try {
                            if (withTimeoutOrNull(1000L) { tryAwaitRelease() } == null) control.confirm(plan)
                        } finally { pressed = false }
                    }) {}
                }, contentAlignment = Alignment.Center) {
                Text(when {
                    state.remaining < count -> "冷却额度不足 · 剩余 ${state.remaining} 步"
                    !allowed -> "冷却 ${state.waitSeconds} 秒"
                    pressed -> "保持按住…"
                    else -> "长按 1 秒确认本批"
                }, color = if (allowed) Color.Black else Muted, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = control::dismiss, modifier = Modifier.fillMaxWidth()) { Text("取消") }
        }
    }
}
