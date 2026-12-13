package local.g612.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.engine.Phase
import local.g612.transport.Device

@Composable
internal fun Devices(control: Controller, access: (Device?) -> Unit) {
    val busy = control.observe { it.task != null }
    val enabled = !control.locked && !busy
    Binding(control, enabled, access)
    WabiCard {
        Eyebrow("床垫方向校准")
        if (busy) Note("正在调节，任务结束后才能更改方向。", TerracottaRed)
        val orientation = control.mapper.config
        OrientationDiagramCanvas(control.mapper)
        WabiSwitch("左右镜像互换", orientation.swapSides, enabled) {
            control.changeOrientation(orientation.copy(swapSides = it))
        }
        Note("床头与床尾视角相反或床垫镜像摆放时，左右图线与控制同步互换。")
        HorizontalDivider(thickness = .5.dp, color = SumiHairline)
        WabiSwitch("首尾顺序翻转（床垫倒装）", orientation.reverseHeadFoot, enabled) {
            control.changeOrientation(orientation.copy(reverseHeadFoot = it))
        }
        Note("1–6 区头尾颠倒摆放时，显示与控制按 6–1 区倒序对应。校准本身不会调压。")
    }
    WabiCard {
        Eyebrow("安全软限位")
        val limits = control.limits
        LimitsRuler(limits)
        Text("下限", color = CeladonMist)
        WabiStepper(limits.low, 1500, limits.high - 500, enabled) { control.changeLimits(limits.copy(low = it)) }
        Text("上限", color = KaresansuiGold)
        WabiStepper(limits.high, limits.low + 500, 7500, enabled) { control.changeLimits(limits.copy(high = it)) }
        Note("日常建议 1500–6500 Pa。限制适用于所有目标及恢复步骤，不代表实时气压上限。")
    }
    Diagnostics(control, enabled)
}

@Composable
private fun Binding(control: Controller, enabled: Boolean, access: (Device?) -> Unit) {
    val maintaining = control.observe { it.maintaining }
    val phase = control.observe { it.phase }
    val reconnecting = control.observe { it.reconnecting }
    WabiCard {
        Eyebrow("我的床垫")
        val bound = control.bound
        if (bound != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(bound.name, fontSize = 17.sp, lineHeight = 24.sp)
                    Note(bound.address)
                }
                ConnectionBadge(control)
            }
            if (!maintaining || phase == Phase.Uncertain || reconnecting) {
                WabiButton("重新连接", enabled && phase != Phase.Connecting) { access(bound) }
            }
        } else Note("尚未绑定，扫描后选择你的床垫。")
        if (maintaining || bound != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (maintaining) WabiButton("断开连接", enabled, Modifier.weight(1f),
                    filled = false, onClick = control::disconnect)
                if (bound != null) TextButton(onClick = control::forget, enabled = enabled) {
                    Text("忘记设备", color = if (enabled) KareMuted else MossFaint)
                }
            }
        }
        WabiButton(if (control.scanning) "停止扫描" else "扫描 / 更换床垫", enabled && !maintaining,
            filled = bound == null) { if (control.scanning) control.cancelScan() else access(null) }
        if (control.scanMessage.isNotEmpty()) Note(control.scanMessage)
        control.devices.values.forEach { device ->
            HorizontalDivider(thickness = .5.dp, color = SumiHairline)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(device.name)
                    Note(device.address)
                }
                TextButton(onClick = { access(device) }, enabled = enabled && phase != Phase.Connecting) {
                    Text("连接并绑定")
                }
            }
        }
        Note("后台保持连接，断线自动重连。使用原厂应用或更换床垫前请先断开；手动断开后需点重新连接。")
    }
}

@Composable
private fun Diagnostics(control: Controller, enabled: Boolean) {
    val remaining = control.observe { it.remaining }
    val seconds = control.observe { it.waitSeconds }
    WabiCard {
        Eyebrow("调节与诊断")
        Text("5 分钟内还可调节 $remaining / 24 步", color = KaresansuiGold)
        Progress(remaining / 24f)
        Note(if (seconds > 0) "冷却剩余 $seconds 秒" else "每步至少间隔 1.5 秒")
        Text("${control.observe { it.phase.label }} · ${control.observe { it.message }}", color = CeladonMist)
        val settings = control.observe { it.settings.size }
        val live = control.observe { state -> state.live.count { it != null } }
        Note("设定 $settings/16  ·  实时压力 $live/12")
        HorizontalDivider(thickness = .5.dp, color = SumiHairline)
        WabiSwitch("触觉反馈", control.haptics, enabled) { control.toggleHaptics() }
    }
}
