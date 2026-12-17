package eu.kanade.tachiyomi.network.interceptor

import android.content.Context
import eu.kanade.tachiyomi.network.AndroidCookieJar
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Compatibility interceptor matching the Mihon/Aniyomi NetworkHelper interceptor chain.
 * Strictly pass-through: does not attempt to solve or bypass CAPTCHA/anti-bot challenges.
 */
class CloudflareInterceptor(
    context: Context,
    @Suppress("UNUSED_PARAMETER") private val cookieJar: AndroidCookieJar,
    defaultUserAgentProvider: () -> String,
) : WebViewInterceptor(context, defaultUserAgentProvider) {

    override fun shouldIntercept(response: Response): Boolean = false

    override fun intercept(
        chain: Interceptor.Chain,
        request: Request,
        response: Response,
    ): Response = response
}
