package android.text

import org.jsoup.Jsoup

interface Spanned : CharSequence

class SpannableString(private val text: String) : Spanned, CharSequence by text {
    override fun toString(): String = text
}

object Html {
    const val FROM_HTML_MODE_LEGACY: Int = 0
    const val FROM_HTML_MODE_COMPACT: Int = 63

    @JvmStatic
    fun fromHtml(source: String?): Spanned = fromHtml(source, FROM_HTML_MODE_LEGACY)

    @JvmStatic
    fun fromHtml(source: String?, flags: Int): Spanned {
        if (source.isNullOrEmpty()) return SpannableString("")
        return SpannableString(Jsoup.parse(source).text())
    }

    @JvmStatic
    fun escapeHtml(text: CharSequence?): String {
        if (text == null) return ""
        return org.jsoup.nodes.Entities.escape(text.toString())
    }
}
