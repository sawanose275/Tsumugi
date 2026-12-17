package android.webkit

import android.content.Context
import android.net.Uri
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class JavascriptInterface

fun interface ValueCallback<T> {
    fun onReceiveValue(value: T)
}

interface WebResourceRequest {
    val url: Uri
    val isForMainFrame: Boolean get() = true
    val method: String get() = "GET"
    val requestHeaders: Map<String, String> get() = emptyMap()
    fun hasGesture(): Boolean = false
}

open class WebResourceResponse(
    open var mimeType: String?,
    open var encoding: String?,
    open var statusCode: Int = 200,
    open var reasonPhrase: String = "OK",
    open var responseHeaders: Map<String, String> = emptyMap(),
    open var data: InputStream? = null
) {
    constructor(mimeType: String?, encoding: String?, data: InputStream?) :
        this(mimeType, encoding, 200, "OK", emptyMap(), data)
}

open class WebSettings {
    var javaScriptEnabled: Boolean = true
    var domStorageEnabled: Boolean = true
    var databaseEnabled: Boolean = true
    var allowFileAccess: Boolean = false
    var allowContentAccess: Boolean = false
    var useWideViewPort: Boolean = true
    var loadWithOverviewMode: Boolean = true
    var userAgentString: String = DEFAULT_UA

    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        @JvmStatic
        fun getDefaultUserAgent(context: Context?): String = DEFAULT_UA
    }
}

open class WebViewClient {
    open fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? = null
    open fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
    open fun onPageFinished(view: WebView?, url: String?) {}
    open fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {}
}

open class WebView(val context: Context) {
    val settings: WebSettings = WebSettings()
    var webViewClient: WebViewClient = WebViewClient()
    var url: String? = null
        private set

    fun loadUrl(url: String) {
        this.url = url
        webViewClient.onPageFinished(this, url)
    }

    fun loadUrl(url: String, additionalHttpHeaders: Map<String, String>) {
        loadUrl(url)
    }

    fun loadDataWithBaseURL(baseUrl: String?, data: String, mimeType: String?, encoding: String?, historyUrl: String?) {
        this.url = baseUrl
        webViewClient.onPageFinished(this, baseUrl)
    }

    fun evaluateJavascript(script: String, resultCallback: ValueCallback<String?>?) {
        resultCallback?.onReceiveValue(null)
    }

    fun addJavascriptInterface(obj: Any, name: String) {}
    fun removeJavascriptInterface(name: String) {}
    fun stopLoading() {}
    fun destroy() {}
}

open class CookieManager private constructor() {
    private val cookiesByHost = ConcurrentHashMap<String, MutableList<Cookie>>()

    open fun setAcceptCookie(accept: Boolean) {}
    open fun setAcceptThirdPartyCookies(webview: WebView?, accept: Boolean) {}

    open fun setCookie(url: String, value: String?) {
        val httpUrl = url.toHttpUrlOrNull() ?: return
        val raw = value ?: return
        val parsed = Cookie.parse(httpUrl, raw) ?: return
        val list = cookiesByHost.computeIfAbsent(parsed.domain.lowercase()) { mutableListOf() }
        synchronized(list) {
            list.removeAll { it.name == parsed.name && it.path == parsed.path }
            if (parsed.expiresAt > System.currentTimeMillis()) {
                list.add(parsed)
            }
        }
    }

    open fun getCookie(url: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        val now = System.currentTimeMillis()
        val matched = LinkedHashMap<String, String>()
        cookiesByHost.values.forEach { list ->
            synchronized(list) {
                list.removeAll { it.expiresAt <= now }
                list.filter { it.matches(httpUrl) }.forEach { c ->
                    matched[c.name] = "${c.name}=${c.value}"
                }
            }
        }
        return if (matched.isEmpty()) null else matched.values.joinToString("; ")
    }

    open fun removeAllCookies(callback: ValueCallback<Boolean>?) {
        cookiesByHost.clear()
        callback?.onReceiveValue(true)
    }

    open fun removeSessionCookies(callback: ValueCallback<Boolean>?) {
        cookiesByHost.values.forEach { list ->
            synchronized(list) { list.removeAll { !it.persistent } }
        }
        callback?.onReceiveValue(true)
    }

    open fun flush() {}

    companion object {
        private val instance = CookieManager()

        @JvmStatic
        fun getInstance(): CookieManager = instance
    }
}

object URLUtil {
    @JvmStatic fun isHttpUrl(url: String?): Boolean = url != null && url.startsWith("http://", ignoreCase = true)
    @JvmStatic fun isHttpsUrl(url: String?): Boolean = url != null && url.startsWith("https://", ignoreCase = true)
    @JvmStatic fun isNetworkUrl(url: String?): Boolean = isHttpUrl(url) || isHttpsUrl(url)
    @JvmStatic fun isValidUrl(url: String?): Boolean = !url.isNullOrBlank() && (isNetworkUrl(url) || url.startsWith("file://"))
}
