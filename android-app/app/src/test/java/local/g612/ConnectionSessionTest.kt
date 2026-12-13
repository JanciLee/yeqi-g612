package local.g612

import local.g612.engine.*
import local.g612.protocol.*
import local.g612.transport.Device
import local.g612.transport.MattressTransport
import org.junit.Assert.*
import org.junit.Test

class ConnectionSessionTest {
    private var now = 10000L
    private val device = Device("test", "G612")
    private val settings = Frame(Kind.SETTINGS, List(16) { 4000 })
    private val left = Frame(Kind.LEFT, List(6) { 3800 })
    private val right = Frame(Kind.RIGHT, List(6) { 3900 })
    private val writes = mutableListOf<Step>()
    private val events = mutableListOf<String>()
    private val transport = object : MattressTransport {
        override fun scan() { events += "scan" }
        override fun stopScan() { events += "stopScan" }
        override fun connect(device: Device) { events += "connect" }
        override fun close() { events += "close" }
        override fun send(step: Step): Boolean { writes += step; return true }
    }
    private val journal = object : Journal {
        override fun times() = emptyList<Long>()
        override fun saveTimes(times: List<Long>) = true
        override fun snapshot(): Snapshot? = null
        override fun saveSnapshot(snapshot: Snapshot) = true
    }
    private val engine = ControlEngine(journal, { now }, transport::send)
    private val session = ConnectionSession(transport, engine, { now }, device, paused = false)
    private fun advance(ms: Long) { now += ms; session.tick() }
    private fun frames(vararg frames: Frame) = frames.forEach { session.frame(it, now) }
    private fun sync() {
        session.foreground()
        session.subscribed(device)
        frames(left, right, settings)
        advance(300); frames(settings)
        assertEquals(Phase.Ready, engine.phase)
    }

    @Test fun failuresBackOffUntilFreshSyncAndStopScanningBeforeEachAttempt() {
        session.foreground()
        listOf(1000L, 2000L, 4000L, 8000L, 8000L).forEachIndexed { index, delay ->
            session.disconnected("GATT ${listOf(8, 19, 133)[index % 3]}")
            assertTrue(session.reconnecting)
            advance(delay - 1)
            assertEquals(index + 1, events.count { it == "connect" })
            advance(1)
            assertEquals(index + 2, events.count { it == "connect" })
        }
        sync()
        assertFalse(session.reconnecting)
        session.disconnected("GATT 8"); advance(1000)
        assertEquals(List(7) { listOf("stopScan", "connect") }.flatten(), events)
    }

    @Test fun backgroundKeepsLinkAndReturningDoesNotDuplicateConnection() {
        sync(); session.background()
        repeat(20) { advance(1000); frames(left, settings, right) }
        session.foreground()
        assertEquals(Phase.Ready, engine.phase)
        assertEquals(1, events.count { it == "connect" })
        assertFalse("close" in events)
        session.background(); session.disconnected("GATT 8"); advance(1000)
        assertEquals(2, events.count { it == "connect" })
        session.disconnected("GATT 133"); session.foreground(); advance(2000)
        assertEquals(3, events.count { it == "connect" })
    }

    @Test fun manualDisconnectCancelsRetryEvenAfterRestartUntilExplicitConnect() {
        sync(); session.disconnected("GATT 19"); session.release(manual = true)
        advance(30000); session.foreground()
        val restarted = ConnectionSession(transport, engine, { now }, device, paused = true)
        restarted.foreground(); restarted.tick()
        assertFalse(session.maintaining); assertFalse(restarted.maintaining)
        assertEquals(1, events.count { it == "connect" })
        restarted.connect(device); restarted.disconnected("GATT 8")
        now += 1000; restarted.tick()
        assertEquals(3, events.count { it == "connect" })
    }

