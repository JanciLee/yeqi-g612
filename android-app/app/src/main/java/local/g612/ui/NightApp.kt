package local.g612.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.Scope
import local.g612.engine.Phase
import local.g612.transport.Device

internal val Amber = Color(0xFFE8A85A)
internal val Moon = Color(0xFF6B9BD2)
internal val Panel = Color(0xFF0E1116)
internal val Muted = Color(0xFF9CA5AE)
internal val Ink = Color(0xFFE1DDD6)
internal val Line = Color(0xFF252A30)
internal val Round = RoundedCornerShape(20.dp)
internal fun label(zone: Int) = (if (zone < 6) "左" else "右") + (zone % 6 + 1)

@Composable
internal fun PanelBox(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, Round).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
internal fun Choices(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Panel, Round).padding(4.dp)) {
        labels.forEachIndexed { index, text ->
            val active = selected == index
            Surface(onClick = { change(index) }, modifier = Modifier.weight(1f), shape = Round,
                color = if (active) Amber.copy(alpha = .14f) else Color.Transparent) {
                Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                    Text(text, color = if (active) Amber else Muted, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
internal fun ScopePicker(scope: Scope, change: (Scope) -> Unit) {
    Choices(Scope.entries.map { it.label }, scope.ordinal) { change(Scope.entries[it]) }
}

@Composable
fun NightApp(control: Controller, access: (Device?) -> Unit) {
    val colors = darkColorScheme(background = Color.Black, surface = Panel, surfaceContainer = Panel,
        primary = Amber, onPrimary = Color.Black, secondary = Moon, onBackground = Ink, onSurface = Ink,
        onSurfaceVariant = Muted, secondaryContainer = Amber.copy(alpha = .14f), onSecondaryContainer = Amber)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var scope by rememberSaveable { mutableStateOf(Scope.BOTH) }
    val state = control.status
    val busy = state.task != null
    MaterialTheme(colorScheme = colors) {
        Scaffold(containerColor = Color.Black, topBar = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("夜栖", fontWeight = FontWeight.SemiBold, fontSize = 23.sp)
                    TextButton(onClick = { page = 2 }, modifier = Modifier.weight(1f)) {
                        val label = if (state.reconnecting) "重连中…" else state.phase.label
                        Text("G612  ·  $label", color = if (state.phase == Phase.Uncertain) Amber else Moon, maxLines = 1)
                    }
                    FilterChip(selected = control.protected, onClick = control::toggleProtection,
                        enabled = !busy && !control.locked, shape = Round,
                        label = { Text(if (control.locked) "已上锁" else if (control.protected) "强锁已开" else "宠物锁") },
                        leadingIcon = { Icon(Icons.Default.Lock, null, Modifier.size(16.dp)) })
                }
                Text(state.message, color = if (state.phase == Phase.Uncertain) Amber else Muted, fontSize = 13.sp,
                    lineHeight = 18.sp, modifier = Modifier.padding(bottom = 10.dp).clickable { page = 2 })
            }
        }, bottomBar = {
            Column(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding()) {
                when {
                    busy -> Execution(control)
                    control.locked -> Unlock(control)
                    page == 0 && selected != null -> Thumb(control, selected!!) { selected = null }
                }
                if (!busy) NavigationBar(containerColor = Color.Black, windowInsets = WindowInsets(0, 0, 0, 0)) {
                    listOf("床垫" to Icons.Default.Home, "预设" to Icons.AutoMirrored.Filled.List, "设备与设置" to Icons.Default.Settings).forEachIndexed { index, item ->
                        NavigationBarItem(selected = page == index, onClick = { page = index },
                            icon = { Icon(item.second, null) }, label = { Text(item.first) },
                            colors = NavigationBarItemDefaults.colors(selectedTextColor = Amber, unselectedTextColor = Muted))
                    }
                }
            }
        }) { padding ->
            key(page) {
                Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (page) {
                        0 -> Bed(control, scope, selected, { scope = it; selected = null }, { selected = it })
                        1 -> Scenes(control, scope) { scope = it; selected = null }
                        else -> Devices(control, access)
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
        control.preview?.let { DifferenceSheet(control, it) }
    }
}

@Composable
private fun Execution(control: Controller) {
    val state = control.status
    val task = state.task ?: return
    Column(Modifier.fillMaxWidth().background(Panel, Round).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("本批已确认  ${state.done} / ${task.steps.size} 步", fontWeight = FontWeight.Medium)
        LinearProgressIndicator(progress = { state.done.toFloat() / task.steps.size }, modifier = Modifier.fillMaxWidth(), trackColor = Line)
        Button(onClick = control::stop, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF19778))) {
            Text("停止后续调节", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }
        Text("已发出的指令可能仍会生效", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Unlock(control: Controller) {
    var progress by remember { mutableFloatStateOf(0f) }
    PanelBox {
        Text("滑至最右解锁  ·  闲置 30 秒回锁", color = Amber)
        Box(Modifier.fillMaxWidth().height(52.dp).background(Line, Round).pointerInput(Unit) {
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
                    val radius = 26.dp.toPx()
                    progress = ((change.position.x - radius) / (size.width - 2 * radius).coerceAtLeast(1f)).coerceIn(0f, 1f)
                }
            }
        }) {
            Box(Modifier.align(androidx.compose.ui.BiasAlignment(2f * progress - 1f, 0f))
                .size(52.dp).background(Amber, Round), contentAlignment = Alignment.Center) {
                Text("→", fontSize = 24.sp, color = Color.Black)
            }
        }
    }
}

@Composable
private fun Thumb(control: Controller, zone: Int, close: () -> Unit) {
    var editing by remember(zone) { mutableStateOf(false) }
    val state = control.status
    val value = state.settings.getOrNull(zone)
    val enabled = state.ready && state.waitSeconds == 0 && zone / 6 !in control.sides && value != null
    Column(Modifier.fillMaxWidth().background(Panel, Round).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${label(zone)} · ${control.names[zone]}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "修改区名", tint = Muted) }
            Text(if (state.waitSeconds > 0) "冷却 ${state.waitSeconds}s" else "${value ?: "—"} Pa", color = Amber)
            IconButton(onClick = close) { Icon(Icons.Default.Close, "收起") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(-500, 500).forEach { delta ->
                Button(onClick = { control.nudge(zone, delta) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    enabled = enabled && value!! + delta in control.limits.low..control.limits.high,
                    colors = ButtonDefaults.buttonColors(containerColor = if (delta < 0) Moon else Amber)) {
                    Text(if (delta < 0) "− 500 Pa" else "+ 500 Pa", fontSize = 17.sp)
                }
            }
        }
    }
    if (editing) {
        var name by remember { mutableStateOf(control.names[zone]) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("${label(zone)} · 分区名称") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it.take(10) }, singleLine = true, placeholder = { Text("留空恢复默认") }) },
            confirmButton = { TextButton(onClick = { control.rename(zone, name); editing = false }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } })
    }
}
