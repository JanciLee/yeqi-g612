package local.g612.engine

import kotlin.math.abs
import local.g612.protocol.Step

data class Limits(val low: Int = 1500, val high: Int = 6500) {
    init { require(low in 1500 until high && high <= 7500 && low % 500 == 0 && high % 500 == 0) }
}

data class Plan(
    val baseline: List<Int>,
    val targets: Map<Int, Int>,
    val steps: List<Step>,
    val total: Int
) {
    val batch = steps.groupBy { it.zone }.mapValues { (zone, changes) -> baseline[zone] + changes.sumOf { it.delta } }
}

class SafetyGuard {
    var limits = Limits()
    var lockedSides = emptySet<Int>()
    var strongLock = false

    fun checkTargets(targets: Map<Int, Int>) {
        require(targets.isNotEmpty()) { "没有可调节分区" }
        for ((zone, pressure) in targets) {
            require(zone in 0..11 && pressure in limits.low..limits.high && pressure % 500 == 0) {
                "超出安全限位 ${limits.low}–${limits.high} Pa，或不是 500 Pa 档位"
            }
        }
        require(!strongLock) { "请先滑动解锁" }
        require(targets.keys.none { it / 6 in lockedSides }) { "所选侧已锁定" }
    }

    fun plan(current: List<Int>, targets: Map<Int, Int>): Plan {
        checkTargets(targets)
        require(current.size == 16) { "等待完整设定" }
        val changes = buildList {
            for ((zone, target) in targets.toSortedMap()) {
                val delta = target - current[zone]
                require(delta % 500 == 0) { "无法按 500 Pa 步进" }
                val step = if (delta > 0) 500 else -500
                repeat(abs(delta) / 500) { index ->
                    checkTargets(mapOf(zone to current[zone] + (index + 1) * step))
                    add(Step(zone, step))
                }
            }
        }
        require(changes.isNotEmpty()) { "设定已经一致" }
        val batch = changes.takeWhile { it.zone / 6 == changes.first().zone / 6 }.take(12)
        return Plan(current.toList(), targets.toMap(), batch, changes.size)
    }
}

data class Snapshot(val before: List<Int>, val confirmed: Map<Int, Int> = emptyMap()) {
    init { require(before.size == 16 && confirmed.keys.all { it in 0..11 }) }
    fun targets(current: List<Int>): Map<Int, Int> {
        require(confirmed.isNotEmpty()) { "暂无已确认的改动" }
        return confirmed.mapValues { (zone, last) ->
            require(current.getOrNull(zone) == last) { "原分区已被改动，取消恢复" }
            before[zone]
        }
    }
}

interface Journal {
    fun times(): List<Long>
    fun saveTimes(times: List<Long>): Boolean
    fun snapshot(): Snapshot?
    fun saveSnapshot(snapshot: Snapshot): Boolean
}

class Budget(private val journal: Journal) {
    private var times = journal.times()
    private fun recent(now: Long) = times.filter { now - it < 300_000L }
    fun remaining(now: Long) = 24 - recent(now).size
    fun waitMs(now: Long): Long = maxOf(0L, (times.lastOrNull() ?: -1500L) + 1500L - now,
        if (remaining(now) <= 0) times.first() + 300_000L - now else 0L)

    fun reserve(now: Long) {
        require(waitMs(now) == 0L) { "正在冷却" }
        times = recent(now) + (now + 3000L)
        require(journal.saveTimes(times)) { "无法保存冷却记录" }
    }

    fun sent(now: Long): Boolean {
        times = times.dropLast(1) + now
        return journal.saveTimes(times)
    }
}
