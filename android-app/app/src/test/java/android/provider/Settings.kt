package android.provider

import android.content.ContentResolver

class Settings {
    object Global {
        @Suppress("UNUSED_PARAMETER")
        @JvmStatic fun getInt(resolver: ContentResolver?, key: String, fallback: Int) = 1
    }
}
