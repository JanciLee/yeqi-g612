package local.g612

import android.os.Handler
import android.os.Looper
import android.os.SystemClock.elapsedRealtime
import android.util.Log
import androidx.compose.runtime.*
import local.g612.engine.*
import local.g612.protocol.Frame
import local.g612.transport.Device
import local.g612.transport.MattressTransport

data class Status(
    val phase: Phase, val message: String, val settings: List<Int>, val task: Plan?, val done: Int,
    val remaining: Int, val waitSeconds: Int, val live: List<Int?>,
    val maintaining: Boolean, val reconnecting: Boolean
) {
    val ready get() = phase == Phase.Ready
}

class Controller(
    private val store: LocalStore,
    factory: (MattressTransport.Listener) -> MattressTransport,
    val notice: (String) -> Unit,
    private val keepAlive: (Boolean) -> Unit
) : MattressTransport.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private val transport = factory(this)
    private val prefs = store.prefs
    var mapper by mutableStateOf(ZoneOrientationMapper(store.orientation))
        private set
    var haptics by mutableStateOf(prefs.getBoolean("haptics", true))
        private set
    var protected by mutableStateOf(prefs.getBoolean("protect", false))
        private set
    var locked by mutableStateOf(protected)
        private set
    var sides by mutableStateOf((0..1).filter { prefs.getBoolean("lock$it", false) }.toSet())
        private set
    var limits by mutableStateOf(Limits(prefs.getInt("min", 1500), prefs.getInt("max", 6500)))
        private set
    private var feedback: ((Feedback) -> Unit)? = null
    private val engine = ControlEngine(store, ::elapsedRealtime, transport::send) { if (haptics) feedback?.invoke(it) }
    private val session = ConnectionSession(transport, engine, ::elapsedRealtime, store.bound, prefs.getBoolean("paused", false))
    private var lastTouch = elapsedRealtime()
    private var foreground = false
    var bound by mutableStateOf(store.bound)
        private set
    var scanMessage by mutableStateOf("")
        private set
    var scanning by mutableStateOf(false)
        private set
    val devices = mutableStateMapOf<String, Device>()
    var presets by mutableStateOf(store.presets())
        private set
    var names by mutableStateOf(List(12) { prefs.getString("zone$it", null) ?: "${it % 6 + 1} 区" })
        private set
    var status by mutableStateOf(readStatus())
        private set
    var preview by mutableStateOf<Plan?>(null)
        private set

    private fun readStatus(): Status {
        val now = elapsedRealtime()
        return Status(engine.phase, engine.message, mapper.display(engine.settings), engine.plan, engine.done,
            engine.budget.remaining(now), ((engine.budget.waitMs(now) + 999L) / 1000L).toInt(),
            mapper.display(engine.live(now)), session.maintaining, session.reconnecting)
    }

    private fun publish() {
        if (session.maintaining != status.maintaining) keepAlive(session.maintaining)
        status = readStatus()
        if (!status.ready || locked || preview?.baseline != engine.settings) preview = null
    }

    private fun protections() {
        if (protected && elapsedRealtime() - lastTouch >= 30_000L) locked = true
        engine.guard.strongLock = locked
        engine.guard.limits = limits
        engine.guard.lockedSides = mapper.protocolSides(sides)
    }

    fun interact() {
        protections()
        if (!locked) lastTouch = elapsedRealtime()
    }

    private val timer = object : Runnable {
        override fun run() {
            protections()
            session.tick()
            publish()
            if (foreground || session.maintaining) handler.postDelayed(this, if (foreground) 100L else 1000L)
        }
    }

    fun start(canConnect: Boolean, onFeedback: (Feedback) -> Unit) {
        handler.removeCallbacks(timer)
        foreground = true
        feedback = onFeedback
        if (canConnect) session.foreground()
        timer.run()
    }

    fun background() {
        Log.i("G612", "后台保持连接：${session.maintaining}")
        foreground = false
        feedback = null
        if (protected) locked = true
        dismiss()
        session.background()
        clearScan()
        publish()
    }

    private fun clearScan() {
        scanning = false
        scanMessage = ""
        devices.clear()
    }

    fun exit() {
        Log.i("G612", "退出任务，释放连接")
        handler.removeCallbacks(timer)
        session.release(manual = false)
        clearScan()
        publish()
    }

    fun disconnect() {
        Log.i("G612", "手动断开，暂停自动重连")
        prefs.edit().putBoolean("paused", true).apply()
        session.release(manual = true)
        clearScan()
        publish()
    }

    override fun disconnected(reason: String) {
        session.disconnected(reason)
        publish()
    }

    fun access(device: Device?) = action {
        if (device == null) {
            require(!session.maintaining) { "请先断开当前连接" }
            devices.clear()
            scanning = true
            scanMessage = "正在搜索附近床垫…"
            transport.scan()
        } else {
            clearScan()
            if (device.address == bound?.address) prefs.edit().putBoolean("paused", false).apply()
            session.connect(device)
        }
    }

    override fun found(device: Device) { devices[device.address] = device }
    override fun scanEnded(reason: String) { scanning = false; scanMessage = reason }
    fun cancelScan() { transport.stopScan(); scanEnded("已结束扫描") }
    override fun subscribed(device: Device) {
        if (bound != device) store.bind(device)
        prefs.edit().putBoolean("paused", false).apply()
        bound = device
        session.subscribed(device)
        publish()
    }

    fun forget() = action {
        session.forget(); store.bind(null); bound = null; clearScan()
    }

    override fun frame(frame: Frame, receivedAt: Long) {
        session.frame(frame, receivedAt)
        publish()
    }

    override fun written(success: Boolean) { engine.writeResult(success); publish() }

    private fun action(block: () -> Unit) {
        interact()
        if (!foreground || locked || engine.plan != null) return
        try { block() } catch (rejected: IllegalArgumentException) { notice(rejected.message ?: "操作未执行") }
        publish()
    }

    fun toggleProtection() = action {
        protected = !protected
        locked = protected
        prefs.edit().putBoolean("protect", protected).apply()
        protections()
    }
    fun unlock() { lastTouch = elapsedRealtime(); locked = false; protections() }
    fun toggleSide(side: Int) = action {
        sides = if (side in sides) sides - side else sides + side
        prefs.edit().putBoolean("lock$side", side in sides).apply()
        protections()
    }
    fun changeOrientation(value: OrientationConfig) = action {
        dismiss()
        store.orientation = value
        mapper = ZoneOrientationMapper(value)
        protections()
    }
    fun changeLimits(value: Limits) = action {
        limits = value
        prefs.edit().putInt("min", value.low).putInt("max", value.high).apply()
        protections()
    }
    fun toggleHaptics() = action {
        haptics = !haptics
        prefs.edit().putBoolean("haptics", haptics).apply()
    }
    fun rename(zone: Int, value: String) = action {
        names = names.toMutableList().apply { this[zone] = value.trim().ifBlank { "${zone % 6 + 1} 区" } }
        prefs.edit().putString("zone$zone", names[zone]).apply()
    }
    fun save(name: String, scope: Scope) = action {
        engine.tick()
        require(engine.phase == Phase.Ready && name.isNotBlank()) { "请先同步并填写名称" }
        val preset = Preset(name.trim(), scope, scope.zones.map { engine.settings[mapper.uiToProtocol(it)] })
        updatePresets(presets.filterNot { it.name == preset.name && it.scope == scope } + preset)
    }
    fun delete(preset: Preset) = action { updatePresets(presets - preset) }
    private fun updatePresets(next: List<Preset>) {
        require(store.savePresets(next)) { "预设存储失败" }
        presets = next
    }
    fun preview(targets: Map<Int, Int>) = action { preview = engine.preview(mapper.protocolTargets(targets)) }
    fun restore() = action { preview = engine.restore() }
    fun dismiss() { preview = null }
    fun confirm(plan: Plan) = action { if (preview == plan) { dismiss(); engine.confirm(plan) } }
    fun nudge(zone: Int, delta: Int) = action { engine.nudge(mapper.uiToProtocol(zone), delta) }
    fun stop() { engine.stop(); publish() }
}
