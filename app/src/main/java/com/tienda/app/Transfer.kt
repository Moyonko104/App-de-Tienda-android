package com.tienda.app

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Intercambio de datos entre personas mediante un ZIP:
 *   manifest.txt   -> tipo=completo | tipo=catalogo
 *   tienda.db      -> la base de datos
 *   images/...     -> fotos de los productos
 */
object Transfer {

    private fun stage(ctx: Context) = File(ctx.cacheDir, "import_zip")

    private fun Cursor.str(n: String): String {
        val i = getColumnIndex(n)
        return if (i < 0 || isNull(i)) "" else getString(i)
    }

    private fun Cursor.num(n: String): Long {
        val i = getColumnIndex(n)
        return if (i < 0 || isNull(i)) 0L else getLong(i)
    }

    /** Crea el ZIP para compartir. catalogOnly = sin ventas, deudas ni configuración. */
    fun createZip(ctx: Context, catalogOnly: Boolean): File? {
        try {
            Store.i.checkpoint()
            val shareDir = File(ctx.cacheDir, "share")
            shareDir.deleteRecursively()
            shareDir.mkdirs()

            val tmpDb = File(ctx.cacheDir, "export_tmp.db")
            ctx.getDatabasePath(Store.DB_NAME).copyTo(tmpDb, overwrite = true)

            val images = LinkedHashSet<File>()
            for (p in Store.i.products()) {
                val path = p.imagePath
                if (path != null) {
                    val f = File(path)
                    if (f.exists()) images.add(f)
                }
                for (v in p.variantList) {
                    val vp = v.imagePath ?: continue
                    val vf = File(vp)
                    if (vf.exists()) images.add(vf)
                }
            }

            if (catalogOnly) {
                val db = SQLiteDatabase.openDatabase(tmpDb.path, null, SQLiteDatabase.OPEN_READWRITE)
                try {
                    for (t in listOf("sale_items", "sales", "debt_items", "debts", "config", "expenses", "rounds", "round_goals")) {
                        db.execSQL("DELETE FROM $t")
                    }
                    db.execSQL("VACUUM")
                } finally {
                    db.close()
                }
            }

            val out = File(shareDir, "tienda_datos_" + dayStr(0) + ".zip")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(out))).use { z ->
                val manifest = "tipo=" + (if (catalogOnly) "catalogo" else "completo") +
                    "\nfecha=" + nowStr() + "\n"
                z.putNextEntry(ZipEntry("manifest.txt"))
                z.write(manifest.toByteArray(Charsets.UTF_8))
                z.closeEntry()

                z.putNextEntry(ZipEntry("tienda.db"))
                tmpDb.inputStream().use { it.copyTo(z) }
                z.closeEntry()

                for (f in images) {
                    z.putNextEntry(ZipEntry("images/" + f.name))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            tmpDb.delete()
            return out
        } catch (e: Exception) {
            return null
        }
    }

