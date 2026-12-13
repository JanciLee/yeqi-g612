package local.g612

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.widget.Toast
import local.g612.transport.BleMattressTransport

class NightApplication : Application() {
    val controller by lazy {
        Controller(LocalStore(this), { BleMattressTransport(this, it) }, ::notice, ::keepAlive)
    }

    fun notice(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun keepAlive(enabled: Boolean) {
        val service = Intent(this, ConnectionService::class.java)
        if (!enabled) stopService(service)
        else runCatching { startService(service) }.onFailure { notice("无法启动后台保活，请保持应用在前台") }
    }
}

class ConnectionService : Service() {
    private val app get() = application as NightApplication

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!app.controller.status.maintaining) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val channel = NotificationChannel("connection", "床垫连接", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, channel.id)
            .setSmallIcon(R.drawable.bed)
            .setContentTitle("夜栖 · 正在保持床垫连接")
            .setContentText("点按返回应用，可在设备页断开连接")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        runCatching { startForeground(1, notification) }.onFailure {
            app.notice("系统限制了后台保活，请保持应用在前台")
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        app.controller.exit()
        stopSelf()
    }
}
