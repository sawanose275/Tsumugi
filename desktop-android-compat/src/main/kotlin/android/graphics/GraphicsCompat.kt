package android.graphics

import java.awt.AlphaComposite
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

data class Rect(
    @JvmField var left: Int = 0,
    @JvmField var top: Int = 0,
    @JvmField var right: Int = 0,
    @JvmField var bottom: Int = 0
) {
    constructor(r: Rect?) : this(r?.left ?: 0, r?.top ?: 0, r?.right ?: 0, r?.bottom ?: 0)
    fun width(): Int = right - left
    fun height(): Int = bottom - top
    fun isEmpty(): Boolean = left >= right || top >= bottom
    fun set(left: Int, top: Int, right: Int, bottom: Int) {
        this.left = left; this.top = top; this.right = right; this.bottom = bottom
    }
}

data class RectF(
    @JvmField var left: Float = 0f,
    @JvmField var top: Float = 0f,
    @JvmField var right: Float = 0f,
    @JvmField var bottom: Float = 0f
) {
    constructor(r: Rect) : this(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    fun width(): Float = right - left
    fun height(): Float = bottom - top
}

open class Paint(flags: Int = 0) {
    var color: Int = Color.BLACK
    var alpha: Int = 255
    var isAntiAlias: Boolean = (flags and ANTI_ALIAS_FLAG) != 0
    var isFilterBitmap: Boolean = (flags and FILTER_BITMAP_FLAG) != 0

    companion object {
        const val ANTI_ALIAS_FLAG: Int = 1
        const val FILTER_BITMAP_FLAG: Int = 2
    }
}

class Matrix {
    internal val transform = AffineTransform()

    fun reset() { transform.setToIdentity() }
    fun postRotate(degrees: Float): Boolean { transform.rotate(Math.toRadians(degrees.toDouble())); return true }
    fun postScale(sx: Float, sy: Float): Boolean { transform.scale(sx.toDouble(), sy.toDouble()); return true }
    fun postTranslate(dx: Float, dy: Float): Boolean { transform.translate(dx.toDouble(), dy.toDouble()); return true }
}

object Color {
    const val BLACK: Int = 0xFF000000.toInt()
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val TRANSPARENT: Int = 0x00000000
    const val RED: Int = 0xFFFF0000.toInt()
    const val GREEN: Int = 0xFF00FF00.toInt()
    const val BLUE: Int = 0xFF0000FF.toInt()

    @JvmStatic fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha and 0xFF) shl 24) or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

    @JvmStatic fun rgb(red: Int, green: Int, blue: Int): Int = argb(255, red, green, blue)
    @JvmStatic fun alpha(color: Int): Int = (color ushr 24) and 0xFF
    @JvmStatic fun red(color: Int): Int = (color ushr 16) and 0xFF
    @JvmStatic fun green(color: Int): Int = (color ushr 8) and 0xFF
    @JvmStatic fun blue(color: Int): Int = color and 0xFF

    @JvmStatic
    fun parseColor(colorString: String): Int {
        val s = colorString.trim()
        if (s.startsWith("#")) {
            val hex = s.substring(1)
            val v = hex.toLong(16)
            return when (hex.length) {
                6 -> (0xFF000000L or v).toInt()
                8 -> v.toInt()
                else -> throw IllegalArgumentException("Unknown color: $colorString")
            }
        }
        return when (s.lowercase()) {
            "black" -> BLACK
            "white" -> WHITE
            "red" -> RED
            "green" -> GREEN
            "blue" -> BLUE
            "transparent" -> TRANSPARENT
            else -> throw IllegalArgumentException("Unknown color: $colorString")
        }
    }
}

class Bitmap internal constructor(val bufferedImage: BufferedImage) {
    enum class Config { ALPHA_8, RGB_565, ARGB_4444, ARGB_8888, RGBA_F16, HARDWARE }
    enum class CompressFormat { JPEG, PNG, WEBP, WEBP_LOSSY, WEBP_LOSSLESS }

    val width: Int get() = bufferedImage.width
    val height: Int get() = bufferedImage.height
    val config: Config get() = Config.ARGB_8888
    var isRecycled: Boolean = false
        private set

    fun getPixel(x: Int, y: Int): Int = bufferedImage.getRGB(x, y)
    fun setPixel(x: Int, y: Int, color: Int) { bufferedImage.setRGB(x, y, color) }

