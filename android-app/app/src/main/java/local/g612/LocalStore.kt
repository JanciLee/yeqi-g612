package local.g612

import android.content.Context
import android.provider.Settings
import local.g612.engine.Journal
import local.g612.engine.Snapshot
import local.g612.transport.Device
import org.json.JSONArray
import org.json.JSONObject

enum class Scope(val label: String, val zones: IntRange) {
    BOTH("双人整床", 0..11), LEFT("仅左侧", 0..5), RIGHT("仅右侧", 6..11)
}

enum class Firmness(val label: String, val pressure: Int) {
    SOFT("软", 2000), MEDIUM("中", 4000), HARD("硬", 6000);

    fun targets(scope: Scope) = scope.zones.associateWith { pressure }
}

data class Preset(val name: String, val scope: Scope, val values: List<Int>) {
    fun targets() = scope.zones.zip(values).toMap()
}

private fun JSONArray.ints() = List(length()) { getInt(it) }

class LocalStore(context: Context) : Journal {
    val prefs = context.getSharedPreferences("night", Context.MODE_PRIVATE)
    var orientation: OrientationConfig
        get() = OrientationConfig(prefs.getBoolean("swapSides", false), prefs.getBoolean("reverseHeadFoot", false))
        set(value) {
            prefs.edit().putBoolean("swapSides", value.swapSides)
                .putBoolean("reverseHeadFoot", value.reverseHeadFoot).apply()
        }
    private val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    var bound: Device? = prefs.getString("mac", null)?.let { Device(it, prefs.getString("name", null) ?: "G612") }
        private set

    fun bind(device: Device?) {
        val edit = prefs.edit().putString("mac", device?.address).putString("name", device?.name)
        if (device == null) edit.remove(snapshotKey)
        edit.apply()
        bound = device
    }

    override fun times(): List<Long> {
        val raw = prefs.getString("times", null) ?: return emptyList()
        val sameBoot = prefs.getInt("boot", -2) == boot
        return runCatching {
            val saved = JSONArray(raw)
            List(saved.length()) { if (sameBoot) saved.getLong(it) else 0L }
        }.getOrElse { List(24) { 0L } }
    }

    override fun saveTimes(times: List<Long>) = prefs.edit().putInt("boot", boot)
        .putString("times", JSONArray(times).toString()).commit()

    private val snapshotKey get() = "snapshot.${bound?.address}"
    override fun snapshot(): Snapshot? = runCatching {
        val record = JSONObject(prefs.getString(snapshotKey, null) ?: return null)
        val confirmed = record.getJSONObject("confirmed")
        Snapshot(record.getJSONArray("before").ints(), confirmed.keys().asSequence().associate { it.toInt() to confirmed.getInt(it) })
    }.getOrNull()

    override fun saveSnapshot(snapshot: Snapshot): Boolean {
        if (bound == null) return false
        val record = JSONObject().put("before", JSONArray(snapshot.before))
            .put("confirmed", JSONObject(snapshot.confirmed.mapKeys { it.key.toString() }))
        return prefs.edit().putString(snapshotKey, record.toString()).commit()
    }

    fun presets(): List<Preset> = runCatching {
        val array = JSONArray(prefs.getString("presets", "[]"))
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            Preset(item.getString("name"), Scope.valueOf(item.getString("scope")), item.getJSONArray("values").ints())
        }.filter { it.values.size == it.scope.zones.count() }
    }.getOrDefault(emptyList())

    fun savePresets(presets: List<Preset>): Boolean {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(JSONObject().put("name", preset.name).put("scope", preset.scope.name).put("values", JSONArray(preset.values)))
        }
        return prefs.edit().putString("presets", array.toString()).commit()
    }
}
