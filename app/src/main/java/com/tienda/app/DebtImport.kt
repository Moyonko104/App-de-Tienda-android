package com.tienda.app

import android.content.Context
import android.net.Uri

data class DebtRow(
    val debtor: String,
    val date: String,
    val product: String,
    val qty: Int,
    val price: Long,
    val cost: Long?,
    val variant: String
)

class DebtParse(val rows: List<DebtRow>, val badLines: Int, val debts: Int, val unmatched: Int, val outside: Int = 0)

/**
 * Importa deudas pendientes desde un CSV (separado por coma o punto y coma).
 * Columnas: deudor, fecha (opcional), producto, cantidad, precio, costo (opcional), variante (opcional).
 * Todas las filas de un mismo deudor forman una sola deuda (con la fecha más antigua; sin fecha, la de hoy).
 */
object DebtImport {

    private fun key(debtor: String) = debtor.trim().lowercase()

    fun read(ctx: Context, uri: Uri): DebtParse? {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            val lines = text.lines().filter { it.isNotBlank() }
            if (lines.size < 2) return null

            val head = lines[0]
            val delim = if (head.contains(';') && head.count { it == ';' } >= head.count { it == ',' }) ';' else ','
            val header = HistoryImport.splitLine(head, delim).map { normalize(it.trim()) }
            fun col(vararg names: String): Int = header.indexOfFirst { it in names }
            val cDebtor = col("deudor", "nombre")
            val cDate = col("fecha")
            val cProd = col("producto", "articulo")
            val cQty = col("cantidad", "cant")
            val cPrice = col("precio", "precio unitario", "precio_unitario")
            val cCost = col("costo", "costo unitario", "costo_unitario")
            val cVar = col("variante")
            if (cDebtor < 0 || cProd < 0 || cQty < 0 || cPrice < 0) return null

            val rows = ArrayList<DebtRow>()
            var bad = 0
            for (ln in lines.drop(1)) {
                val f = HistoryImport.splitLine(ln, delim)
                fun get(i: Int): String = if (i >= 0 && i < f.size) f[i].trim() else ""
                val debtor = get(cDebtor)
                val dateText = get(cDate)
                val date = if (dateText.isEmpty()) "" else HistoryImport.parseDate(dateText)
                val prod = get(cProd)
                val qty = HistoryImport.digits(get(cQty)).toIntOrNull()
                val price = HistoryImport.digits(get(cPrice)).toLongOrNull()
                if (debtor.isEmpty() || date == null || prod.isEmpty() || qty == null || qty <= 0 || price == null) {
                    bad++
                    continue
                }
                val costText = get(cCost)
                val cost = if (costText.isEmpty()) null else HistoryImport.digits(costText).toLongOrNull()
                rows.add(DebtRow(debtor, date, prod, qty, price, cost, get(cVar)))
            }
            if (rows.isEmpty()) return null

            val products = Store.i.products()
            val outsideNames = rows.map { normalize(it.product.trim()) }.distinct()
                .filter { n -> HistoryImport.findProduct(products, n) == null }.toSet()
            val noCost = rows.filter { it.cost == null && normalize(it.product.trim()) in outsideNames }
                .map { normalize(it.product.trim()) }.distinct().size
            return DebtParse(rows, bad, rows.map { key(it.debtor) }.distinct().size, noCost, outsideNames.size)
        } catch (e: Exception) {
            return null
        }
    }

    fun apply(rows: List<DebtRow>): Int {
        val products = Store.i.products()
        val groups = LinkedHashMap<String, MutableList<DebtRow>>()
        rows.forEach { groups.getOrPut(key(it.debtor)) { ArrayList() }.add(it) }
        val debts = groups.values.map { g ->
            val first = g[0]
            val firstDate = g.map { it.date }.filter { it.isNotEmpty() }.minOrNull()
            val datetime = if (firstDate == null) nowStr() else firstDate + " 12:00:00"
            val items = g.map { r ->
                val p = HistoryImport.findProduct(products, r.product)
                LineItem(
                    productId = p?.id,
                    name = p?.name ?: r.product,
                    qty = r.qty,
                    unitPrice = r.price,
                    unitCost = r.cost ?: p?.purchase ?: 0L,
                    variant = r.variant.ifBlank { null },
                    date = if (r.date.isEmpty()) nowStr() else r.date + " 12:00:00"
                )
            }
            Triple(first.debtor.trim(), datetime, items)
        }
        return Store.i.importDebts(debts)
    }
}
