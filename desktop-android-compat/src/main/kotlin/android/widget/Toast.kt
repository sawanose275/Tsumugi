package android.widget

import android.content.Context

class Toast private constructor(private val text: CharSequence) {
    fun show() {
        onShow?.invoke(text.toString())
    }

    companion object {
        const val LENGTH_SHORT: Int = 0
        const val LENGTH_LONG: Int = 1

        @Volatile
        var onShow: ((String) -> Unit)? = null

        @JvmStatic
        fun makeText(context: Context?, text: CharSequence, duration: Int): Toast = Toast(text)

        @JvmStatic
        fun makeText(context: Context?, resId: Int, duration: Int): Toast = Toast("")
    }
}
