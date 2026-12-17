package android.content

import android.os.Looper
import java.io.File
import java.util.concurrent.ConcurrentHashMap

open class Context(
    private val baseDataDir: File = defaultTsumugiDataDir(),
    private val pkgName: String = "com.tsumugi.app"
) {
    private val prefsCache = ConcurrentHashMap<String, SharedPreferences>()

    open val applicationContext: Context get() = this
    open val packageName: String get() = pkgName
    open val filesDir: File get() = File(baseDataDir, "files").apply { mkdirs() }
    open val noBackupFilesDir: File get() = File(baseDataDir, "no_backup").apply { mkdirs() }
    open val cacheDir: File get() = File(baseDataDir, "cache").apply { mkdirs() }
    open val codeCacheDir: File get() = File(baseDataDir, "code_cache").apply { mkdirs() }
    open val externalCacheDir: File get() = File(baseDataDir, "external_cache").apply { mkdirs() }
    open val classLoader: ClassLoader get() = this::class.java.classLoader
    open val mainLooper: Looper get() = Looper.getMainLooper()

    open fun getExternalFilesDir(type: String?): File =
        (if (type.isNullOrBlank()) File(baseDataDir, "external_files") else File(baseDataDir, "external_files/$type")).apply { mkdirs() }

    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        val safe = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return prefsCache.computeIfAbsent(safe) {
            FileSharedPreferences(File(File(baseDataDir, "prefs"), "$safe.json"))
        }
    }

    open fun getString(resId: Int): String = ""
    open fun getString(resId: Int, vararg formatArgs: Any?): String = ""

    companion object {
        const val MODE_PRIVATE: Int = 0
        const val MODE_APPEND: Int = 32768

        fun defaultTsumugiDataDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val root = when {
                "win" in os -> System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { File(it, "Tsumugi") }
                    ?: File(System.getProperty("user.home"), "AppData/Roaming/Tsumugi")
                "mac" in os -> File(System.getProperty("user.home"), "Library/Application Support/Tsumugi")
                else -> System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let { File(it, "tsumugi") }
                    ?: File(System.getProperty("user.home"), ".local/share/tsumugi")
            }
            return root.apply { mkdirs() }
        }
    }
}

open class ContextWrapper(private val base: Context) : Context() {
    override val applicationContext: Context get() = base.applicationContext
    override val packageName: String get() = base.packageName
    override val filesDir: File get() = base.filesDir
    override val noBackupFilesDir: File get() = base.noBackupFilesDir
    override val cacheDir: File get() = base.cacheDir
    override val codeCacheDir: File get() = base.codeCacheDir
    override val externalCacheDir: File get() = base.externalCacheDir
    override val classLoader: ClassLoader get() = base.classLoader
    override val mainLooper: Looper get() = base.mainLooper
    override fun getExternalFilesDir(type: String?): File = base.getExternalFilesDir(type)
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = base.getSharedPreferences(name, mode)
    override fun getString(resId: Int): String = base.getString(resId)
    override fun getString(resId: Int, vararg formatArgs: Any?): String = base.getString(resId, *formatArgs)
}
