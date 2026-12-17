package eu.kanade.tachiyomi.network

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.coroutines.resume

/**
 * 16 KB page-size safe JavaScript evaluator using Android's system WebView (no legacy native .so).
 */
actual class JavaScriptEngine actual constructor(private val context: Context) {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    @SuppressLint("SetJavaScriptEnabled")
    actual suspend fun <T> evaluate(script: String): T = withContext(Dispatchers.Main) {
        val rawResult: String? = suspendCancellableCoroutine { cont ->
            val webView = WebView(context.applicationContext)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = false
            webView.settings.allowFileAccess = false
            webView.settings.allowContentAccess = false
            val wrapped = "(function(){ return ($script); })()"
            webView.evaluateJavascript(wrapped) { value ->
                runCatching { webView.destroy() }
                if (cont.isActive) cont.resume(value)
            }
            cont.invokeOnCancellation {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching { webView.destroy() }
                }
            }
        }

        val parsed: Any? = parseWebViewResult(rawResult)
        @Suppress("UNCHECKED_CAST")
        parsed as T
    }

    private fun parseWebViewResult(raw: String?): Any? {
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
