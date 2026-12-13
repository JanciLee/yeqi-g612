package local.g612.engine

import local.g612.protocol.Frame
import local.g612.protocol.Kind
import local.g612.protocol.Step

private const val FRESH_MS = 3000L

enum class Phase(val label: String) {
    Disconnected("未连接"), Connecting("连接中"), Syncing("同步中"), Ready("已就绪"), Executing("调节中"), Uncertain("待核实")
}

enum class Feedback { START, CONFIRMED, INTERRUPTED }

class ControlEngine(
    private val journal: Journal,
    private val clock: () -> Long,
    private val send: (Step) -> Boolean,
    private val feedback: (Feedback) -> Unit = {}
) {
    val guard = SafetyGuard()
    val budget = Budget(journal)
    var phase = Phase.Disconnected
        private set
    var message = "请在设备页连接床垫"
        private set
    var settings = emptyList<Int>()
        private set
    var plan: Plan? = null
        private set
    var done = 0
        private set
    private var syncedSince = 0L
    private var updated: Long? = null
    private val pressures = arrayOfNulls<List<Int>>(2)
    private val pressureAt = LongArray(2)
    private var sentAt = 0L
    private var expected: List<Int>? = null
    private var acknowledged = false
    private var observed = false
    private var snapshot: Snapshot? = null

    private fun reset(next: Phase, reason: String) {
        if (plan != null) feedback(Feedback.INTERRUPTED)
        plan = null
        expected = null
        updated = null
        settings = emptyList()
        phase = next
        message = reason
    }

    fun connecting() {
        pressures.fill(null)
        reset(Phase.Connecting, "正在校验床垫服务")
    }

    fun disconnected(reason: String) {
        pressures.fill(null)
        if (plan != null || phase == Phase.Uncertain) interrupt("$reason，已发指令待核实")
        else reset(Phase.Disconnected, reason)
    }
    fun subscribed() {
        if (phase == Phase.Connecting) reset(Phase.Syncing, "等待两帧一致的设定")
    }

    private fun interrupt(reason: String) = reset(Phase.Uncertain, "$reason · 请重连核实")
    fun stop() {
        if (plan != null) interrupt("已停止后续调节，已发指令可能仍生效")
    }

    private fun expire(now: Long) {
        val last = updated ?: return
        if (expected != null && now - sentAt > FRESH_MS) interrupt("回读或写入确认超时，不自动重发")
        else if (now - last > FRESH_MS || (phase != Phase.Syncing && !pressureFresh(now))) {
            if (plan != null) interrupt("数据已过期")
            else reset(Phase.Syncing, "数据过期，重新同步中")
        }
    }

    private fun pressureFresh(now: Long) = pressures.indices.all { pressures[it] != null && now - pressureAt[it] <= FRESH_MS }

    fun live(now: Long) = List(12) { zone ->
        val side = zone / 6
        if (now - pressureAt[side] > FRESH_MS) null else pressures[side]?.get(zone % 6)
    }

    fun receive(frame: Frame, receivedAt: Long = clock()) {
        if (frame.kind == Kind.SETTINGS) return receive(frame.values, receivedAt)
        val now = clock()
        expire(now)
        val side = if (frame.kind == Kind.LEFT) 0 else 1
        if (frame.values.size != 6 || now - receivedAt !in 0L..FRESH_MS || receivedAt < pressureAt[side]) return
        pressures[side] = frame.values
        pressureAt[side] = receivedAt
    }

    fun receive(values: List<Int>, receivedAt: Long = clock()) {
        expire(clock())
        if (values.size != 16 || receivedAt < (updated ?: 0L) || clock() - receivedAt !in 0L..FRESH_MS) return
        when (phase) {
            Phase.Syncing -> {
                if (settings != values) syncedSince = receivedAt
                else if (receivedAt - syncedSince >= 300L && pressureFresh(clock())) {
                    phase = Phase.Ready
                    message = "设定已同步"
                } else if (!pressureFresh(clock())) message = "等待两侧气压数据"
            }
            Phase.Executing -> {
                if (values != settings) {
                    if (values != expected || receivedAt < sentAt) return interrupt("检测到外部改值，任务已暂停")
                    val zone = plan!!.steps[done].zone
                    snapshot = snapshot?.let { it.copy(confirmed = it.confirmed + (zone to values[zone])) }
                    if (snapshot?.let(journal::saveSnapshot) == false) return interrupt("无法记录改动")
                    observed = true
                }
            }
            Phase.Ready -> if (values != settings) message = "设定已由其他控制端更新"
            else -> return
        }
        updated = receivedAt
        settings = values.toList()
        completeIfConfirmed()
    }

    fun preview(targets: Map<Int, Int>): Plan {
        guard.checkTargets(targets)
        expire(clock())
        require(phase == Phase.Ready) { "请等待同步完成" }
        return guard.plan(settings, targets)
    }

    fun restore(): Plan = preview(requireNotNull(journal.snapshot()) { "暂无可恢复快照" }.targets(settings))

    fun nudge(zone: Int, delta: Int) {
        val step = Step(zone, delta)
        val value = requireNotNull(settings.getOrNull(zone)) { "请先连接并同步" }
        start(preview(mapOf(zone to value + step.delta)), false)
    }

    fun confirm(approved: Plan) = start(approved, true)

    private fun start(approved: Plan, save: Boolean) {
        val fresh = preview(approved.targets)
        require(fresh == approved) { "设定已变化，请重新预览" }
        val now = clock()
        require(budget.remaining(now) >= fresh.steps.size) { "本批冷却额度不足，请稍后再试" }
        require(budget.waitMs(now) == 0L) { "正在冷却，请稍候" }
        snapshot = if (save) Snapshot(settings) else null
        require(snapshot?.let(journal::saveSnapshot) != false) { "无法保存快照，未执行" }
        done = 0
        plan = fresh
        phase = Phase.Executing
        if (fresh.steps.size > 1) feedback(Feedback.START)
        tick()
    }

    fun tick() {
        expire(clock())
        val task = plan ?: return
        if (expected != null || budget.waitMs(clock()) > 0L) return
        val step = task.steps[done]
        val next = settings.toMutableList().apply { this[step.zone] += step.delta }
        try {
            guard.checkTargets(task.targets)
            guard.checkTargets(mapOf(step.zone to next[step.zone]))
            budget.reserve(clock())
        } catch (failure: IllegalArgumentException) {
            return interrupt(failure.message ?: "写入被拦截")
        }
        sentAt = clock()
        expire(sentAt)
        if (plan == null) return
        expected = next
        acknowledged = false
        observed = false
        message = "等待第 ${done + 1} 步设定回读"
        val accepted = runCatching { send(step) }.getOrDefault(false)
        if (!budget.sent(clock()) || !accepted) interrupt("写入未获确认")
    }

    fun writeResult(success: Boolean) {
        expire(clock())
        if (expected == null) return
        if (!success) return interrupt("蓝牙写入失败")
        acknowledged = true
        completeIfConfirmed()
    }

    private fun completeIfConfirmed() {
        val task = plan ?: return
        if (expected == null || !observed || !acknowledged) return
        expected = null
        done++
        message = "设定已确认"
        if (done == task.steps.size) {
            phase = Phase.Ready
            plan = null
            if (task.total > done) message += " · 请再次预览并确认下一批"
            feedback(Feedback.CONFIRMED)
        }
    }
}
