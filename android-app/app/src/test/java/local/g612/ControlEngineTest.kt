package local.g612

import local.g612.engine.*
import local.g612.protocol.Frame
import local.g612.protocol.Kind
import local.g612.protocol.Step
import org.junit.Assert.*
import org.junit.Test

class ControlEngineTest {
    private var now = 10_000L
    private val baseline = List(12) { 4000 } + listOf(1500, 1500, 7500, 5)
    private var history = emptyList<Long>()
    private var saved: Snapshot? = null
    private var storageOk = true
    private var accept = true
    private val calls = mutableListOf<Step>()
    private val feedback = mutableListOf<Feedback>()
    private val journal = object : Journal {
        override fun times() = history
        override fun saveTimes(times: List<Long>): Boolean { history = times; return storageOk }
        override fun snapshot() = saved
        override fun saveSnapshot(snapshot: Snapshot): Boolean { saved = snapshot; return storageOk }
    }
    private fun create() = ControlEngine(journal, { now }, { calls += it; accept }, feedback::add)
    private var engine = create()
    private fun pressure() {
        engine.receive(Frame(Kind.LEFT, baseline.take(6)))
        engine.receive(Frame(Kind.RIGHT, baseline.take(6)))
    }
    private fun List<Int>.change(zone: Int, delta: Int) = toMutableList().apply { this[zone] += delta }
    private fun sync(values: List<Int> = baseline) {
        engine.connecting()
        engine.subscribed()
        pressure()
        engine.receive(values)
        now += 300
        engine.receive(values)
        assertEquals(Phase.Ready, engine.phase)
    }
    private fun rejected(action: () -> Unit) { assertThrows(IllegalArgumentException::class.java, action) }
    private fun complete() {
        pressure()
        val step = calls.last()
        engine.writeResult(true)
        engine.receive(engine.settings.change(step.zone, step.delta))
    }

    @Test fun requiresStableAndFreshFullSettingsFromThisConnection() {
        engine.connecting()
        engine.receive(baseline)
        assertTrue(engine.settings.isEmpty())
        engine.subscribed()
        pressure()
        engine.receive(baseline)
        now += 301
        engine.receive(baseline.change(15, 1))
        now += 299
        engine.receive(baseline.change(15, 1))
        assertEquals(Phase.Syncing, engine.phase)
        now++
        engine.receive(baseline.change(15, 1))
        assertEquals(Phase.Ready, engine.phase)
        now += 3001
        rejected { engine.nudge(0, 500) }
        assertEquals(Phase.Syncing, engine.phase)
        engine.receive(baseline)
        engine.disconnected("lost")
        assertTrue(engine.settings.isEmpty())
        engine.connecting(); engine.subscribed(); engine.receive(baseline)
        assertEquals(Phase.Syncing, engine.phase)
    }

    @Test fun firmnessPlansUseOnlySelectedZonesAndVerifiedSteps() {
        sync(List(12) { 3500 } + baseline.takeLast(4))
        val levels = mapOf(Firmness.SOFT to 2000, Firmness.MEDIUM to 4000, Firmness.HARD to 6000)
        val scopes = mapOf(Scope.LEFT to 0..5, Scope.RIGHT to 6..11, Scope.BOTH to 0..11)
        for ((level, pressure) in levels) for ((scope, zones) in scopes) {
            val plan = engine.preview(level.targets(scope))
            assertEquals(zones.associateWith { pressure }, plan.targets)
            val perZone = kotlin.math.abs(pressure - 3500) / 500
            assertEquals(zones.count() * perZone, plan.total)
            val delta = if (pressure > 3500) 500 else -500
            val firstSide = zones.take(6).flatMap { zone -> List(perZone) { Step(zone, delta) } }
            assertEquals(firstSide.take(12), plan.steps)
        }
        assertTrue(calls.isEmpty())
    }

    @Test fun firmnessRespectsTightenedLimitsAndSideLocksBeforeWriting() {
        sync(baseline.change(7, 500))
        val soft = engine.preview(Firmness.SOFT.targets(Scope.LEFT))
        engine.guard.limits = Limits(2500, 5500)
        rejected { engine.confirm(soft) }
        rejected { engine.preview(Firmness.SOFT.targets(Scope.LEFT)) }
        rejected { engine.preview(Firmness.HARD.targets(Scope.RIGHT)) }
        engine.guard.lockedSides = setOf(0)
        rejected { engine.preview(Firmness.MEDIUM.targets(Scope.BOTH)) }
        val medium = engine.preview(Firmness.MEDIUM.targets(Scope.RIGHT))
        assertEquals(listOf(Step(7, -500)), medium.steps)
        assertTrue(calls.isEmpty())
        assertNull(saved)
    }

