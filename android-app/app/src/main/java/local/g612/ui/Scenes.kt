package local.g612.ui

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import local.g612.*
import local.g612.engine.Plan

@Composable
internal fun Scenes(control: Controller, scope: Scope, changeScope: (Scope) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val limits = control.limits
    var target by rememberSaveable(limits) { mutableIntStateOf(4000.coerceIn(limits.low, limits.high)) }
    val editable = !control.locked && control.observe { it.task == null }
    val enabled = editable && control.observe { it.ready }
    WabiScopePicker(scope, changeScope)
    WabiCard {
        Eyebrow("基线软硬  ·  ${scope.label}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Firmness.entries.forEach { level ->
                Baseline(level, level.pressure in limits.low..limits.high, enabled) {
                    control.preview(level.targets(scope))
                }
            }
        }
        Note("点选预览，长按 1 秒生效 · 当前可用范围 ${limits.low}–${limits.high} Pa")
    }
    WabiCard {
        Eyebrow("一键齐平  ·  ${scope.label}")
        WabiStepper(target, limits.low, limits.high, editable) { target = it }
        WabiButton("预览齐平至 $target Pa", enabled) { control.preview(scope.zones.associateWith { target }) }
    }
    WabiCard(shape = RoundedCornerShape(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("回溯上一步", style = WabiTypography.titleMedium)
                Note("仅还原上次已确认改动的分区")
            }
            WabiButton("恢复", enabled, Modifier.width(68.dp), shape = PillShape, onClick = control::restore)
        }
    }
    WabiCard {
        Eyebrow("保存当前设定  ·  ${scope.label}")
        WabiInput(name, "预设名称", editable) { name = it.take(20) }
        val exists = control.presets.any { it.name == name.trim() && it.scope == scope }
        WabiButton(if (exists) "覆盖同名预设" else "保存为预设", enabled && name.isNotBlank()) {
            control.save(name, scope)
            name = ""
            focus.clearFocus()
        }
    }
    Eyebrow("我的预设  ·  ${control.presets.size}")
    if (control.presets.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
            Note("尚无自定义预设，调好床席后可留存心境")
        }
    }
    control.presets.forEach { preset ->
        key(preset.name, preset.scope) {
            PresetCard(preset, editable, enabled, { control.delete(preset) }, { control.preview(preset.targets()) })
        }
    }
}

@Composable
private fun RowScope.Baseline(level: Firmness, withinLimits: Boolean, enabled: Boolean, preview: () -> Unit) {
    val (title, caption, color) = when (level) {
        Firmness.SOFT -> Triple("柔", "云端承托", CeladonMist)
        Firmness.MEDIUM -> Triple("衡", "自然贴合", WashiInk.copy(alpha = .45f))
        Firmness.HARD -> Triple("实", "稳固护脊", KaresansuiGold)
    }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.weight(1f).heightIn(min = 104.dp).alpha(if (withinLimits) 1f else .38f)
        .clip(shape).background(SumiElevated).border(Hairline, shape)
        .clickable(enabled = enabled && withinLimits, role = Role.Button, onClick = preview),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
        Spacer(Modifier.size((14 + level.ordinal * 10).dp, 2.dp).background(color, PillShape))
        Text(title, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Light)
        Text("${level.pressure} Pa", fontSize = 13.sp, color = KaresansuiGold)
        Text(caption, fontSize = 11.sp, lineHeight = 15.sp, color = MossFaint)
    }
}

