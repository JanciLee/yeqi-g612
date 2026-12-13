package local.g612

import android.content.Context
import android.os.SystemClock
import local.g612.engine.Limits
import local.g612.protocol.Frame
import local.g612.protocol.Kind
import local.g612.protocol.Step
import local.g612.transport.Device
import local.g612.transport.MattressTransport
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class ZoneOrientationMapperTest(private val config: OrientationConfig, private val channels: List<Int>) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun orientations() = listOf(
            arrayOf(OrientationConfig(), (0..11).toList()),
            arrayOf(OrientationConfig(true, false), (6..11) + (0..5)),
            arrayOf(OrientationConfig(false, true), (5 downTo 0) + (11 downTo 6)),
            arrayOf(OrientationConfig(true, true), (11 downTo 0).toList())
        )
    }

    private val store = LocalStore(Context())
    private val writes = mutableListOf<Step>()
    private val notices = mutableListOf<String>()
    private val transport = object : MattressTransport {
        override fun scan() = error("Unexpected scan")
        override fun stopScan() = Unit
        override fun close() = Unit
        override fun connect(device: Device) = Unit
        override fun send(step: Step) = writes.add(step)
    }
    private val control = Controller(store, { transport }, { notices.add(it) }, {})
    private val settings = List(12) { 2000 + it % 9 * 500 } + listOf(7, 8, 9, 10)
    private val live = List(12) { 2100 + it * 123 }

    @Before fun sync() {
        SystemClock.now = 10000L
        val device = Device("fixture", "test")
        control.start(false) {}
        control.changeOrientation(config)
        control.access(device)
        control.subscribed(device)
        control.frame(Frame(Kind.LEFT, live.take(6)), SystemClock.now)
        control.frame(Frame(Kind.RIGHT, live.takeLast(6)), SystemClock.now)
        control.frame(Frame(Kind.SETTINGS, settings), SystemClock.now)
        assertFalse(control.status.ready)
        SystemClock.now += 300
        control.frame(Frame(Kind.SETTINGS, settings), SystemClock.now)
        assertTrue(control.status.ready)
    }

    @Test fun displaysOnlyMappedZonesAndPreservesExtraWords() {
        assertEquals(config, store.orientation)
        assertEquals(channels.map(settings::get) + settings.drop(12), control.status.settings)
        assertEquals(channels.map(live::get), control.status.live)
        channels.forEachIndexed { index, channel ->
            assertEquals(index, control.mapper.uiIndex(channel))
            assertEquals(channel, control.mapper.uiToProtocol(index))
        }
        for (invalid in listOf(-1, 12)) {
            assertThrows(IllegalArgumentException::class.java) { control.mapper.uiToProtocol(invalid) }
            assertThrows(IllegalArgumentException::class.java) { control.mapper.protocolToUi(invalid) }
        }
        assertTrue(writes.isEmpty())
    }

    @Test fun locksFollowScreenAndNudgeBlocksRecalibrationUntilComplete() {
        control.toggleSide(0)
        control.nudge(2, 500)
        control.preview(Firmness.SOFT.targets(Scope.BOTH))
        assertNull(control.preview)
        assertTrue(writes.isEmpty())
        control.nudge(8, 500)
        assertEquals(listOf(Step(channels[8], 500)), writes)
        control.changeOrientation(config.copy(swapSides = !config.swapSides))
        assertEquals(config, store.orientation)
        assertEquals(config, control.mapper.config)
        assertNotNull(control.status.task)
    }

    @Test fun previewsAndSavesEveryScopeInScreenOrder() {
        for (scope in Scope.entries) {
            val physical = scope.zones.map(channels::get)
            for (level in Firmness.entries) {
                control.preview(level.targets(scope))
                assertEquals(physical.associateWith { level.pressure }, control.preview?.targets)
                control.dismiss()
            }
            control.preview(scope.zones.associateWith { 3500 })
            assertEquals(physical.associateWith { 3500 }, control.preview?.targets)
            control.dismiss()
            control.save("night", scope)
            assertEquals(physical.map(settings::get), store.presets().last().values)
            val preset = Preset("other", scope, physical.indices.map { 2500 + it % 5 * 500 })
            control.preview(preset.targets())
            assertEquals(physical.zip(preset.values).toMap(), control.preview?.targets)
            control.dismiss()
        }
        assertTrue(writes.isEmpty())
        assertTrue(notices.isEmpty())
    }

    @Test fun changingDirectionInvalidatesPreviewAndReappliesLimitsAndLocks() {
        control.toggleSide(1)
        control.preview(Firmness.MEDIUM.targets(Scope.LEFT))
        val old = requireNotNull(control.preview)
        control.changeOrientation(config.copy(swapSides = !config.swapSides))
        assertNull(control.preview)
        control.confirm(old)
        control.preview(Firmness.MEDIUM.targets(Scope.RIGHT))
        assertNull(control.preview)
        control.changeLimits(Limits(2500, 5500))
        control.preview(Firmness.HARD.targets(Scope.RIGHT))
        assertTrue(notices.last().contains("安全限位"))
        assertTrue(writes.isEmpty())
    }

    @Test fun restoringAfterCalibrationUsesOnlyConfirmedPhysicalChannel() {
        val channel = channels[1]
        val changed = settings.toMutableList().apply { this[channel] += 500 }
        control.preview(mapOf(1 to changed[channel]))
        control.confirm(requireNotNull(control.preview))
        assertEquals(listOf(Step(channel, 500)), writes)
        control.written(true)
        control.frame(Frame(Kind.SETTINGS, changed), SystemClock.now)
        control.changeOrientation(OrientationConfig(!config.swapSides, !config.reverseHeadFoot))
        control.toggleSide(1)
        control.restore()
        assertNull(control.preview)
        control.toggleSide(1)
        control.restore()
        assertEquals(mapOf(channel to settings[channel]), control.preview?.targets)
        assertEquals(10, control.mapper.uiIndex(channel))
        assertEquals(1, writes.size)
    }
}
