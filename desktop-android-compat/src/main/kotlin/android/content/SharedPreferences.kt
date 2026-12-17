package android.content

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

interface SharedPreferences {
    interface OnSharedPreferenceChangeListener {
        fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?)
    }

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }

    val all: MutableMap<String, *>
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): MutableSet<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    operator fun contains(key: String): Boolean
    fun edit(): Editor
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)
    fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)
}

internal class FileSharedPreferences(private val file: File) : SharedPreferences {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val values = ConcurrentHashMap<String, Any>()
    private val listeners = CopyOnWriteArraySet<SharedPreferences.OnSharedPreferenceChangeListener>()
    private val lock = Any()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        if (!file.isFile) return
        runCatching {
            val root = json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
            root.forEach { (k, el) ->
                val obj = el as? JsonObject ?: return@forEach
                val type = obj["t"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val v = obj["v"] ?: return@forEach
                when (type) {
                    "s" -> v.jsonPrimitive.contentOrNull?.let { values[k] = it }
                    "i" -> v.jsonPrimitive.intOrNull?.let { values[k] = it }
                    "l" -> v.jsonPrimitive.longOrNull?.let { values[k] = it }
                    "f" -> v.jsonPrimitive.floatOrNull?.let { values[k] = it }
                    "b" -> v.jsonPrimitive.booleanOrNull?.let { values[k] = it }
                    "set" -> {
                        val set = v.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }.toMutableSet()
                        values[k] = set
                    }
                }
            }
        }
    }

    private fun saveToDisk() {
        val map = LinkedHashMap<String, JsonElement>()
        values.forEach { (k, v) ->
            val entry: JsonObject? = when (v) {
                is String -> JsonObject(mapOf("t" to JsonPrimitive("s"), "v" to JsonPrimitive(v)))
                is Int -> JsonObject(mapOf("t" to JsonPrimitive("i"), "v" to JsonPrimitive(v)))
                is Long -> JsonObject(mapOf("t" to JsonPrimitive("l"), "v" to JsonPrimitive(v)))
                is Float -> JsonObject(mapOf("t" to JsonPrimitive("f"), "v" to JsonPrimitive(v)))
                is Boolean -> JsonObject(mapOf("t" to JsonPrimitive("b"), "v" to JsonPrimitive(v)))
                is Set<*> -> JsonObject(
                    mapOf(
                        "t" to JsonPrimitive("set"),
                        "v" to JsonArray(v.mapNotNull { it?.toString() }.map { JsonPrimitive(it) })
                    )
                )
                else -> null
            }
            if (entry != null) map[k] = entry
        }
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(JsonObject(map).toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    override val all: MutableMap<String, *> get() = HashMap(values)

    override fun getString(key: String, defValue: String?): String? =
        (values[key] as? String) ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): MutableSet<String>? =
        (values[key] as? Set<String>)?.toMutableSet() ?: defValues?.toMutableSet()

    override fun getInt(key: String, defValue: Int): Int = when (val v = values[key]) {
        is Int -> v
        is Long -> v.toInt()
        else -> defValue
    }

    override fun getLong(key: String, defValue: Long): Long = when (val v = values[key]) {
        is Long -> v
        is Int -> v.toLong()
        else -> defValue
    }

    override fun getFloat(key: String, defValue: Float): Float = when (val v = values[key]) {
        is Float -> v
        is Number -> v.toFloat()
        else -> defValue
    }

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        (values[key] as? Boolean) ?: defValue

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun edit(): SharedPreferences.Editor = EditorImpl()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners.add(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners.remove(listener)
    }

    private inner class EditorImpl : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private var clearRequested = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor = apply {
            pending[key] = values?.toMutableSet()
        }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { pending[key] = value }
        override fun remove(key: String): SharedPreferences.Editor = apply { pending[key] = null }
        override fun clear(): SharedPreferences.Editor = apply { clearRequested = true }

        override fun commit(): Boolean {
            val changedKeys = mutableListOf<String>()
            synchronized(lock) {
                if (clearRequested) {
                    changedKeys.addAll(values.keys)
                    values.clear()
                }
                pending.forEach { (k, v) ->
                    if (v == null) {
                        if (values.remove(k) != null) changedKeys.add(k)
                    } else {
                        values[k] = v
                        changedKeys.add(k)
                    }
                }
                saveToDisk()
            }
            changedKeys.distinct().forEach { key ->
                listeners.forEach { it.onSharedPreferenceChanged(this@FileSharedPreferences, key) }
            }
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
