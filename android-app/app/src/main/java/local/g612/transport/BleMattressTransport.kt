@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package local.g612.transport

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build.VERSION.SDK_INT
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.UUID
import local.g612.protocol.Frames
import local.g612.protocol.Step

private fun uuid(short: String) = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")
private val serviceId = uuid("fff0")
private val notifyId = uuid("fff1")
private val writeId = uuid("fff2")
private val cccdId = uuid("2902")

@SuppressLint("MissingPermission")
class BleMattressTransport(private val context: Context, private val listener: MattressTransport.Listener) : MattressTransport {
    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanning: ScanCallback? = null
    private var active: BluetoothGatt? = null
    private var writer: BluetoothGattCharacteristic? = null
    private val scanTimeout = Runnable { endScan("扫描完成") }
    private val connectionTimeout = Runnable { fail("连接超时，请检查床垫是否被占用") }
    private val subscriptionTimeout = Runnable { fail("发现服务或订阅超时") }
    private val balance = Runnable {
        runCatching { active?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED) }
    }

    override fun scan() {
        stopScan()
        val callback = object : ScanCallback() {
            override fun onScanFailed(errorCode: Int) {
                main.post { if (scanning === this) endScan("扫描失败 · $errorCode") }
            }

            override fun onScanResult(callbackType: Int, result: ScanResult) {
                main.post {
                    if (scanning !== this) return@post
                    try {
                        val name = result.scanRecord?.deviceName ?: result.device.name.orEmpty()
                        val matches = result.scanRecord?.serviceUuids?.any { it.uuid == serviceId } == true
                        if (name.startsWith("FCB_") || matches) {
                            listener.found(Device(result.device.address, name.ifBlank { "FFF0 床垫" }))
                        }
                    } catch (_: SecurityException) { endScan("蓝牙权限已撤销") }
                }
            }
        }
        scanning = callback
        try {
            val scanner = adapter?.bluetoothLeScanner ?: return endScan("请先开启蓝牙")
            scanner.startScan(callback)
            main.postDelayed(scanTimeout, 12_000L)
        } catch (_: RuntimeException) { endScan("请检查蓝牙权限和开关") }
    }

    private fun endScan(reason: String) {
        stopScan()
        listener.scanEnded(reason)
    }

    override fun stopScan() {
        main.removeCallbacks(scanTimeout)
        val callback = scanning ?: return
        scanning = null
        runCatching { adapter?.bluetoothLeScanner?.stopScan(callback) }
    }

    override fun connect(device: Device) {
        close()
        try {
            val remote = adapter?.takeIf { it.isEnabled }?.getRemoteDevice(device.address) ?: return fail("请先开启蓝牙")
            active = remote.connectGatt(context, false, Session(device), BluetoothDevice.TRANSPORT_LE)
                ?: return fail("无法建立连接")
            main.postDelayed(connectionTimeout, 35_000L)
        } catch (_: RuntimeException) { fail("无法连接，请检查蓝牙和权限") }
    }

    private fun fail(reason: String) {
        Log.w("G612", reason)
        close()
        listener.disconnected(reason)
    }

    override fun close() {
        stopScan()
        main.removeCallbacks(connectionTimeout)
        main.removeCallbacks(subscriptionTimeout)
        main.removeCallbacks(balance)
        val gatt = active
        active = null
        writer = null
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
    }

    override fun send(step: Step): Boolean {
        val gatt = active ?: return false
        val characteristic = writer ?: return false
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (SDK_INT >= 33) gatt.writeCharacteristic(characteristic, step.encode(), type) == BluetoothStatusCodes.SUCCESS
        else {
            characteristic.writeType = type
            characteristic.value = step.encode()
            gatt.writeCharacteristic(characteristic)
        }
    }

    private inner class Session(val device: Device) : BluetoothGattCallback() {
        private val decoder = Frames()
        private var connected = false
        private var discovering = false
        private var control: BluetoothGattCharacteristic? = null
        private fun dispatch(gatt: BluetoothGatt, action: () -> Unit) {
            main.post {
                if (active !== gatt) return@post
                try { action() } catch (_: SecurityException) { fail("蓝牙权限已撤销") }
                catch (_: IllegalStateException) { fail("蓝牙状态异常") }
            }
        }

        private fun discover(gatt: BluetoothGatt) {
            if (discovering) return
            discovering = true
            if (!gatt.discoverServices()) fail("无法发现服务")
        }

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) = dispatch(gatt) {
            if (status != 0 || newState == BluetoothProfile.STATE_DISCONNECTED) fail("连接断开 · GATT $status")
            else if (newState == BluetoothProfile.STATE_CONNECTED && !connected) {
                connected = true
                main.removeCallbacks(connectionTimeout)
                main.postDelayed(subscriptionTimeout, 15_000L)
                if (!gatt.requestMtu(128)) discover(gatt)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) = dispatch(gatt) { discover(gatt) }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = dispatch(gatt) {
            val service = gatt.getService(serviceId)
            val notify = service?.getCharacteristic(notifyId)
            val write = service?.getCharacteristic(writeId)
            val descriptor = notify?.getDescriptor(cccdId)
            if (status != 0 || notify == null || write == null || descriptor == null ||
                notify.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0 ||
                write.properties and BluetoothGattCharacteristic.PROPERTY_WRITE == 0) {
                return@dispatch fail("未找到兼容的 FFF0 / FFF1 / FFF2 服务")
            }
            control = write
            if (!gatt.setCharacteristicNotification(notify, true)) return@dispatch fail("无法启用通知")
            val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            val accepted = if (SDK_INT >= 33) gatt.writeDescriptor(descriptor, enable) == BluetoothStatusCodes.SUCCESS
            else {
                descriptor.value = enable
                gatt.writeDescriptor(descriptor)
            }
            if (!accepted) fail("订阅被拒绝")
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = dispatch(gatt) {
            if (status != 0 || descriptor.uuid != cccdId) return@dispatch fail("订阅失败 · $status")
            main.removeCallbacks(subscriptionTimeout)
            main.postDelayed(balance, 3000L)
            writer = control
            listener.subscribed(device)
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) = dispatch(gatt) {
            if (characteristic.uuid == writeId) listener.written(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (SDK_INT < 33) packet(gatt, characteristic, characteristic.value ?: return)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            packet(gatt, characteristic, value)
        }

        private fun packet(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            val receivedAt = SystemClock.elapsedRealtime()
            val bytes = value.copyOf()
            dispatch(gatt) {
                if (writer != null && characteristic.uuid == notifyId) {
                    decoder.accept(bytes).forEach { listener.frame(it, receivedAt) }
                }
            }
        }
    }
}