@Composable
private fun PresetCard(preset: Preset, editable: Boolean, enabled: Boolean, delete: () -> Unit, preview: () -> Unit) {
    WabiCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(preset.name, Modifier.weight(1f), style = WabiTypography.titleMedium)
            Text(preset.scope.label, Modifier.background(CeladonTint, PillShape).padding(horizontal = 9.dp, vertical = 3.dp),
                color = CeladonMist, fontSize = 12.sp)
            IconButton(onClick = delete, enabled = editable, modifier = Modifier.size(40.dp)) {
                WabiIcon(Glyph.Delete, if (editable) KareMuted else MossFaint, Modifier.size(18.dp), "删除预设")
            }
        }
        PresetSparklineCanvas(preset)
        preset.targets().entries.chunked(6).forEach { entries ->
            val left = entries.first().key < 6
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (left) "左" else "右", fontSize = 11.sp, color = if (left) LeftSideDot else RightSideDot)
                entries.forEach { Text("${it.value}", fontSize = 11.sp, color = MossFaint) }
            }
        }
        WabiButton("预览应用 · ${preset.scope.label}", enabled, filled = false, onClick = preview)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DifferenceSheet(control: Controller, plan: Plan) {
    val count = plan.steps.size
    val zones = remember(plan, control.mapper) { plan.targets.keys.associateBy(control.mapper::uiIndex).toSortedMap() }
    val scope = when {
        zones.keys.all { it < 6 } -> "仅左侧"
        zones.keys.all { it >= 6 } -> "仅右侧"
        else -> "整床"
    }
    ModalBottomSheet(onDismissRequest = control::dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SumiSurface,
        tonalElevation = 0.dp, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { Spacer(Modifier.padding(vertical = 14.dp).size(36.dp, 3.dp).background(SumiHairline, PillShape)) }) {
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).fillMaxWidth()
            .padding(horizontal = 18.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("确认调节 · $scope", fontSize = 20.sp, lineHeight = 26.sp)
            Text("本批 $count 步 · 约 ${(count * 3 + 1) / 2} 秒 · 共 ${plan.total} 步", color = KaresansuiGold)
            if (plan.total > count) Note("分侧分批执行；余下 ${plan.total - count} 步需再次预览确认。")
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                zones.forEach { (zone, channel) ->
                    val value = plan.targets.getValue(channel)
                    val before = plan.baseline[channel]
                    if (before != value) {
                        val next = plan.batch[channel]
                        val tint = when (next) { null -> MossFaint; value -> KaresansuiGold; else -> CeladonMist }
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${label(zone)} · ${control.names[zone]}", Modifier.weight(1f), maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text("$before → ${next ?: value} Pa", color = if (next != null) WashiInk else KareMuted, fontSize = 13.sp)
                            Text(when (next) { null -> "后续"; value -> "本批"; else -> "终值 $value" },
                                Modifier.background(tint.copy(alpha = .1f), PillShape).padding(horizontal = 7.dp, vertical = 2.dp),
                                color = tint, fontSize = 11.sp)
                        }
                        HorizontalDivider(thickness = .5.dp, color = SumiHairline)
                    }
                }
            }
            Note("逐步确认设定，执行前自动留存当前状态以便随时还原。")
            HoldToConfirm(control, plan)
            TextButton(onClick = control::dismiss, modifier = Modifier.fillMaxWidth()) { Text("取消", color = KareMuted) }
        }
    }
}

@Composable
private fun HoldToConfirm(control: Controller, plan: Plan) {
    val remaining = control.observe { it.remaining }
    val wait = control.observe { it.waitSeconds }
    val enough = remaining >= plan.steps.size
    val allowed = enough && wait == 0 && control.observe { it.ready }
    var started by remember(plan) { mutableStateOf<Long?>(null) }
    var progress by remember(plan) { mutableFloatStateOf(0f) }
    LaunchedEffect(started) {
        val start = started ?: return@LaunchedEffect
        while (progress < 1f) withFrameNanos {
            progress = ((SystemClock.uptimeMillis() - start) / 1000f).coerceIn(0f, 1f)
        }
    }
    Box(Modifier.fillMaxWidth().height(56.dp).clip(PillShape)
        .background(if (allowed) SumiElevated else SumiTrack)
        .border(1.dp, when { !allowed -> SumiTrack; started != null -> KaresansuiGold; else -> KaresansuiGold.copy(alpha = .65f) }, PillShape)
        .pointerInput(plan, allowed) {
            if (allowed) detectTapGestures(onPress = {
                started = SystemClock.uptimeMillis()
                try {
                    if (withTimeoutOrNull(1000L) { tryAwaitRelease() } == null) control.confirm(plan)
                } finally {
                    started = null
                    progress = 0f
                }
            }) {}
        }, contentAlignment = Alignment.Center) {
        Spacer(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(progress).background(KaresansuiGold))
        Text(when {
            !enough -> "近期调节频繁 · 剩余 $remaining 步"
            !allowed -> "请稍候 $wait 秒"
            started != null -> "保持按住…"
            else -> "长按 1 秒确认本批"
        }, color = when { !allowed -> KareMuted; progress > .5f -> SumiBg; else -> KaresansuiGold },
            fontWeight = FontWeight.Medium)
    }
}
