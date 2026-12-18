package com.tsumugi.app.data.extensions

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// An extension may use a relative path as a token for its own image request.
// Coil needs an HTTP URL before it can delegate to the extension's client.
internal fun pageAddress(raw: String, base: String?, extensionUrl: () -> String?): String {
    val value = raw.trim()
    require(value.isNotEmpty()) { "Empty page URL" }
    value.toHttpUrlOrNull()?.let { return it.toString() }
    extensionUrl()?.toHttpUrlOrNull()?.let { return it.toString() }
    val origin = base?.toHttpUrlOrNull()
    return requireNotNull(origin?.resolve(value)) { "Invalid page URL" }.toString()
}
