package com.drhany.smilecamera.harness

import com.drhany.smilecamera.dental_ai.DentalImage
import java.io.File

/**
 * Minimal binary PPM (P6) reader and writer.
 *
 * The Android unit test classpath hides java.desktop, so the harness cannot use ImageIO. PPM keeps
 * the evidence in a format with no codec at all; the images are converted to PNG outside the test.
 */
object Ppm {

    fun read(file: File): DentalImage {
        val bytes = file.readBytes()
        var index = 0
        fun token(): String {
            while (index < bytes.size && bytes[index].toInt().toChar().isWhitespace()) index++
            val start = index
            while (index < bytes.size && !bytes[index].toInt().toChar().isWhitespace()) index++
            return String(bytes, start, index - start)
        }
        val magic = token()
        require(magic == "P6") { "not a binary PPM: $magic" }
        val width = token().toInt()
        val height = token().toInt()
        token() // max value
        index++ // single whitespace after the header
        val argb = IntArray(width * height)
        for (i in argb.indices) {
            val r = bytes[index].toInt() and 0xFF
            val g = bytes[index + 1].toInt() and 0xFF
            val b = bytes[index + 2].toInt() and 0xFF
            index += 3
            argb[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return DentalImage.fromArgb(width, height, argb)
    }

    fun write(file: File, width: Int, height: Int, argb: IntArray) {
        val header = "P6\n$width $height\n255\n".toByteArray()
        val body = ByteArray(width * height * 3)
        var i = 0
        for (p in argb) {
            body[i++] = ((p shr 16) and 0xFF).toByte()
            body[i++] = ((p shr 8) and 0xFF).toByte()
            body[i++] = (p and 0xFF).toByte()
        }
        file.outputStream().use { out ->
            out.write(header)
            out.write(body)
        }
    }
}