    @Test fun globalLimitsRejectEvenOutOfBatchOrUnreachableTargets() {
        rejected { Limits(1000, 6500) }; rejected { Limits(1500, 8000) }
        rejected { Limits(5000, 5000) }
        sync(baseline.change(0, -2500).change(1, 2500))
        rejected { engine.nudge(0, -500) }; rejected { engine.nudge(1, 500) }
        rejected { engine.preview(mapOf(0 to 6000, 2 to 5500, 8 to 7000)) }
        rejected { engine.preview(mapOf(1 to 6200)) }
        rejected { engine.preview((0..11).associateWith { 7500 }) }
        saved = Snapshot(baseline.change(0, 3000), mapOf(0 to 1500))
        rejected { engine.restore() }
        engine.guard.limits = Limits(1500, 7500)
        assertEquals(11, engine.restore().total)
        assertTrue(calls.isEmpty())
    }

    @Test fun bothLocksAndChangedLimitsRecheckedAtConfirmationAndBetweenSteps() {
        sync()
        val plan = engine.preview(mapOf(0 to 5000))
        engine.guard.lockedSides = setOf(0)
        rejected { engine.confirm(plan) }
        engine.guard.lockedSides = setOf(1)
        engine.guard.strongLock = true
        rejected { engine.nudge(0, 500) }
        engine.guard.strongLock = false
        engine.confirm(plan); complete()
        engine.guard.limits = Limits(1500, 4500)
        now += 1500; engine.tick()
        assertEquals(Phase.Uncertain, engine.phase)
        assertEquals(1, calls.size)
    }

    @Test fun readbackAndGattCallbackRequiredInEitherOrder() {
        sync(); engine.nudge(8, -500)
        rejected { engine.nudge(8, -500) }
        engine.receive(baseline.change(8, -500))
        assertEquals(Phase.Executing, engine.phase)
        engine.writeResult(true)
        assertEquals(listOf(Feedback.CONFIRMED), feedback)
        now += 1499; rejected { engine.nudge(8, 500) }
        now++; engine.nudge(8, 500); engine.writeResult(true)
        engine.receive(baseline.change(8, -500))
        assertEquals(Phase.Executing, engine.phase)
        engine.receive(baseline)
        assertEquals(Phase.Ready, engine.phase)
    }

    @Test fun unchangedFramesCannotKeepUnconfirmedWritesAlive() {
        sync(); engine.nudge(0, 500); engine.writeResult(true)
        repeat(8) { now += 500; pressure(); engine.receive(baseline); engine.tick() }
        assertEquals(Phase.Uncertain, engine.phase)
        rejected { engine.nudge(0, 500) }
        assertEquals(1, calls.size)
    }

    @Test fun noBlindRetryOnFailureOrMissingData() {
        sync(); accept = false; engine.nudge(1, 500)
        assertEquals(Phase.Uncertain, engine.phase)
        now += 5000; sync(); accept = true; engine.nudge(1, 500); engine.writeResult(false)
        assertEquals(Phase.Uncertain, engine.phase)
        now += 5000; sync(); engine.nudge(0, 500); now += 3001; engine.tick()
        assertEquals(Phase.Uncertain, engine.phase)
        assertEquals(3, calls.size)
    }

    @Test fun snapshotRequiredAndBudgetPersistenceFailsClosed() {
        sync(); storageOk = false
        rejected { engine.confirm(engine.preview(mapOf(0 to 5000))) }
        engine.nudge(0, 500)
        assertTrue(calls.isEmpty())
    }

    @Test fun externalEditWhilePendingPausesWithoutClaimingThatZone() {
        sync(); engine.confirm(engine.preview(mapOf(2 to 5000)))
        engine.receive(baseline.change(2, 500).change(10, 500)); engine.writeResult(true)
        now += 2000; engine.tick()
        assertEquals(Phase.Uncertain, engine.phase)
        assertTrue(saved!!.confirmed.isEmpty())
        assertEquals(1, calls.size)
    }

    @Test fun restoreOnlyConfirmedChangesNeverOverwritesPartner() {
        sync(); engine.confirm(engine.preview(mapOf(0 to 4500, 1 to 4500)))
        assertEquals(baseline, saved!!.before)
        complete()
        val partnerChanged = engine.settings.change(7, -500)
        engine.receive(partnerChanged)
        assertEquals(Phase.Uncertain, engine.phase)
        now += 1500; sync(partnerChanged)
        assertEquals(mapOf(0 to 4000), engine.restore().targets)
        engine.confirm(engine.restore()); complete()
        assertEquals(baseline.change(7, -500), engine.settings)
        assertEquals(listOf(Step(0, 500), Step(0, -500)), calls)
    }

