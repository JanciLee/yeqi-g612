package local.g612.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.Scope
import local.g612.engine.Phase
import local.g612.transport.Device

internal fun label(zone: Int) = (if (zone < 6) "左" else "右") + (zone % 6 + 1)

@Composable
fun NightApp(control: Controller, access: (Device?) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var scope by rememberSaveable { mutableStateOf(Scope.BOTH) }
    val busy = control.observe { it.task != null }
    val margin = if (LocalConfiguration.current.screenWidthDp < 360) 14.dp else 18.dp
    val switch: (Scope) -> Unit = { scope = it; selected = null }
    MaterialTheme(colorScheme = WabiColorScheme, typography = WabiTypography) {
        Scaffold(containerColor = SumiBg, topBar = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = margin)) {
                TopBar(control, busy) { page = 2 }
            }
        }, bottomBar = {
            Column(Modifier.fillMaxWidth().background(SumiBg).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (busy) {
                    Execution(control)
                } else {
                    Column(Modifier.widthIn(max = 560.dp)) {
                        if (control.locked) Unlock(control)
                        else ThumbDock(control, selected, page == 0) { selected = null }
                    }
                    Navigation(page) { page = it }
                }
            }
        }) { padding ->
            key(page) {
                Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                        .padding(horizontal = margin, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        when (page) {
                            0 -> Bed(control, scope, selected, switch) { selected = it }
                            1 -> Scenes(control, scope, switch)
                            else -> Devices(control, access)
                        }
                    }
                    if (control.locked && !busy) Spacer(Modifier.matchParentSize().background(LockedVeil))
                }
            }
        }
        if (!busy && !control.locked) control.preview?.let { DifferenceSheet(control, it) }
    }
}

@Composable
internal fun ConnectionBadge(control: Controller, brand: Boolean = false) {
    val phase = control.observe { it.phase }
    val reconnecting = control.observe { it.reconnecting }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BreathingDot(phase, reconnecting)
        val status = if (reconnecting) "重连中" else phase.label
        Text(if (brand) "G612 · $status" else status, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (phase == Phase.Uncertain) TerracottaRed else KareMuted)
    }
}

@Composable
private fun TopBar(control: Controller, busy: Boolean, devices: () -> Unit) {
    val tint = if (control.protected) KaresansuiGold else KareMuted
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("夜栖", style = WabiTypography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Spacer(Modifier.size(.75.dp, 14.dp).background(SumiHairline))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(40.dp).clip(PillShape).clickable(onClick = devices),
            contentAlignment = Alignment.CenterStart) { ConnectionBadge(control, brand = true) }
        Box(Modifier.height(42.dp).clip(PillShape).clickable(enabled = !busy && !control.locked,
            role = Role.Button, onClick = control::toggleProtection), contentAlignment = Alignment.Center) {
            Row(Modifier.height(34.dp).background(if (control.protected) GoldTint else Color.Transparent, PillShape)
                .border(.75.dp, if (control.protected) tint else SumiHairline, PillShape).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                WabiIcon(if (control.locked) Glyph.Locked else Glyph.Open, tint, Modifier.size(15.dp))
                Text(when { control.locked -> "已上锁"; control.protected -> "强锁已开"; else -> "宠物锁" },
                    color = tint, fontSize = 12.sp)
            }
        }
    }
    Text(control.observe { it.message }, Modifier.fillMaxWidth().clickable(onClick = devices).padding(bottom = 8.dp),
        color = if (control.observe { it.phase == Phase.Uncertain }) TerracottaRed else KareMuted,
        style = WabiTypography.bodySmall)
    HorizontalDivider(thickness = .5.dp, color = SumiHairline.copy(alpha = .6f))
}

@Composable
private fun Navigation(page: Int, navigate: (Int) -> Unit) {
    HorizontalDivider(thickness = .5.dp, color = SumiHairline)
    Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(62.dp)) {
        listOf("床席" to Glyph.Bed, "预设" to Glyph.Waves, "设备" to Glyph.Device).forEachIndexed { index, item ->
            val active = page == index
            val color = if (active) KaresansuiGold else KareMuted
            Column(Modifier.weight(1f).fillMaxHeight().semantics { selected = active }
                .clickable(role = Role.Tab) { navigate(index) }, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                WabiIcon(item.second, color)
                Text(item.first, color = color, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 1.sp)
                Spacer(Modifier.size(4.dp).background(if (active) color else Color.Transparent, PillShape))
            }
        }
    }
}

@Composable
private fun Execution(control: Controller) {
    val task = control.observe { it.task } ?: return
    val done = control.observe { it.done }
    WabiCard(shape = DockShape, border = BorderStroke(1.dp, TerracottaRed.copy(alpha = .45f)), gap = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("本批已确认  $done / ${task.steps.size} 步")
            Box(Modifier.weight(1f)) { Progress(done.toFloat() / task.steps.size) }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).background(TerracottaRed)
            .clickable(role = Role.Button, onClick = control::stop), contentAlignment = Alignment.Center) {
            Text("停止后续调节", color = WashiInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
        }
        Text("将立即停止后续步骤，当前一步可能继续完成", color = KareMuted, fontSize = 11.sp)
    }
}