    /** Descomprime el ZIP en una carpeta temporal. Devuelve "completo", "catalogo" o null si no sirve. */
    fun inspect(ctx: Context, uri: Uri): String? {
        val dir = stage(ctx)
        dir.deleteRecursively()
        File(dir, "images").mkdirs()
        try {
            val inp = ctx.contentResolver.openInputStream(uri) ?: return null
            var type: String? = null
            var hasDb = false
            ZipInputStream(BufferedInputStream(inp)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (!e.isDirectory) {
                        val name = e.name
                        if (name == "tienda.db") {
                            File(dir, "tienda.db").outputStream().use { z.copyTo(it) }
                            hasDb = true
                        } else if (name == "manifest.txt") {
                            val txt = z.readBytes().toString(Charsets.UTF_8)
                            type = if (txt.contains("tipo=catalogo")) "catalogo" else "completo"
                        } else if (name.startsWith("images/")) {
                            val base = File(name).name
                            if (base.isNotEmpty()) {
                                File(File(dir, "images"), base).outputStream().use { z.copyTo(it) }
                            }
                        }
                    }
                    z.closeEntry()
                }
            }
            if (!hasDb) return null
            return type ?: "completo"
        } catch (e: Exception) {
            return null
        }
    }

    /** Aplica el ZIP ya descomprimido por inspect(). Devuelve un mensaje, o null si falló. */
    fun applyImport(ctx: Context, type: String): String? {
        val dir = stage(ctx)
        val dbFile = File(dir, "tienda.db")
        val srcImages = File(dir, "images")
        val imgDir = File(ctx.filesDir, "product_images")
        imgDir.mkdirs()
        try {
            if (!dbFile.exists()) return null

            if (type == "completo") {
                srcImages.listFiles()?.forEach { it.copyTo(File(imgDir, it.name), overwrite = true) }
                if (!Store.replaceWith(ctx, dbFile)) return null
                Store.i.relinkImages(imgDir)
                Store.i.relinkVariantImages(imgDir)
                CartState.clear()
                ImgCache.map.evictAll()
                return "Datos importados correctamente"
            }

            // Solo catálogo: se une con lo que ya tenés, comparando por nombre
            val rows = ArrayList<Product>()
            val src = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
            try {
                src.rawQuery("SELECT * FROM products", null).use { c ->
                    while (c.moveToNext()) {
                        val name = c.str("name").trim()
                        if (name.isEmpty()) continue
                        val img = c.str("image_path")
                        // variantes con su foto (si el archivo es de una versión vieja, solo los nombres)
                        val vl = ArrayList<Variant>()
                        try {
                            src.rawQuery(
                                "SELECT name, image_path FROM product_variants WHERE product_id=? ORDER BY id",
                                arrayOf(c.num("id").toString())
                            ).use { vc ->
                                while (vc.moveToNext()) {
                                    val vn = (vc.getString(0) ?: "").trim()
                                    if (vn.isEmpty()) continue
                                    val vi = vc.getString(1)
                                    vl.add(Variant(0, vn, 0, if (vi.isNullOrBlank()) null else vi))
                                }
                            }
                        } catch (e: Exception) {
                            // no hay tabla de variantes en ese archivo
                        }
                        if (vl.isEmpty()) {
                            c.str("variant_options").split(",").map { it.trim() }
                                .filter { it.isNotEmpty() }.forEach { vl.add(Variant(0, it, 0, null)) }
                        }
                        rows.add(
                            Product(
                                id = 0,
                                code = "",
                                name = name,
                                category = c.str("category").ifBlank { Store.CATEGORIES[0] },
                                variantList = vl,
                                imagePath = if (img.isBlank()) null else img,
                                purchase = c.num("purchase_price"),
                                sale = c.num("sale_price"),
                                stock = 0
                            )
                        )
                    }
                }
            } finally {
                src.close()
            }

            val existing = Store.i.products().associateBy { normalize(it.name.trim()) }
            var added = 0
            var updated = 0
            for (r in rows) {
                var img: String? = null
                val srcName = r.imagePath?.let { File(it).name }
                if (srcName != null) {
                    val sf = File(srcImages, srcName)
                    if (sf.exists()) {
                        val dest = File(imgDir, srcName)
                        sf.copyTo(dest, overwrite = true)
                        img = dest.absolutePath
                    }
                }
                // copia la foto de una variante desde el ZIP; null si no vino
                fun varImg(v: Variant): String? {
                    val n = v.imagePath?.let { File(it).name } ?: return null
                    val sf = File(srcImages, n)
                    if (!sf.exists()) return null
                    val dest = File(imgDir, n)
                    sf.copyTo(dest, overwrite = true)
                    return dest.absolutePath
                }
                val ex = existing[normalize(r.name)]
                if (ex != null) {
                    // las variantes que ya existen conservan su stock; la foto nueva (si vino) reemplaza
                    val merged = r.variantList.map { nv ->
                        val old = ex.variantList.firstOrNull { normalize(it.name.trim()) == normalize(nv.name) }
                        VariantInput(old?.id, nv.name, old?.stock ?: 0, varImg(nv) ?: old?.imagePath)
                    }
                    Store.i.updateProduct(
                        ex.id, ex.name, r.category, img ?: ex.imagePath,
                        r.purchase, r.sale, ex.stock, merged
                    )
                    updated++
                } else {
                    Store.i.addProduct(
                        r.name, r.category, img, r.purchase, r.sale, 0,
                        r.variantList.map { VariantInput(null, it.name, 0, varImg(it)) }
                    )
                    added++
                }
            }
            ImgCache.map.evictAll()
            return "Catálogo importado: $added nuevo(s), $updated actualizado(s)"
        } catch (e: Exception) {
            return null
        } finally {
            dir.deleteRecursively()
        }
    }
}
