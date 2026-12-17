package eu.kanade.tachiyomi.network

import android.content.Context

expect class JavaScriptEngine(context: Context) {
    suspend fun <T> evaluate(script: String): T
}