@Composable
private fun Unlock(control: Controller) {
    var progress by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        WabiCard(padding = 16.dp, border = BorderStroke(.75.dp, KaresansuiGold.copy(alpha = .35f))) {
            Text("向右滑至尽头解锁  ·  闲置 30 秒回锁", color = KaresansuiGold, fontSize = 12.sp, letterSpacing = .5.sp)
            Box(Modifier.fillMaxWidth().height(54.dp).clip(PillShape).background(SumiTrack).border(Hairline, PillShape)
                .pointerInput(control) {
                    var fromLeft = false
                    detectHorizontalDragGestures(
                        onDragStart = { fromLeft = it.x < size.width * .25f },
                        onDragCancel = { progress = 0f },
                        onDragEnd = {
                            if (fromLeft && progress >= .95f) control.unlock()
                            progress = 0f
                        }
                    ) { change, _ ->
                        if (fromLeft) {
                            change.consume()
                            val radius = 27.dp.toPx()
                            progress = ((change.position.x - radius) / (size.width - 2 * radius).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        }
                    }
                }) {
                Spacer(Modifier.fillMaxHeight().fillMaxWidth(progress).background(GoldTint))
                Text("向右滑动解锁", Modifier.align(Alignment.Center),
                    color = MossFaint.copy(alpha = (1f - progress * 2f).coerceIn(0f, 1f)),
                    fontSize = 12.sp, letterSpacing = 2.sp)
                Box(Modifier.align(BiasAlignment(2f * progress - 1f, 0f)).padding(4.dp).size(46.dp)
                    .background(KaresansuiGold, PillShape), contentAlignment = Alignment.Center) {
                    WabiIcon(Glyph.Arrow, SumiBg)
                }
            }
        }
    }
}

@Composable
private fun ThumbDock(control: Controller, selected: Int?, onBed: Boolean, close: () -> Unit) {
    var lastZone by remember { mutableStateOf(selected) }
    SideEffect { if (selected != null) lastZone = selected }
    AnimatedVisibility(visible = onBed && selected != null,
        enter = fadeIn(tween(400)) + expandVertically(tween(400)),
        exit = fadeOut(tween(400)) + shrinkVertically(tween(400))) {
        (selected ?: lastZone)?.let { Thumb(control, it, onBed && selected != null, close) }
    }
}

@Composable
private fun Thumb(control: Controller, zone: Int, visible: Boolean, close: () -> Unit) {
    var editing by remember(zone) { mutableStateOf(false) }
    val value = control.observe(zone) { it.settings.getOrNull(zone) }
    val seconds = control.observe { it.waitSeconds }
    val enabled = visible && control.observe { it.ready } && seconds == 0 && zone / 6 !in control.sides
    Column(Modifier.fillMaxWidth().background(SumiSurface, DockShape)
        .border(.75.dp, KaresansuiGold.copy(alpha = .35f), DockShape).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${label(zone)} · ${control.names[zone]}", Modifier.weight(1f), fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { editing = true }, enabled = visible, modifier = Modifier.size(40.dp)) {
                WabiIcon(Glyph.Edit, KareMuted, Modifier.size(17.dp), "修改区名")
            }
            if (seconds > 0) Text("请稍候 ${seconds} 秒", color = TerracottaRed, fontSize = 13.sp)
            else Column(horizontalAlignment = Alignment.End) {
                Text("设定 ${value ?: "—"} Pa", color = KaresansuiGold, fontSize = 16.sp)
                control.observe(zone) { it.live[zone] }?.let {
                    Text("实测 $it Pa", color = CeladonMist, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
            IconButton(onClick = close, modifier = Modifier.size(40.dp)) {
                WabiIcon(Glyph.Close, KareMuted, Modifier.size(17.dp), "收起")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(-500, 500).forEach { delta ->
                WabiButton(if (delta < 0) "调柔  − 500" else "调实  + 500",
                    enabled && value != null && value + delta in control.limits.low..control.limits.high,
                    Modifier.weight(1f), tint = if (delta < 0) CeladonMist else KaresansuiGold, height = 52.dp
                ) { control.nudge(zone, delta) }
            }
        }
    }
    if (editing && visible) {
        var name by remember { mutableStateOf(control.names[zone]) }
        AlertDialog(onDismissRequest = { editing = false }, containerColor = SumiSurface, tonalElevation = 0.dp,
            title = { Text("${label(zone)} · 分区名称", style = WabiTypography.titleMedium) },
            text = { WabiInput(name, "留空恢复默认", true) { name = it.take(10) } },
            confirmButton = { TextButton(onClick = { control.rename(zone, name); editing = false }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } })
    }
}
