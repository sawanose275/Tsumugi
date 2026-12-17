package android.os

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

object Build {
    @JvmField val MANUFACTURER: String = "Desktop"
    @JvmField val MODEL: String = System.getProperty("os.name") ?: "PC"
    @JvmField val BRAND: String = "Tsumugi"
    @JvmField val DEVICE: String = "desktop"
    @JvmField val SUPPORTED_ABIS: Array<String> = arrayOf(System.getProperty("os.arch") ?: "x86_64")

    object VERSION {
        @JvmField val SDK_INT: Int = 34
        @JvmField val RELEASE: String = "14"
    }

    object VERSION_CODES {
        const val N: Int = 24
        const val O: Int = 26
        const val P: Int = 28
        const val Q: Int = 29
        const val R: Int = 30
        const val S: Int = 31
        const val TIRAMISU: Int = 33
        const val UPSIDE_DOWN_CAKE: Int = 34
    }
}

object SystemClock {
    private val bootNanos = System.nanoTime()

    @JvmStatic
    fun elapsedRealtime(): Long = (System.nanoTime() - bootNanos) / 1_000_000L

    @JvmStatic
    fun uptimeMillis(): Long = elapsedRealtime()

    @JvmStatic
    fun sleep(ms: Long) {
        try {
            Thread.sleep(ms.coerceAtLeast(0L))
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}

class Looper private constructor() {
    companion object {
        private val main = Looper()

        @JvmStatic
        fun getMainLooper(): Looper = main

        @JvmStatic
        fun myLooper(): Looper? = if (SwingUtilities.isEventDispatchThread()) main else null
    }
}

open class Handler(val looper: Looper = Looper.getMainLooper()) {
    constructor() : this(Looper.getMainLooper())

    open fun post(r: Runnable): Boolean {
        SwingUtilities.invokeLater(r)
        return true
    }

    open fun postDelayed(r: Runnable, delayMillis: Long): Boolean {
        scheduler.schedule({ SwingUtilities.invokeLater(r) }, delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
        return true
    }

    open fun removeCallbacks(r: Runnable) {}

    companion object {
        private val scheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "tsumugi-compat-handler").apply { isDaemon = true }
        }
    }
}

class Bundle {
    private val map = LinkedHashMap<String, Any?>()

    fun putString(key: String, value: String?) { map[key] = value }
    fun getString(key: String): String? = map[key] as? String
    fun getString(key: String, defaultValue: String): String = (map[key] as? String) ?: defaultValue
    fun putInt(key: String, value: Int) { map[key] = value }
    fun getInt(key: String, defaultValue: Int = 0): Int = (map[key] as? Int) ?: defaultValue
    fun putBoolean(key: String, value: Boolean) { map[key] = value }
    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean = (map[key] as? Boolean) ?: defaultValue
    fun containsKey(key: String): Boolean = map.containsKey(key)
    fun keySet(): Set<String> = map.keys
}

interface Parcelable {
    fun describeContents(): Int = 0
}
