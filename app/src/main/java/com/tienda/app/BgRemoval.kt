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
                    val saved = if (fg == null) null else saveCutout(ctx, trim(fg))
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
