package android.content

import java.lang.reflect.Proxy

@Suppress("UNUSED_PARAMETER")
class Context {
    private val values = mutableMapOf<String, Any?>()
    val contentResolver: ContentResolver? = null

    fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        val editor = SharedPreferences.Editor::class.java
        val prefs = SharedPreferences::class.java
        return Proxy.newProxyInstance(prefs.classLoader, arrayOf(prefs, editor)) { proxy, method, args ->
            when (method.name) {
                "getString", "getInt", "getBoolean" -> values[args[0]] ?: args[1]
                "putString", "putInt", "putBoolean" -> proxy.also { values[args[0] as String] = args[1] }
                "edit" -> proxy
                "remove" -> proxy.also { values.remove(args[0]) }
                "apply" -> null
                "commit" -> true
                else -> error("Unexpected preference operation: $method")
            }
        } as SharedPreferences
    }
}