    @Test fun taskExitReleasesUntilNextLaunchAndForgetClearsTarget() {
        sync(); session.release(manual = false); advance(20000)
        assertFalse(session.maintaining)
        session.foreground(); assertTrue(session.maintaining)
        session.forget(); session.foreground(); advance(20000)
        assertFalse(session.maintaining)
        assertEquals(2, events.count { it == "close" })
        assertEquals(2, events.count { it == "connect" })
    }

    @Test fun onlySuccessfulSubscriptionEnablesRetryForNewDevice() {
        val first = ConnectionSession(transport, engine, { now }, null, paused = false)
        first.foreground(); assertTrue(events.isEmpty())
        first.connect(device); first.disconnected("GATT 133")
        now += 20000; first.tick(); first.foreground()
        assertFalse(first.maintaining); assertEquals(1, events.count { it == "connect" })
        first.connect(device); first.subscribed(device); first.disconnected("GATT 19")
        now += 1000; first.tick()
        assertTrue(first.reconnecting); assertEquals(3, events.count { it == "connect" })
    }

    @Test fun staleSettingsBlockWritesWithoutDroppingLivePressureStream() {
        sync()
        repeat(20) { advance(1000); frames(left, right) }
        assertEquals(Phase.Syncing, engine.phase)
        assertThrows(IllegalArgumentException::class.java) { engine.nudge(0, 500) }
        assertFalse("close" in events)
        frames(settings); assertEquals(Phase.Syncing, engine.phase)
        advance(300); frames(settings); assertEquals(Phase.Ready, engine.phase)
    }

    @Test fun oneMissingSideBlocksEvenBeforeTimerAndNoReconnectWhileFramesArrive() {
        sync(); advance(2000); frames(settings, left); now += 701
        assertThrows(IllegalArgumentException::class.java) { engine.nudge(0, 500) }
        assertEquals(Phase.Syncing, engine.phase)
        assertNull(engine.live(now)[6]); assertNotNull(engine.live(now)[0])
        repeat(16) { advance(1000); frames(settings, left) }
        assertEquals(Phase.Syncing, engine.phase)
        assertFalse("close" in events); assertTrue(writes.isEmpty())
        frames(right, settings); assertEquals(Phase.Ready, engine.phase)
    }

    @Test fun silenceRequiresFifteenSecondsSinceLastFrameBeforeSingleReconnect() {
        sync(); advance(14999); frames(right); advance(14999)
        assertFalse("close" in events); assertEquals(Phase.Syncing, engine.phase)
        advance(1); assertTrue(session.reconnecting)
        advance(999); assertEquals(1, events.count { it == "connect" })
        advance(1); assertEquals(2, events.count { it == "connect" })
        session.subscribed(device); advance(15000)
        assertEquals(2, events.count { it == "close" })
    }

    @Test fun interruptedBatchNeverResumesAndReconnectRequiresNewMatchingFrames() {
        sync(); engine.confirm(engine.preview(mapOf(0 to 5500)))
        session.disconnected("GATT 8")
        assertEquals(Phase.Uncertain, engine.phase); assertNull(engine.plan)
        assertTrue(engine.live(now).all { it == null })
        engine.writeResult(true); advance(1000); session.subscribed(device)
        frames(left, right, settings); assertEquals(Phase.Syncing, engine.phase)
        val changed = settings.copy(values = settings.values.toMutableList().apply { this[0] = 4500 })
        advance(300); frames(changed); assertEquals(Phase.Syncing, engine.phase)
        advance(300); frames(changed); assertEquals(Phase.Ready, engine.phase)
        advance(1600); assertNull(engine.plan); assertEquals(1, writes.size)
    }

    @Test fun backgroundCancelsQueuedWritesWithoutReleasingGatt() {
        sync(); engine.confirm(engine.preview(mapOf(0 to 5500)))
        session.background(); engine.writeResult(true); advance(2000); session.foreground()
        assertEquals(Phase.Uncertain, engine.phase); assertNull(engine.plan)
        assertEquals(1, writes.size); assertFalse("close" in events)
    }
}
