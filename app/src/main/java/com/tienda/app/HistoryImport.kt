package com.tienda.app

import android.content.Context
import android.net.Uri
import java.util.Locale

data class HistRow(
    val date: String,
    val time: String,
    val product: String,
    val qty: Int,
    val price: Long,
    val cost: Long?,
    val payment: String,
    val variant: String = ""
)

/** unmatched = productos fuera del catálogo y sin costo en el archivo; outside = fuera del catálogo (se cargan igual). */
class HistParse(val rows: List<HistRow>, val badLines: Int, val sales: Int, val unmatched: Int, val outside: Int = 0)

/**
 * Importa un historial de ventas desde un CSV (separado por coma o punto y coma).
 * Columnas: fecha, hora (opcional), producto, cantidad, precio, costo (opcional), pago (opcional),
 * variante (opcional, ej. la marca del jabón líquido).
 */
object HistoryImport {

    internal fun splitLine(line: String, d: Char): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var quoted = false
        for (ch in line) {
            if (ch == '"') {
                quoted = !quoted
            } else if (ch == d && !quoted) {
                out.add(sb.toString())
                sb.setLength(0)
            } else {
                sb.append(ch)
            }
        }
        out.add(sb.toString())
        return out
    }

    private fun fmtDate(y: Int, m: Int, d: Int): String? =
        if (m in 1..12 && d in 1..31) String.format(Locale.US, "%04d-%02d-%02d", y, m, d) else null

    internal fun parseDate(s: String): String? {
        val t = s.trim()
        val iso = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").matchEntire(t)
        if (iso != null) {
            return fmtDate(iso.groupValues[1].toInt(), iso.groupValues[2].toInt(), iso.groupValues[3].toInt())
        }
        val dmy = Regex("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})$").matchEntire(t)
        if (dmy != null) {
            var y = dmy.groupValues[3].toInt()
            if (y < 100) y += 2000
            return fmtDate(y, dmy.groupValues[2].toInt(), dmy.groupValues[1].toInt())
        }
        return null
    }

    private fun parseTime(s: String): String {
        val m = Regex("^(\\d{1,2}):(\\d{2})").find(s.trim()) ?: return ""
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) String.format(Locale.US, "%02d:%02d", h, min) else ""
    }

    private fun payKey(s: String): String {
        val n = normalize(s)
        return when {
            n.contains("mercado") || n == "mp" -> "mercado_pago"
            n.contains("propio") -> "uso_propio"
            else -> "efectivo"
        }
    }

    internal fun digits(s: String): String = s.filter { it.isDigit() }

    internal fun findProduct(products: List<Product>, name: String): Product? {
        val exact = normalize(name.trim())
        val base = normalize(name.substringBefore(" (").trim())
        return products.firstOrNull { normalize(it.name.trim()) == exact }
            ?: products.firstOrNull { normalize(it.name.trim()) == base }
    }

    fun read(ctx: Context, uri: Uri): HistParse? {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            val lines = text.lines().filter { it.isNotBlank() }
            if (lines.size < 2) return null

            val head = lines[0]
            val delim = if (head.contains(';') && head.count { it == ';' } >= head.count { it == ',' }) ';' else ','
            val header = splitLine(head, delim).map { normalize(it.trim()) }
            fun col(vararg names: String): Int = header.indexOfFirst { it in names }
            val cDate = col("fecha")
            val cTime = col("hora")
            val cProd = col("producto", "articulo")
            val cQty = col("cantidad", "cant")
            val cPrice = col("precio", "precio unitario", "precio_unitario")
            val cCost = col("costo", "costo unitario", "costo_unitario")
            val cPay = col("pago", "forma de pago", "forma_de_pago")
            val cVar = col("variante")
            if (cDate < 0 || cProd < 0 || cQty < 0 || cPrice < 0) return null

            val rows = ArrayList<HistRow>()
            var bad = 0
            for (ln in lines.drop(1)) {
                val f = splitLine(ln, delim)
                fun get(i: Int): String = if (i >= 0 && i < f.size) f[i].trim() else ""
                val date = parseDate(get(cDate))
                val prod = get(cProd)
                val qty = digits(get(cQty)).toIntOrNull()
                val price = digits(get(cPrice)).toLongOrNull()
                if (date == null || prod.isEmpty() || qty == null || qty <= 0 || price == null) {
                    bad++
                    continue
                }
                val costText = get(cCost)
                val cost = if (costText.isEmpty()) null else digits(costText).toLongOrNull()
                rows.add(HistRow(date, parseTime(get(cTime)), prod, qty, price, cost, payKey(get(cPay)), get(cVar)))
            }
            if (rows.isEmpty()) return null

            val products = Store.i.products()
            val outsideNames = rows.map { normalize(it.product.trim()) }.distinct()
                .filter { n -> findProduct(products, n) == null }.toSet()
            val noCost = rows.filter { it.cost == null && normalize(it.product.trim()) in outsideNames }
                .map { normalize(it.product.trim()) }.distinct().size
            return HistParse(rows, bad, groups(rows).size, noCost, outsideNames.size)
        } catch (e: Exception) {
            return null
        }
    }

    /** Las filas con la misma fecha y hora forman una sola venta; sin hora, cada fila es una venta. */
    private fun groups(rows: List<HistRow>): List<List<HistRow>> {
        val map = LinkedHashMap<String, MutableList<HistRow>>()
        rows.forEachIndexed { i, r ->
            val key = if (r.time.isEmpty()) "fila$i" else r.date + " " + r.time
            map.getOrPut(key) { ArrayList() }.add(r)
        }
        return map.values.toList()
    }

    fun apply(rows: List<HistRow>): Int {
        val products = Store.i.products()
        val sales = groups(rows).map { g ->
            val first = g[0]
            val datetime = first.date + " " + (if (first.time.isEmpty()) "12:00" else first.time) + ":00"
            val items = g.map { r ->
                val p = findProduct(products, r.product)
                val cost = r.cost ?: p?.purchase ?: 0L
                LineItem(
                    productId = p?.id,
                    name = p?.name ?: r.product,
                    qty = r.qty,
                    unitPrice = if (r.payment == "uso_propio") cost else r.price,
                    unitCost = cost,
                    variant = r.variant.ifBlank { null }
                )
            }
            Triple(datetime, items, first.payment)
        }
        return Store.i.importSales(sales)
    }
}
