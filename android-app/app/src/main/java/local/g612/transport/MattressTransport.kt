package local.g612.transport

import local.g612.protocol.Frame
import local.g612.protocol.Step

data class Device(val address: String, val name: String)

interface MattressTransport {
    interface Listener {
        fun found(device: Device)
        fun scanEnded(reason: String)
        fun subscribed(device: Device)
        fun frame(frame: Frame, receivedAt: Long)
        fun written(success: Boolean)
        fun disconnected(reason: String)
    }

    fun scan()
    fun stopScan()
    fun connect(device: Device)
    fun send(step: Step): Boolean
    fun close()
}
