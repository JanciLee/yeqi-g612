package local.g612

import android.Manifest.permission.*
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build.VERSION.SDK_INT
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import local.g612.engine.Feedback
import local.g612.transport.Device
import local.g612.ui.NightApp

class MainActivity : ComponentActivity() {
    private val controller get() = (application as NightApplication).controller
    private var pending: Device? = null
    private val permissions = if (SDK_INT >= 31) arrayOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT) else arrayOf(ACCESS_FINE_LOCATION)
    private val request = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted()) access(pending) else notice("请在系统设置中允许${if (SDK_INT >= 31) "附近设备" else "定位"}权限")
    }

    private fun granted() = permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    private fun notice(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    @Suppress("DEPRECATION")
    private fun access(device: Device?) {
        if (!granted()) {
            pending = device
            request.launch(permissions)
            return
        }
        if (device == null && SDK_INT < 31) {
            val enabled = if (SDK_INT >= 28) getSystemService(LocationManager::class.java).isLocationEnabled
            else Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
            if (!enabled) return notice("请先打开系统定位开关，再扫描附近床垫")
        }
        controller.access(device)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent { NightApp(controller, ::access) }
    }

    override fun onStart() {
        super.onStart()
        controller.start(SDK_INT < 31 || granted()) { event ->
            val effect = when (event) {
                Feedback.START -> HapticFeedbackConstants.VIRTUAL_KEY
                Feedback.CONFIRMED -> HapticFeedbackConstants.CLOCK_TICK
                Feedback.INTERRUPTED -> HapticFeedbackConstants.LONG_PRESS
            }
            window.decorView.performHapticFeedback(effect)
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        controller.interact()
    }

    override fun onStop() { controller.background(); super.onStop() }
    override fun onDestroy() {
        if (isFinishing) controller.exit()
        super.onDestroy()
    }
}
