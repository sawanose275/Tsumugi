package android.util

import java.io.PrintWriter
import java.io.StringWriter
import java.util.Base64 as JvmBase64

object Base64 {
    const val DEFAULT: Int = 0
    const val NO_PADDING: Int = 1
    const val NO_WRAP: Int = 2
    const val CRLF: Int = 4
    const val URL_SAFE: Int = 8
    const val NO_CLOSE: Int = 16

    @JvmStatic
    fun decode(str: String, flags: Int): ByteArray {
        val cleaned = str.replace(Regex("\\s+"), "")
        val decoder = if ((flags and URL_SAFE) != 0) JvmBase64.getUrlDecoder() else JvmBase64.getDecoder()
        return try {
            decoder.decode(cleaned)
        } catch (_: IllegalArgumentException) {
            JvmBase64.getMimeDecoder().decode(str)
        }
    }

    @JvmStatic
    fun decode(input: ByteArray, flags: Int): ByteArray = decode(String(input, Charsets.UTF_8), flags)

    @JvmStatic
    fun decode(input: ByteArray, offset: Int, len: Int, flags: Int): ByteArray =
        decode(String(input, offset, len, Charsets.UTF_8), flags)

    @JvmStatic
    fun encode(input: ByteArray, flags: Int): ByteArray {
        var encoder = when {
            (flags and URL_SAFE) != 0 -> JvmBase64.getUrlEncoder()
            (flags and NO_WRAP) != 0 -> JvmBase64.getEncoder()
            else -> JvmBase64.getMimeEncoder(76, if ((flags and CRLF) != 0) byteArrayOf('\r'.code.toByte(), '\n'.code.toByte()) else byteArrayOf('\n'.code.toByte()))
        }
        if ((flags and NO_PADDING) != 0) encoder = encoder.withoutPadding()
        return encoder.encode(input)
    }

    @JvmStatic
    fun encode(input: ByteArray, offset: Int, len: Int, flags: Int): ByteArray =
        encode(input.copyOfRange(offset, offset + len), flags)

    @JvmStatic
    fun encodeToString(input: ByteArray, flags: Int): String =
        String(encode(input, flags), Charsets.US_ASCII)

    @JvmStatic
    fun encodeToString(input: ByteArray, offset: Int, len: Int, flags: Int): String =
        String(encode(input, offset, len, flags), Charsets.US_ASCII)
}

object Log {
    const val VERBOSE: Int = 2
    const val DEBUG: Int = 3
    const val INFO: Int = 4
    const val WARN: Int = 5
    const val ERROR: Int = 6
    const val ASSERT: Int = 7

    @JvmStatic fun v(tag: String?, msg: String?): Int = 0
    @JvmStatic fun v(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun d(tag: String?, msg: String?): Int = 0
    @JvmStatic fun d(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun i(tag: String?, msg: String?): Int = 0
    @JvmStatic fun i(tag: String?, msg: String?, tr: Throwable?): Int = 0
    @JvmStatic fun w(tag: String?, msg: String?): Int { System.err.println("[W/$tag] $msg"); return 0 }
    @JvmStatic fun w(tag: String?, msg: String?, tr: Throwable?): Int { System.err.println("[W/$tag] $msg ${tr?.message.orEmpty()}"); return 0 }
    @JvmStatic fun w(tag: String?, tr: Throwable?): Int { System.err.println("[W/$tag] ${tr?.message.orEmpty()}"); return 0 }
    @JvmStatic fun e(tag: String?, msg: String?): Int { System.err.println("[E/$tag] $msg"); return 0 }
    @JvmStatic fun e(tag: String?, msg: String?, tr: Throwable?): Int { System.err.println("[E/$tag] $msg ${tr?.message.orEmpty()}"); return 0 }
    @JvmStatic fun wtf(tag: String?, msg: String?): Int = e(tag, msg)
    @JvmStatic fun wtf(tag: String?, msg: String?, tr: Throwable?): Int = e(tag, msg, tr)

    @JvmStatic
    fun getStackTraceString(tr: Throwable?): String {
        if (tr == null) return ""
        val sw = StringWriter()
        tr.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}