    @Test fun refusesStalePreviewAndExternallyModifiedRollback() {
        sync(); val preview = engine.preview(mapOf(0 to 4500))
        engine.receive(baseline.change(7, 500))
        rejected { engine.confirm(preview) }
        saved = Snapshot(baseline, mapOf(0 to 4500))
        rejected { engine.restore() }
    }

    @Test fun wholeBedRequiresSeparateBatchesWithStrictSpacing() {
        sync(); val targets = (0..11).associateWith { 5500 }
        val plan = engine.preview(targets)
        assertEquals(36, plan.total); assertEquals(12, plan.steps.size)
        engine.confirm(plan)
        repeat(12) { index ->
            complete(); now += 1499; engine.tick(); assertEquals(index + 1, calls.size)
            now++; engine.tick()
        }
        assertEquals(12, calls.size); assertEquals(Phase.Ready, engine.phase)
        assertEquals(6, engine.preview(targets).steps.size)
        assertEquals(listOf(Feedback.START, Feedback.CONFIRMED), feedback)
    }

    @Test fun stopWinsEvenWithStrongLockAndLateReplies() {
        sync(); engine.confirm(engine.preview(mapOf(3 to 6000)))
        engine.guard.strongLock = true; engine.stop()
        completeLate(); now += 1600; engine.tick()
        assertEquals(Phase.Uncertain, engine.phase); assertEquals(1, calls.size)
        assertEquals(listOf(Feedback.START, Feedback.INTERRUPTED), feedback)
    }
    private fun completeLate() { engine.writeResult(true); engine.receive(baseline.change(3, 500)) }

    @Test fun rollingWindowSurvivesReconnectAndProcessRecreation() {
        sync(); val first = now
        repeat(24) { index ->
            engine.nudge(2, if (index % 2 == 0) 500 else -500); complete()
            val state = engine.settings
            engine.disconnected("test"); engine = create(); sync(state)
            rejected { engine.nudge(2, 500) }; now += 1200
        }
        rejected { engine.nudge(2, 500) }
        now = first + 299_699; sync(); rejected { engine.nudge(2, 500) }
        now++; engine.nudge(2, 500)
        assertEquals(25, calls.size); assertEquals(0, engine.budget.remaining(now))
    }

    @Test fun readbackBeforeDeadlineButMissingWriteCallbackStillTimesOut() {
        sync(); engine.confirm(engine.preview(mapOf(0 to 5000)))
        now += 1000; engine.receive(baseline.change(0, 500))
        now += 2001; engine.writeResult(true); engine.tick()
        assertEquals(Phase.Uncertain, engine.phase)
        assertEquals(1, calls.size)
    }

    @Test fun disconnectDuringSpacingCancelsQueuedSteps() {
        sync(); engine.confirm(engine.preview(mapOf(6 to 6000))); complete()
        val changed = engine.settings
        engine.disconnected("background"); now += 2000; sync(changed); engine.tick()
        assertEquals(1, calls.size)
        assertEquals(Phase.Ready, engine.phase)
        assertEquals(mapOf(6 to 4000), engine.restore().targets)
    }

    @Test fun sleepFieldChangeAlsoInterrupts() {
        sync(); engine.confirm(engine.preview(mapOf(0 to 5500))); complete()
        engine.receive(engine.settings.change(15, 1)); now += 1500; engine.tick()
        assertEquals(Phase.Uncertain, engine.phase)
        assertEquals(1, calls.size)
    }

    @Test fun insufficientBudgetRejectsWholeBatchWithoutLosingSnapshot() {
        history = List(23) { now - 100_000L + it * 1500L }
        engine = create(); sync()
        val previous = Snapshot(baseline, mapOf(1 to 4500))
        saved = previous
        rejected { engine.confirm(engine.preview(mapOf(0 to 5000))) }
        assertTrue(calls.isEmpty()); assertEquals(previous, saved)
    }

    @Test fun pendingReservationSurvivesCrashBeforeTransportReturns() {
        val budget = Budget(journal)
        budget.reserve(now)
        val restarted = Budget(journal)
        assertEquals(23, restarted.remaining(now))
        rejected { restarted.reserve(now + 1499L) }
    }

    @Test fun eachZoneUsesOnlyValidAsciiSteps() {
        for (zone in 0..11) {
            for (delta in listOf(-500, 500)) {
                val step = Step(zone, delta)
                val command = (if (zone < 6) "L" else "R") + (if (delta == 500) "A" else "S") + zone % 6
                assertArrayEquals(command.encodeToByteArray(), step.encode())
            }
        }
        rejected { Step(12, 500) }; rejected { Step(-1, -500) }; rejected { Step(0, 1000) }
    }
}
