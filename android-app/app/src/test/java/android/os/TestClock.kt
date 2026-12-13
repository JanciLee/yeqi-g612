package android.os

object SystemClock {
    var now = 0L
    @JvmStatic fun elapsedRealtime() = now
}

class Looper {
    val thread: Thread = Thread.currentThread()

    companion object {
        private val main = Looper()
        @JvmStatic fun getMainLooper() = main
        @JvmStatic fun myLooper() = main
    }
}

@Suppress("UNUSED_PARAMETER")
class Handler(looper: Looper) {
    fun removeCallbacks(callback: Runnable) = Unit
    fun postDelayed(callback: Runnable, delay: Long) = true
}
