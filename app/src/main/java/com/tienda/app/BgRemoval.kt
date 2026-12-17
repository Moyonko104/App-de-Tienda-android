package com.tienda.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.io.FileOutputStream

/**
 * Quita el fondo de la foto de un objeto con ML Kit (segmentación de sujetos de Google).
 * Corre en el celular; la primera vez Google Play Services descarga el modelo (hace falta internet).
 * El resultado es un PNG con fondo transparente, recortado al objeto.
 */
object BgRemoval {

    fun remove(ctx: Context, path: String, onResult: (String?) -> Unit) {
        val src = try { BitmapFactory.decodeFile(path) } catch (e: Exception) { null }
        if (src == null) {
            onResult(null)
            return
        }
        try {
            val options = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
            val segmenter = SubjectSegmentation.getClient(options)
            segmenter.process(InputImage.fromBitmap(src, 0))
                .addOnSuccessListener { result ->
                    val fg = result.foregroundBitmap
                    val saved = if (fg == null) null else saveCutout(ctx, trim(feather(fg)))
                    segmenter.close()
                    onResult(saved)
                }
                .addOnFailureListener {
                    segmenter.close()
                    onResult(null)
                }
        } catch (e: Exception) {
            onResult(null)
        }
    }

    /**
     * Suaviza los bordes del recorte: aplica un blur ligero solo al canal alfa (transparencia).
     * Nunca agranda el objeto (alfa nuevo = mínimo entre el original y el difuminado), así no
     * aparecen píxeles oscuros fuera del borde; solo se degrada la transparencia hacia adentro.
     */
    private fun feather(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val r = maxOf(1, maxOf(w, h) / 400)
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val orig = ByteArray(w * h)
        for (i in px.indices) orig[i] = (px[i] ushr 24).toByte()
        var a = orig.copyOf()
        val tmp = ByteArray(w * h)
        repeat(2) {
            boxBlur(a, tmp, w, h, r, true)
            boxBlur(tmp, a, w, h, r, false)
        }
        for (i in px.indices) {
            val na = minOf(orig[i].toInt() and 0xFF, a[i].toInt() and 0xFF)
            px[i] = (na shl 24) or (px[i] and 0x00FFFFFF)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Blur de caja separable (una dirección por llamada) con los bordes de la imagen replicados. */
    private fun boxBlur(src: ByteArray, dst: ByteArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val step = if (horizontal) 1 else w
        val size = 2 * r + 1
        for (l in 0 until lines) {
            val base = if (horizontal) l * w else l
            fun at(i: Int): Int = src[base + i.coerceIn(0, len - 1) * step].toInt() and 0xFF
            var sum = 0
            for (k in -r..r) sum += at(k)
            dst[base] = (sum / size).toByte()
            for (i in 1 until len) {
                sum += at(i + r) - at(i - r - 1)
                dst[base + i * step] = (sum / size).toByte()
            }
        }
    }

    /** Recorta los bordes transparentes dejando un pequeño margen. */
    private fun trim(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if ((px[y * w + x] ushr 24) > 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return b
        val pad = (maxOf(maxX - minX, maxY - minY) * 0.04f).toInt() + 2
        val l = maxOf(0, minX - pad)
        val t = maxOf(0, minY - pad)
        val r = minOf(w - 1, maxX + pad)
        val bt = minOf(h - 1, maxY + pad)
        return Bitmap.createBitmap(b, l, t, r - l + 1, bt - t + 1)
    }

    private fun saveCutout(ctx: Context, b: Bitmap): String? {
        return try {
            val dir = File(ctx.filesDir, "product_images")
            dir.mkdirs()
            val file = File(dir, "cut_" + System.currentTimeMillis() + ".png")
            FileOutputStream(file).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