    fun getPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        bufferedImage.getRGB(x, y, width, height, pixels, offset, stride)
    }

    fun setPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        bufferedImage.setRGB(x, y, width, height, pixels, offset, stride)
    }

    fun copy(config: Config, isMutable: Boolean): Bitmap {
        val copy = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = copy.createGraphics()
        g.drawImage(bufferedImage, 0, 0, null)
        g.dispose()
        return Bitmap(copy)
    }

    fun compress(format: CompressFormat, quality: Int, stream: OutputStream): Boolean {
        return runCatching {
            val fmtName = when (format) {
                CompressFormat.JPEG -> "jpg"
                CompressFormat.PNG -> "png"
                CompressFormat.WEBP, CompressFormat.WEBP_LOSSY, CompressFormat.WEBP_LOSSLESS -> "png"
            }
            val imgToWrite = if (fmtName == "jpg" && bufferedImage.type != BufferedImage.TYPE_INT_RGB) {
                BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { rgb ->
                    val g = rgb.createGraphics()
                    g.color = java.awt.Color.WHITE
                    g.fillRect(0, 0, width, height)
                    g.drawImage(bufferedImage, 0, 0, null)
                    g.dispose()
                }
            } else {
                bufferedImage
            }
            if (fmtName == "jpg") {
                val writers = ImageIO.getImageWritersByFormatName("jpg")
                if (writers.hasNext()) {
                    val writer = writers.next()
                    val param = writer.defaultWriteParam.apply {
                        if (canWriteCompressed()) {
                            compressionMode = ImageWriteParam.MODE_EXPLICIT
                            compressionQuality = (quality.coerceIn(0, 100) / 100f)
                        }
                    }
                    ImageIO.createImageOutputStream(stream).use { ios ->
                        writer.output = ios
                        writer.write(null, IIOImage(imgToWrite, null, null), param)
                    }
                    writer.dispose()
                    return@runCatching true
                }
            }
            ImageIO.write(imgToWrite, fmtName, stream)
        }.getOrDefault(false)
    }

    fun recycle() {
        isRecycled = true
    }

    companion object {
        @JvmStatic
        fun createBitmap(width: Int, height: Int, config: Config): Bitmap {
            val type = if (config == Config.RGB_565) BufferedImage.TYPE_INT_RGB else BufferedImage.TYPE_INT_ARGB
            return Bitmap(BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), type))
        }

        @JvmStatic
        fun createBitmap(source: Bitmap, x: Int, y: Int, width: Int, height: Int): Bitmap {
            val dst = BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
            val g = dst.createGraphics()
            g.drawImage(source.bufferedImage, 0, 0, width, height, x, y, x + width, y + height, null)
            g.dispose()
            return Bitmap(dst)
        }

        @JvmStatic
        fun createBitmap(source: Bitmap, x: Int, y: Int, width: Int, height: Int, m: Matrix?, filter: Boolean): Bitmap {
            val sub = createBitmap(source, x, y, width, height)
            if (m == null) return sub
            val dst = BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
            val g = dst.createGraphics()
            g.transform = m.transform
            g.drawImage(sub.bufferedImage, 0, 0, null)
            g.dispose()
            return Bitmap(dst)
        }

        @JvmStatic
        fun createScaledBitmap(src: Bitmap, dstWidth: Int, dstHeight: Int, filter: Boolean): Bitmap {
            val dst = BufferedImage(dstWidth.coerceAtLeast(1), dstHeight.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
            val g = dst.createGraphics()
            if (filter) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(src.bufferedImage, 0, 0, dstWidth, dstHeight, null)
            g.dispose()
            return Bitmap(dst)
        }
    }
}

class Canvas(bitmap: Bitmap) {
    private val g: Graphics2D = bitmap.bufferedImage.createGraphics().apply {
        composite = AlphaComposite.SrcOver
    }

    fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint?) {
        g.drawImage(bitmap.bufferedImage, left.toInt(), top.toInt(), null)
    }

    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: Rect, paint: Paint?) {
        val sx1 = src?.left ?: 0
        val sy1 = src?.top ?: 0
        val sx2 = src?.right ?: bitmap.width
        val sy2 = src?.bottom ?: bitmap.height
        g.drawImage(
            bitmap.bufferedImage,
            dst.left, dst.top, dst.right, dst.bottom,
            sx1, sy1, sx2, sy2,
            null
        )
    }

    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
        drawBitmap(bitmap, src, Rect(dst.left.toInt(), dst.top.toInt(), dst.right.toInt(), dst.bottom.toInt()), paint)
    }

    fun drawColor(color: Int) {
        g.color = java.awt.Color(Color.red(color), Color.green(color), Color.blue(color), Color.alpha(color))
        g.fillRect(0, 0, Int.MAX_VALUE / 4, Int.MAX_VALUE / 4)
    }

    fun drawRect(rect: Rect, paint: Paint) {
        g.color = java.awt.Color(Color.red(paint.color), Color.green(paint.color), Color.blue(paint.color), Color.alpha(paint.color))
        g.fillRect(rect.left, rect.top, rect.width(), rect.height())
    }
}

object BitmapFactory {
    class Options {
        @JvmField var inJustDecodeBounds: Boolean = false
        @JvmField var inSampleSize: Int = 1
        @JvmField var inMutable: Boolean = true
        @JvmField var inPreferredConfig: Bitmap.Config = Bitmap.Config.ARGB_8888
        @JvmField var outWidth: Int = -1
        @JvmField var outHeight: Int = -1
        @JvmField var outMimeType: String? = null
    }

    @JvmStatic
    fun decodeByteArray(data: ByteArray, offset: Int, length: Int, opts: Options? = null): Bitmap? =
        decodeStream(ByteArrayInputStream(data, offset, length), null, opts)

    @JvmStatic
    fun decodeByteArray(data: ByteArray, offset: Int, length: Int): Bitmap? =
        decodeByteArray(data, offset, length, null)

    @JvmStatic
    fun decodeFile(pathName: String, opts: Options? = null): Bitmap? =
        runCatching { File(pathName).inputStream().buffered().use { decodeStream(it, null, opts) } }.getOrNull()

    @JvmStatic
    fun decodeFile(pathName: String): Bitmap? = decodeFile(pathName, null)

    @JvmStatic
    fun decodeStream(stream: InputStream?): Bitmap? = decodeStream(stream, null, null)

    @JvmStatic
    fun decodeStream(stream: InputStream?, outPadding: Rect?, opts: Options?): Bitmap? {
        if (stream == null) return null
        return runCatching {
            val img = ImageIO.read(stream) ?: return@runCatching null
            if (opts != null) {
                opts.outWidth = img.width
                opts.outHeight = img.height
                if (opts.inJustDecodeBounds) return@runCatching null
            }
            val argb = if (img.type == BufferedImage.TYPE_INT_ARGB) img else {
                BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_ARGB).also { converted ->
                    val g = converted.createGraphics()
                    g.drawImage(img, 0, 0, null)
                    g.dispose()
                }
            }
            Bitmap(argb)
        }.getOrNull()
    }
}
