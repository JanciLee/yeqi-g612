package local.g612.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.g612.Controller
import local.g612.Scope
import local.g612.Status

internal val SumiBg = Color(0xFF0B0A09)
internal val SumiSurface = Color(0xFF141311)
internal val SumiElevated = Color(0xFF1C1A17)
internal val SumiHairline = Color(0xFF2A2723)
internal val SumiTrack = Color(0xFF22201D)
internal val WashiInk = Color(0xFFEAE5DC)
internal val KareMuted = Color(0xFF968F84)
internal val MossFaint = Color(0xFF5E5951)
internal val KaresansuiGold = Color(0xFFC9A46C)
internal val GoldTint = KaresansuiGold.copy(alpha = .12f)
internal val CeladonMist = Color(0xFF7D989B)
internal val CeladonTint = CeladonMist.copy(alpha = .12f)
internal val TerracottaRed = Color(0xFFB86A54)
internal val MossReady = Color(0xFF7F9A7C)
internal val LeftSideDot = CeladonMist
internal val RightSideDot = KaresansuiGold
internal val LockedVeil = SumiBg.copy(alpha = .48f)
internal val CardShape = RoundedCornerShape(22.dp)
internal val PadShape = RoundedCornerShape(14.dp)
internal val PillShape = RoundedCornerShape(50)
internal val DockShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
internal val Hairline = BorderStroke(.75.dp, SumiHairline)

internal val WabiColorScheme = darkColorScheme(
    background = SumiBg, surface = SumiSurface, surfaceContainer = SumiSurface,
    surfaceVariant = SumiElevated, surfaceTint = Color.Transparent, outline = SumiHairline,
    primary = KaresansuiGold, onPrimary = SumiBg, secondary = CeladonMist, error = TerracottaRed,
    onBackground = WashiInk, onSurface = WashiInk, onSurfaceVariant = KareMuted
)

private val Numerals = TextStyle(fontFeatureSettings = "tnum", letterSpacing = 0.sp)
internal val WabiTypography = Typography(
    titleLarge = Numerals.copy(fontSize = 20.sp, fontWeight = FontWeight.Light, letterSpacing = 5.sp),
    titleMedium = Numerals.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp),
    labelMedium = Numerals.copy(fontSize = 12.sp, letterSpacing = 2.sp, color = KareMuted),
    labelLarge = Numerals.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = Numerals.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = Numerals.copy(fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = Numerals.copy(fontSize = 12.sp, lineHeight = 18.sp, color = KareMuted)
)

@Composable
internal fun <Value> Controller.observe(key: Any? = null, select: (Status) -> Value): Value =
    remember(this, key) { derivedStateOf(structuralEqualityPolicy()) { select(status) } }.value

@Composable
internal fun WabiCard(
    shape: Shape = CardShape, padding: Dp = 18.dp, gap: Dp = 12.dp,
    border: BorderStroke = Hairline, content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().background(SumiSurface, shape).border(border, shape).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

@Composable
internal fun Eyebrow(text: String) = Text(text, style = WabiTypography.labelMedium)

@Composable
internal fun Note(text: String, color: Color = KareMuted) = Text(text, style = WabiTypography.bodySmall, color = color)

@Composable
internal fun WabiScopePicker(scope: Scope, change: (Scope) -> Unit) {
    Row(Modifier.fillMaxWidth().background(SumiSurface, PillShape).border(Hairline, PillShape).padding(4.dp)) {
        Scope.entries.forEach { item ->
            val active = scope == item
            Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(PillShape)
                .then(if (active) Modifier.background(SumiElevated)
                    .border(.75.dp, KaresansuiGold.copy(alpha = .45f), PillShape) else Modifier)
                .clickable(role = Role.Button) { change(item) }, contentAlignment = Alignment.Center) {
                Text(item.label, color = if (active) KaresansuiGold else KareMuted)
            }
        }
    }
}

@Composable
internal fun WabiButton(
    text: String, enabled: Boolean, modifier: Modifier = Modifier.fillMaxWidth(),
    tint: Color = KaresansuiGold, filled: Boolean = true, height: Dp = 48.dp,
    shape: Shape = PadShape, onClick: () -> Unit
) {
    val background = when {
        !enabled -> SumiTrack
        !filled -> Color.Transparent
        tint == CeladonMist -> CeladonTint
        else -> GoldTint
    }
    val edge = when {
        !enabled -> SumiTrack
        !filled -> SumiHairline
        tint == CeladonMist -> tint.copy(alpha = .55f)
        else -> tint.copy(alpha = .6f)
    }
    Box(modifier.heightIn(min = height).clip(shape).background(background).border(.75.dp, edge, shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) tint else MossFaint, style = WabiTypography.labelLarge)
    }
}

@Composable
internal fun WabiStepper(value: Int, min: Int, max: Int, enabled: Boolean, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        WabiButton("−", enabled && value > min, Modifier.width(44.dp), filled = false,
            height = 44.dp, shape = PillShape) { change(value - 500) }
        Text("$value Pa", color = KaresansuiGold, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Light)
        WabiButton("+", enabled && value < max, Modifier.width(44.dp), filled = false,
            height = 44.dp, shape = PillShape) { change(value + 500) }
    }
}

@Composable
internal fun WabiSwitch(text: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(checked, onCheckedChange = change, enabled = enabled, colors = SwitchDefaults.colors(
            checkedThumbColor = KaresansuiGold, checkedTrackColor = KaresansuiGold.copy(alpha = .35f),
            uncheckedThumbColor = KareMuted, uncheckedTrackColor = SumiTrack, uncheckedBorderColor = SumiHairline))
    }
}

@Composable
internal fun WabiInput(value: String, hint: String, enabled: Boolean, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), singleLine = true, enabled = enabled,
        shape = PadShape, placeholder = { Text(hint) }, colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SumiElevated, unfocusedContainerColor = SumiElevated,
            unfocusedBorderColor = SumiHairline, focusedBorderColor = KaresansuiGold))
}

@Composable
internal fun Progress(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(4.dp).background(SumiTrack, PillShape)) {
        Spacer(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(KaresansuiGold, PillShape))
    }
}
