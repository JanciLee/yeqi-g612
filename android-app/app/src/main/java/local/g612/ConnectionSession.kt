package local.g612

import local.g612.engine.ControlEngine
import local.g612.engine.Phase
import local.g612.protocol.Frame
import local.g612.transport.Device
import local.g612.transport.MattressTransport

internal class ConnectionSession(
    private val transport: MattressTransport,
    private val engine: ControlEngine,
    private val clock: () -> Long,
    private var bound: Device?,
    paused: Boolean
) {
    private var target = bound.takeUnless { paused }
    private var active = false
    private var retryAt: Long? = null
    private var delayMs = 1000L
    private var lastFrame: Long? = null
    var reconnecting = false
        private set
    val maintaining get() = active || retryAt != null

    fun foreground() {
        if (!active) target?.let { connect(it, true) }
    }

    fun background() {
        engine.stop()
        transport.stopScan()
    }

    fun connect(device: Device, automatic: Boolean = false) {
        if (!automatic) {
            delayMs = 1000L
            target = bound?.takeIf { device.address == it.address }
        }
        transport.stopScan()
        retryAt = null
        lastFrame = null
        reconnecting = automatic
        active = true
        engine.connecting()
        transport.connect(device)
    }

    fun subscribed(device: Device) {
        bound = device
        target = device
        lastFrame = clock()
        reconnecting = false
        engine.subscribed()
    }

    fun forget() {
        release(manual = true)
        bound = null
    }

    fun frame(frame: Frame, receivedAt: Long) {
        val previous = lastFrame ?: return
        lastFrame = maxOf(previous, receivedAt)
        engine.receive(frame, receivedAt)
        if (engine.phase == Phase.Ready) delayMs = 1000L
    }

    fun disconnected(reason: String) {
        active = false
        lastFrame = null
        engine.disconnected(reason)
        reconnecting = target != null
        if (reconnecting) {
            retryAt = clock() + delayMs
            delayMs = minOf(delayMs * 2, 8000L)
        } else retryAt = null
    }

    fun release(manual: Boolean) {
        if (manual) target = null
        transport.close()
        active = false
        lastFrame = null
        retryAt = null
        reconnecting = false
        delayMs = 1000L
        engine.disconnected("连接已释放")
    }

    fun tick() {
        val now = clock()
        if (lastFrame?.let { now - it >= 15_000L } == true) {
            transport.close()
            disconnected("连续 15 秒未收到有效通知")
        }
        if (retryAt?.let { now >= it } == true) target?.let { connect(it, true) }
        engine.tick()
    }
}
