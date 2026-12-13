package local.g612.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.engine.Phase
import local.g612.transport.Device

@Composable
internal fun Devices(control: Controller, access: (Device?) -> Unit) {
    val state = control.status
    val enabled = !control.locked && state.task == null
    PanelBox {
        Text("我的床垫", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        val bound = control.bound
        if (bound != null) {
            Text("${bound.name}  ·  ${bound.address}", color = Moon, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.maintaining || state.phase == Phase.Uncertain || state.reconnecting) {
                    Button(onClick = { access(bound) }, enabled = enabled && state.phase != Phase.Connecting) { Text("重新连接") }
                }
                if (state.maintaining) {
                    TextButton(onClick = control::disconnect, enabled = enabled) { Text("断开连接") }
                }
                TextButton(onClick = control::forget, enabled = enabled) { Text("忘记设备") }
            }
        } else Text("尚未绑定，扫描后选择你的床垫。", color = Muted)
        if (bound == null && state.maintaining) {
            TextButton(onClick = control::disconnect, enabled = enabled) { Text("断开连接") }
        }
        OutlinedButton(onClick = { if (control.scanning) control.cancelScan() else access(null) },
            modifier = Modifier.fillMaxWidth(), enabled = enabled && !state.maintaining) {
            Text(if (control.scanning) "停止扫描" else "扫描 / 更换床垫")
        }
        if (control.scanMessage.isNotEmpty()) Text(control.scanMessage, color = Muted)
        control.devices.values.forEach { device ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(device.name)
                    Text(device.address, color = Muted, fontSize = 12.sp)
                }
                TextButton(onClick = { access(device) }, enabled = enabled && state.phase != Phase.Connecting) { Text("连接并绑定") }
            }
        }
        Text("后台保持连接，断线自动重连。使用原厂应用或更换床垫前请先断开；手动断开后需点重新连接。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
    PanelBox {
        Text("安全限位", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        val limits = control.limits
        Text("下限", color = Moon)
        Stepper(limits.low, 1500, limits.high - 500, enabled) { control.changeLimits(limits.copy(low = it)) }
        Text("上限", color = Moon)
        Stepper(limits.high, limits.low + 500, 7500, enabled) { control.changeLimits(limits.copy(high = it)) }
        Text("日常建议 1500–6500 Pa。限制适用于所有目标及恢复步骤，不代表实时气压上限。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
    PanelBox {
        Text("调节与诊断", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("5 分钟内还可调节 ${state.remaining} / 24 步", color = Amber)
        LinearProgressIndicator(progress = { state.remaining / 24f }, modifier = Modifier.fillMaxWidth(), trackColor = Line)
        Text(if (state.waitSeconds > 0) "冷却剩余 ${state.waitSeconds} 秒" else "每步至少间隔 1.5 秒", color = Muted)
        Text("${state.phase.label} · ${state.message}", color = Moon)
        Text("设定 ${state.settings.size}/16  ·  实时压力 ${state.live.count { it != null }}/12", color = Muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("触觉反馈", Modifier.weight(1f))
            Switch(checked = control.haptics, enabled = enabled, onCheckedChange = { control.toggleHaptics() })
        }
    }
}
