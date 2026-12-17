package android.net

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

open class Uri private constructor(private val raw: String) {
    private val parsed: URI? = runCatching { URI(raw) }.getOrNull()

    open val scheme: String? get() = parsed?.scheme
    open val authority: String? get() = parsed?.authority
    open val encodedAuthority: String? get() = parsed?.rawAuthority
    open val host: String? get() = parsed?.host
    open val port: Int get() = parsed?.port ?: -1
    open val path: String? get() = parsed?.path
    open val encodedPath: String? get() = parsed?.rawPath
    open val query: String? get() = parsed?.query
    open val encodedQuery: String? get() = parsed?.rawQuery
    open val fragment: String? get() = parsed?.fragment
    open val encodedFragment: String? get() = parsed?.rawFragment
    open val schemeSpecificPart: String? get() = parsed?.schemeSpecificPart
    open val encodedSchemeSpecificPart: String? get() = parsed?.rawSchemeSpecificPart

    open val pathSegments: List<String>
        get() = encodedPath
            ?.split('/')
            ?.filter { it.isNotEmpty() }
            ?.map { decode(it) }
            .orEmpty()

    open val lastPathSegment: String? get() = pathSegments.lastOrNull()

    open fun getQueryParameterNames(): Set<String> {
        val q = encodedQuery ?: return emptySet()
        if (q.isEmpty()) return emptySet()
        return q.split('&')
            .mapNotNull { part -> part.substringBefore('=').takeIf { it.isNotEmpty() }?.let(::decode) }
            .toCollection(LinkedHashSet())
    }

    open fun getQueryParameters(key: String): List<String> {
        val q = encodedQuery ?: return emptyList()
        if (q.isEmpty()) return emptyList()
        return q.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            val k = decode(if (idx >= 0) part.substring(0, idx) else part)
            if (k == key) decode(if (idx >= 0) part.substring(idx + 1) else "") else null
        }
    }

    open fun getQueryParameter(key: String): String? = getQueryParameters(key).firstOrNull()

    open fun getBooleanQueryParameter(key: String, defaultValue: Boolean): Boolean {
        val flag = getQueryParameter(key)?.lowercase() ?: return defaultValue
        return flag != "false" && flag != "0"
    }

    open fun buildUpon(): Builder {
        val b = Builder()
        scheme?.let { b.scheme(it) }
        encodedAuthority?.let { b.encodedAuthority(it) }
        encodedPath?.let { b.encodedPath(it) }
        encodedQuery?.let { b.encodedQuery(it) }
        encodedFragment?.let { b.encodedFragment(it) }
        return b
    }

    override fun toString(): String = raw
    override fun equals(other: Any?): Boolean = other is Uri && raw == other.raw
    override fun hashCode(): Int = raw.hashCode()

    class Builder {
        private var scheme: String? = null
        private var authority: String? = null
        private var path: String? = null
        private var query: String? = null
        private var fragment: String? = null

        fun scheme(scheme: String?): Builder = apply { this.scheme = scheme }
        fun authority(authority: String?): Builder = apply { this.authority = authority }
        fun encodedAuthority(authority: String?): Builder = apply { this.authority = authority }

        fun path(path: String?): Builder = apply {
            this.path = path?.split('/')?.joinToString("/") { encode(it) }
        }

        fun encodedPath(path: String?): Builder = apply { this.path = path }

        fun appendPath(newSegment: String): Builder = appendEncodedPath(encode(newSegment))

        fun appendEncodedPath(newSegment: String): Builder = apply {
            val seg = newSegment.trimStart('/')
            val current = path.orEmpty()
            path = when {
                current.isEmpty() -> "/$seg"
                current.endsWith("/") -> "$current$seg"
                else -> "$current/$seg"
            }
        }

        fun query(query: String?): Builder = apply { this.query = query }
        fun encodedQuery(query: String?): Builder = apply { this.query = query }

        fun appendQueryParameter(key: String, value: String?): Builder = apply {
            val encodedPair = "${encode(key)}=${encode(value.orEmpty())}"
            query = if (query.isNullOrEmpty()) encodedPair else "$query&$encodedPair"
        }

        fun clearQuery(): Builder = apply { query = null }
        fun fragment(fragment: String?): Builder = apply { this.fragment = fragment?.let(::encode) }
        fun encodedFragment(fragment: String?): Builder = apply { this.fragment = fragment }

        fun build(): Uri {
            val sb = StringBuilder()
            if (!scheme.isNullOrEmpty()) sb.append(scheme).append(':')
            if (authority != null) sb.append("//").append(authority)
            if (!path.isNullOrEmpty()) {
                if (authority != null && !path!!.startsWith("/")) sb.append('/')
                sb.append(path)
            }
            if (!query.isNullOrEmpty()) sb.append('?').append(query)
            if (!fragment.isNullOrEmpty()) sb.append('#').append(fragment)
            return Uri(sb.toString())
        }
    }

    companion object {
        @JvmField
        val EMPTY: Uri = Uri("")

        @JvmStatic
        fun parse(uriString: String): Uri = Uri(uriString)

        @JvmStatic
        fun fromFile(file: File): Uri = Uri(file.toURI().toString())

        @JvmStatic
        fun withAppendedPath(baseUri: Uri, pathSegment: String): Uri =
            baseUri.buildUpon().appendEncodedPath(pathSegment).build()

        @JvmStatic
        fun encode(s: String?, allow: String? = null): String {
            if (s == null) return ""
            val encoded = URLEncoder.encode(s, StandardCharsets.UTF_8.name()).replace("+", "%20")
            if (allow.isNullOrEmpty()) return encoded
            var result = encoded
            for (ch in allow) {
                val hex = URLEncoder.encode(ch.toString(), StandardCharsets.UTF_8.name()).replace("+", "%20")
                result = result.replace(hex, ch.toString())
            }
            return result
        }

        @JvmStatic
        fun encode(s: String?): String = encode(s, null)

        @JvmStatic
        fun decode(s: String?): String {
            if (s == null) return ""
            return runCatching { URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }
                .getOrDefault(s)
        }
    }
}
