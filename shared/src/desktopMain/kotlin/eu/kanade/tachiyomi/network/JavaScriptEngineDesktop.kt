package eu.kanade.tachiyomi.network

import android.content.Context
import com.dokar.quickjs.QuickJs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Desktop JavaScript evaluator powered by QuickJS (ES2023, embedded native binaries).
 */
actual class JavaScriptEngine actual constructor(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    actual suspend fun <T> evaluate(script: String): T = withContext(Dispatchers.Default) {
        val rawResult: String? = QuickJs.create(Dispatchers.Default).use { qjs ->
            val wrapped = """
                (function() {
                    var __r = ($script);
                    if (__r === undefined || __r === null) return null;
                    return typeof __r === 'string' ? JSON.stringify(__r) : JSON.stringify(__r);
                })()
            """.trimIndent()
            qjs.evaluate<String?>(wrapped)
        }
        val parsed: Any? = parseResult(rawResult)
        @Suppress("UNCHECKED_CAST")
        parsed as T
    }

    private fun parseResult(raw: String?): Any? {
        if (raw == null || raw == "null" || raw == "undefined") return null
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull()
        if (element is JsonPrimitive) {
            if (element.isString) return element.content
            element.booleanOrNull?.let { return it }
            element.intOrNull?.let { return it }
            element.longOrNull?.let { return it }
            element.doubleOrNull?.let { return it }
            return element.content
        }
        return raw
    }
}
