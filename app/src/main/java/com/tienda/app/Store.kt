package com.tienda.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Variante de un producto (ej. sabor) con su propio stock y foto. */
data class Variant(val id: Long, val name: String, val stock: Int, val imagePath: String?)

/** Lo que manda el editor al guardar: id null = variante nueva. */
data class VariantInput(val id: Long?, val name: String, val stock: Int, val imagePath: String?)

data class Product(
    val id: Long,
    val code: String,
    val name: String,
    val category: String,
    val imagePath: String?,
    val purchase: Long,
    val sale: Long,
    val stock: Int,
    val variantList: List<Variant> = emptyList()
) {
    val variants: List<String> get() = variantList.map { it.name }
}

data class LineItem(
    val productId: Long?,
    val name: String,
    val qty: Int,
    val unitPrice: Long,
    val unitCost: Long,
    val variant: String? = null,
    val date: String? = null
) {
    val subtotal: Long get() = qty * unitPrice
}

data class Expense(val id: Long, val date: String, val category: String, val description: String, val amount: Long)

data class Round(val id: Long, val start: String, val end: String, val status: String, val sold: Long, val spent: Long)

/** type: "resultado" (vendido − gastos ≥ monto), "vendido" (vendido ≥ monto), "gastos" (gastos ≤ monto). */
data class Goal(val type: String, val amount: Long)

fun goalMet(g: Goal, sold: Long, spent: Long): Boolean = when (g.type) {
    "vendido" -> sold >= g.amount
    "gastos" -> spent <= g.amount
    else -> sold - spent >= g.amount
}

fun goalText(g: Goal): String = when (g.type) {
    "vendido" -> "Vender al menos " + money(g.amount)
    "gastos" -> "Gastar como máximo " + money(g.amount)
    else -> if (g.amount == 0L) "No terminar en rojo (resultado ≥ \$0)" else "Resultado de al menos " + money(g.amount)
}

data class Sale(
    val id: Long,
    val datetime: String,
    val total: Long,
    val profit: Long,
    val source: String,
    val payment: String
)

data class Debt(
    val id: Long,
    val datetime: String,
    val debtor: String,
    val total: Long,
    val paid: Long,
    val status: String
) {
    val remaining: Long get() = total - paid
}

data class DayPoint(val day: String, val value: Long)

private fun Cursor.s(n: String): String = getString(getColumnIndexOrThrow(n)) ?: ""
private fun Cursor.l(n: String): Long = getLong(getColumnIndexOrThrow(n))
private fun Cursor.sn(n: String): String? {
    val i = getColumnIndexOrThrow(n)
    return if (isNull(i)) null else getString(i)
}

fun nowStr(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

fun dayStr(offsetDays: Int): String {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_YEAR, offsetDays)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
}

class Store private constructor(private val appCtx: Context) :
    SQLiteOpenHelper(appCtx, DB_NAME, null, 1) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {}

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    override fun onOpen(db: SQLiteDatabase) {
        if (!db.isReadOnly) ensureSchema(db)
    }

    private fun ensureSchema(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                code TEXT UNIQUE NOT NULL,
                name TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'Sueltos',
                variant_options TEXT NOT NULL DEFAULT '',
                image_path TEXT,
                purchase_price INTEGER NOT NULL DEFAULT 0,
                sale_price INTEGER NOT NULL DEFAULT 0,
                stock INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS sales (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                datetime TEXT NOT NULL,
                total INTEGER NOT NULL DEFAULT 0,
                profit INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL DEFAULT 'venta',
                payment_method TEXT NOT NULL DEFAULT 'efectivo')"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS sale_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sale_id INTEGER NOT NULL,
                product_id INTEGER,
                product_name TEXT NOT NULL,
                quantity INTEGER NOT NULL,
                unit_price INTEGER NOT NULL,
                unit_cost INTEGER NOT NULL DEFAULT 0,
                subtotal INTEGER NOT NULL,
                FOREIGN KEY (sale_id) REFERENCES sales (id) ON DELETE CASCADE)"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS expenses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'Otros',
                description TEXT NOT NULL DEFAULT '',
                amount INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS rounds (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                start_date TEXT NOT NULL,
                end_date TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'activa',
                sold INTEGER NOT NULL DEFAULT 0,
                spent INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS round_goals (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                round_id INTEGER NOT NULL,
                type TEXT NOT NULL,
                amount INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS debts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                datetime TEXT NOT NULL,
                debtor_name TEXT NOT NULL,
                total INTEGER NOT NULL DEFAULT 0,
                paid_amount INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'pendiente')"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS debt_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                debt_id INTEGER NOT NULL,
                product_id INTEGER,
                product_name TEXT NOT NULL,
                quantity INTEGER NOT NULL,
                unit_price INTEGER NOT NULL,
                unit_cost INTEGER NOT NULL DEFAULT 0,
                subtotal INTEGER NOT NULL,
                FOREIGN KEY (debt_id) REFERENCES debts (id) ON DELETE CASCADE)"""
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS config (key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS product_variants (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                product_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                stock INTEGER NOT NULL DEFAULT 0,
                image_path TEXT,
                FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE)"""
        )
        addColumnIfMissing(db, "products", "category", "TEXT NOT NULL DEFAULT 'Sueltos'")
        addColumnIfMissing(db, "products", "variant_options", "TEXT NOT NULL DEFAULT ''")
        addColumnIfMissing(db, "sales", "payment_method", "TEXT NOT NULL DEFAULT 'efectivo'")
        addColumnIfMissing(db, "sale_items", "variant", "TEXT")
        addColumnIfMissing(db, "debt_items", "variant", "TEXT")
        addColumnIfMissing(db, "debt_items", "datetime", "TEXT")
        migrateVariants(db)
    }

    /**
     * Las variantes que antes eran solo texto (variant_options) pasan a filas con stock 0.
     * No toca el stock general del producto: se reparte cuando se edita el producto.
     */
    private fun migrateVariants(db: SQLiteDatabase) {
        val todo = ArrayList<Pair<Long, String>>()
        db.rawQuery(
            "SELECT p.id, p.variant_options FROM products p WHERE p.variant_options != '' " +
                "AND NOT EXISTS (SELECT 1 FROM product_variants v WHERE v.product_id = p.id)",
            null
        ).use { c ->
            while (c.moveToNext()) todo.add(c.getLong(0) to (c.getString(1) ?: ""))
        }
        for ((id, opts) in todo) {
            val names = opts.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            for (n in names) {
                val cv = ContentValues()
                cv.put("product_id", id)
                cv.put("name", n)
                cv.put("stock", 0)
                db.insert("product_variants", null, cv)
            }
        }
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, col: String, def: String) {
        var found = false
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == col) found = true
            }
        }
        if (!found) db.execSQL("ALTER TABLE $table ADD COLUMN $col $def")
    }

    private fun <T> query(sql: String, args: Array<String>? = null, map: (Cursor) -> T): List<T> {
        val out = ArrayList<T>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.add(map(c))
        }
        return out
    }

    // ---------------- CONFIG ----------------

    fun getConfig(key: String): String? =
        query("SELECT value FROM config WHERE key=?", arrayOf(key)) { it.sn("value") }.firstOrNull()

    fun setConfig(key: String, value: String) {
        val cv = ContentValues()
        cv.put("key", key)
        cv.put("value", value)
        writableDatabase.insertWithOnConflict("config", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---------------- GASTOS Y RONDAS ----------------

    fun addExpense(date: String, category: String, description: String, amount: Long) {
        val cv = ContentValues()
        cv.put("date", date)
        cv.put("category", category)
        cv.put("description", description)
        cv.put("amount", amount)
        writableDatabase.insert("expenses", null, cv)
    }

    fun deleteExpense(id: Long) {
        writableDatabase.delete("expenses", "id=?", arrayOf(id.toString()))
    }

    fun expensesBetween(from: String, to: String): List<Expense> =
        query(
            "SELECT * FROM expenses WHERE date BETWEEN ? AND ? ORDER BY date DESC, id DESC",
            arrayOf(from, to)
        ) { Expense(it.l("id"), it.s("date"), it.s("category"), it.s("description"), it.l("amount")) }

    fun spentBetween(from: String, to: String): Long =
        query("SELECT COALESCE(SUM(amount),0) AS t FROM expenses WHERE date BETWEEN ? AND ?", arrayOf(from, to)) { it.l("t") }
            .firstOrNull() ?: 0L

    fun soldBetween(from: String, to: String): Long =
        query(
            "SELECT COALESCE(SUM(total),0) AS t FROM sales WHERE source <> 'autoconsumo' AND substr(datetime,1,10) BETWEEN ? AND ?",
            arrayOf(from, to)
        ) { it.l("t") }.firstOrNull() ?: 0L

    private fun Cursor.toRound() = Round(l("id"), s("start_date"), s("end_date"), s("status"), l("sold"), l("spent"))

    fun activeRound(): Round? =
        query("SELECT * FROM rounds WHERE status='activa' ORDER BY id DESC LIMIT 1") { it.toRound() }.firstOrNull()

    fun closedRounds(): List<Round> =
        query("SELECT * FROM rounds WHERE status<>'activa' ORDER BY start_date DESC, id DESC") { it.toRound() }

    fun goalsOf(roundId: Long): List<Goal> =
        query("SELECT * FROM round_goals WHERE round_id=? ORDER BY id", arrayOf(roundId.toString())) {
            Goal(it.s("type"), it.l("amount"))
        }

    fun startRound(start: String, end: String, goals: List<Goal>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues()
            cv.put("start_date", start)
            cv.put("end_date", end)
            cv.put("status", "activa")
            val id = db.insert("rounds", null, cv)
            for (g in goals) {
                val gv = ContentValues()
                gv.put("round_id", id)
                gv.put("type", g.type)
                gv.put("amount", g.amount)
                db.insert("round_goals", null, gv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Cierra la ronda: guarda vendido/gastado y marca cumplida o fallida. */
    fun closeRound(r: Round) {
        val sold = soldBetween(r.start, r.end)
        val spent = spentBetween(r.start, r.end)
        val ok = goalsOf(r.id).all { goalMet(it, sold, spent) }
        val cv = ContentValues()
        cv.put("status", if (ok) "cumplida" else "fallida")
        cv.put("sold", sold)
        cv.put("spent", spent)
        writableDatabase.update("rounds", cv, "id=?", arrayOf(r.id.toString()))
    }

    // ---------------- PRODUCTOS ----------------

    private fun Cursor.toProduct() = Product(
        id = l("id"),
        code = s("code"),
        name = s("name"),
        category = s("category"),
        imagePath = sn("image_path"),
        purchase = l("purchase_price"),
        sale = l("sale_price"),
        stock = l("stock").toInt()
    )

    fun products(): List<Product> {
        val list = query("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC") { it.toProduct() }
        val byProduct = HashMap<Long, MutableList<Variant>>()
        readableDatabase.rawQuery(
            "SELECT id, product_id, name, stock, image_path FROM product_variants ORDER BY id", null
        ).use { c ->
            while (c.moveToNext()) {
                byProduct.getOrPut(c.getLong(1)) { ArrayList() }.add(
                    Variant(c.getLong(0), c.getString(2) ?: "", c.getInt(3), if (c.isNull(4)) null else c.getString(4))
                )
            }
        }
        return list.map { p ->
            val vs = byProduct[p.id]
            if (vs == null) p else p.copy(variantList = vs)
        }
    }

    private fun nextCode(): String {
        var n = 1L
        readableDatabase.rawQuery("SELECT MAX(CAST(code AS INTEGER)) FROM products", null).use { c ->
            if (c.moveToFirst()) n = c.getLong(0) + 1
        }
        return n.toString().padStart(4, '0')
    }

    private fun productValues(
        name: String, category: String, image: String?, purchase: Long,
        sale: Long, stock: Int, variants: List<VariantInput>
    ): ContentValues {
        val cv = ContentValues()
        cv.put("name", name)
        cv.put("category", category)
        cv.put("variant_options", variants.joinToString(", ") { it.name })
        cv.put("image_path", image)
        cv.put("purchase_price", purchase)
        cv.put("sale_price", sale)
        cv.put("stock", stock)
        return cv
    }

    /** Deja las variantes del producto exactamente como la lista: actualiza, crea y borra. */
    private fun saveVariants(db: SQLiteDatabase, productId: Long, variants: List<VariantInput>) {
        val keep = variants.mapNotNull { it.id }.toSet()
        val existing = ArrayList<Long>()
        db.rawQuery("SELECT id FROM product_variants WHERE product_id=?", arrayOf(productId.toString())).use { c ->
            while (c.moveToNext()) existing.add(c.getLong(0))
        }
        for (id in existing) {
            if (id !in keep) db.delete("product_variants", "id=?", arrayOf(id.toString()))
        }
        for (v in variants) {
            val cv = ContentValues()
            cv.put("name", v.name)
            cv.put("stock", v.stock)
            cv.put("image_path", v.imagePath)
            if (v.id != null) {
                db.update("product_variants", cv, "id=?", arrayOf(v.id.toString()))
            } else {
                cv.put("product_id", productId)
                db.insertOrThrow("product_variants", null, cv)
            }
        }
    }

    /** Si hay variantes, quien llama debe pasar como stock la suma de ellas. */
    fun addProduct(
        name: String, category: String, image: String?, purchase: Long,
        sale: Long, stock: Int, variants: List<VariantInput>
    ) {
        val cv = productValues(name, category, image, purchase, sale, stock, variants)
        cv.put("code", nextCode())
        cv.put("created_at", nowStr())
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow("products", null, cv)
            saveVariants(db, id, variants)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateProduct(
        id: Long, name: String, category: String, image: String?, purchase: Long,
        sale: Long, stock: Int, variants: List<VariantInput>
    ) {
        val cv = productValues(name, category, image, purchase, sale, stock, variants)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.update("products", cv, "id=?", arrayOf(id.toString()))
            saveVariants(db, id, variants)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteProduct(id: Long) {
        writableDatabase.delete("products", "id=?", arrayOf(id.toString()))
    }

    fun averageMarkup(): Double? {
        val r = query("SELECT purchase_price, sale_price FROM products WHERE purchase_price > 0") {
            (it.l("sale_price") - it.l("purchase_price")).toDouble() / it.l("purchase_price") * 100.0
        }
        return if (r.isEmpty()) null else r.average()
    }

    /** % que se usa para sugerir precios: el manual si existe, si no el promedio, si no 30. */
    fun suggestedMarkup(): Double =
        getConfig("custom_markup_percent")?.replace(',', '.')?.toDoubleOrNull()
            ?: averageMarkup()
            ?: 30.0

    // ---------------- VENTAS ----------------

    private fun insertItems(db: SQLiteDatabase, table: String, fk: String, parentId: Long, items: List<LineItem>) {
        for (li in items) {
            val cv = ContentValues()
            cv.put(fk, parentId)
            cv.put("product_id", li.productId)
            cv.put("product_name", li.name)
            cv.put("quantity", li.qty)
            cv.put("unit_price", li.unitPrice)
            cv.put("unit_cost", li.unitCost)
            cv.put("subtotal", li.subtotal)
            cv.put("variant", li.variant)
            if (table == "debt_items") cv.put("datetime", li.date ?: nowStr())
            db.insertOrThrow(table, null, cv)
            if (li.productId != null) {
                db.execSQL(
                    "UPDATE products SET stock = stock - ? WHERE id = ?",
                    arrayOf<Any?>(li.qty, li.productId)
                )
                if (li.variant != null) {
                    db.execSQL(
                        "UPDATE product_variants SET stock = stock - ? WHERE product_id = ? AND name = ? COLLATE NOCASE",
                        arrayOf<Any?>(li.qty, li.productId, li.variant)
                    )
                }
            }
        }
    }

    fun registerSale(items: List<LineItem>, source: String = "venta", payment: String = "efectivo"): Long {
        val db = writableDatabase
        val total = items.sumOf { it.subtotal }
        val profit = items.sumOf { it.qty * (it.unitPrice - it.unitCost) }
        var id = -1L
        db.beginTransaction()
        try {
            val cv = ContentValues()
            cv.put("datetime", nowStr())
            cv.put("total", total)
            cv.put("profit", profit)
            cv.put("source", source)
            cv.put("payment_method", payment)
            id = db.insertOrThrow("sales", null, cv)
            insertItems(db, "sale_items", "sale_id", id, items)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return id
    }

    /** Carga ventas antiguas (ej. anotadas en papel). NO modifica el stock. Devuelve cuántas ventas creó. */
    fun importSales(sales: List<Triple<String, List<LineItem>, String>>): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            for ((datetime, items, pay) in sales) {
                val total = items.sumOf { it.subtotal }
                val profit = items.sumOf { it.qty * (it.unitPrice - it.unitCost) }
                val cv = ContentValues()
                cv.put("datetime", datetime)
                cv.put("total", total)
                cv.put("profit", profit)
                cv.put("source", if (pay == "uso_propio") "autoconsumo" else "venta")
                cv.put("payment_method", pay)
                val id = db.insertOrThrow("sales", null, cv)
                for (li in items) {
                    val ic = ContentValues()
                    ic.put("sale_id", id)
                    ic.put("product_id", li.productId)
                    ic.put("product_name", li.name)
                    ic.put("quantity", li.qty)
                    ic.put("unit_price", li.unitPrice)
                    ic.put("unit_cost", li.unitCost)
                    ic.put("subtotal", li.subtotal)
                    ic.put("variant", li.variant)
                    db.insertOrThrow("sale_items", null, ic)
                }
                n++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    /** Borra todo el historial de ventas. NO toca el stock. Devuelve cuántas ventas había. */
    fun deleteAllSales(): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            db.rawQuery("SELECT COUNT(*) FROM sales", null).use { c -> if (c.moveToFirst()) n = c.getInt(0) }
            db.delete("sale_items", null, null)
            db.delete("sales", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    /** Borra todas las deudas pendientes (con sus productos). NO toca stock ni ventas. Devuelve cuántas había. */
    fun deleteAllDebts(): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            db.rawQuery("SELECT COUNT(*) FROM debts WHERE status != 'pagado'", null).use { c -> if (c.moveToFirst()) n = c.getInt(0) }
            db.execSQL("DELETE FROM debt_items WHERE debt_id IN (SELECT id FROM debts WHERE status != 'pagado')")
            db.execSQL("DELETE FROM debts WHERE status != 'pagado'")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    fun deleteSale(saleId: Long) {
        val db = writableDatabase
        val items = saleItems(saleId)
        db.beginTransaction()
        try {
            for (li in items) {
                if (li.productId != null) {
                    db.execSQL(
                        "UPDATE products SET stock = stock + ? WHERE id = ?",
                        arrayOf<Any?>(li.qty, li.productId)
                    )
                    if (li.variant != null) {
                        db.execSQL(
                            "UPDATE product_variants SET stock = stock + ? WHERE product_id = ? AND name = ? COLLATE NOCASE",
                            arrayOf<Any?>(li.qty, li.productId, li.variant)
                        )
                    }
                }
            }
            db.delete("sale_items", "sale_id=?", arrayOf(saleId.toString()))
            db.delete("sales", "id=?", arrayOf(saleId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun Cursor.toSale() = Sale(
        id = l("id"), datetime = s("datetime"), total = l("total"),
        profit = l("profit"), source = s("source"), payment = s("payment_method")
    )

    private fun Cursor.toLine(): LineItem {
        val pi = getColumnIndexOrThrow("product_id")
        return LineItem(
            productId = if (isNull(pi)) null else getLong(pi),
            name = s("product_name"),
            qty = l("quantity").toInt(),
            unitPrice = l("unit_price"),
            unitCost = l("unit_cost"),
            variant = sn("variant"),
            date = if (getColumnIndex("datetime") >= 0) sn("datetime") else null
        )
    }

    fun sales(fromDay: String?): List<Sale> =
        if (fromDay == null) {
            query("SELECT * FROM sales ORDER BY datetime DESC") { it.toSale() }
        } else {
            query(
                "SELECT * FROM sales WHERE substr(datetime,1,10) >= ? ORDER BY datetime DESC",
                arrayOf(fromDay)
            ) { it.toSale() }
        }

    /** Meses con ventas ("2026-04"), del más nuevo al más viejo. */
    fun saleMonths(): List<String> =
        query("SELECT DISTINCT substr(datetime,1,7) AS m FROM sales ORDER BY m DESC") { it.s("m") }

    fun salesInMonth(ym: String): List<Sale> =
        query(
            "SELECT * FROM sales WHERE substr(datetime,1,7) = ? ORDER BY datetime DESC",
            arrayOf(ym)
        ) { it.toSale() }

    fun saleItems(saleId: Long): List<LineItem> =
        query("SELECT * FROM sale_items WHERE sale_id=?", arrayOf(saleId.toString())) { it.toLine() }

    fun daily(from: String?, to: String?, product: String?, metric: String): List<DayPoint> {
        val expr = when (metric) {
            "profit" -> "si.quantity*(si.unit_price-si.unit_cost)"
            "revenue" -> "si.quantity*si.unit_price"
            else -> "si.quantity"
        }
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (from != null) { where.add("substr(s.datetime,1,10) >= ?"); args.add(from) }
        if (to != null) { where.add("substr(s.datetime,1,10) <= ?"); args.add(to) }
        if (product != null) {
            where.add("(si.product_name = ? OR si.product_name LIKE ?)")
            args.add(product)
            args.add("$product (%")
        }
        val w = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        val sql = "SELECT substr(s.datetime,1,10) AS d, SUM($expr) AS v " +
            "FROM sale_items si JOIN sales s ON s.id = si.sale_id $w GROUP BY d ORDER BY d ASC"
        return query(sql, args.toTypedArray()) { DayPoint(it.s("d"), it.l("v")) }
    }

    // ---------------- DEUDORES ----------------

    private fun Cursor.toDebt() = Debt(
        id = l("id"), datetime = s("datetime"), debtor = s("debtor_name"),
        total = l("total"), paid = l("paid_amount"), status = s("status")
    )

    /** Una persona = una sola deuda pendiente: si ya tiene una, se le suman los productos. */
    private fun pendingDebtId(db: SQLiteDatabase, debtor: String): Long? {
        var id: Long? = null
        db.rawQuery(
            "SELECT id FROM debts WHERE status != 'pagado' AND debtor_name = ? COLLATE NOCASE ORDER BY id LIMIT 1",
            arrayOf(debtor.trim())
        ).use { c -> if (c.moveToFirst()) id = c.getLong(0) }
        return id
    }

    fun addDebt(debtor: String, items: List<LineItem>): Long {
        val db = writableDatabase
        val total = items.sumOf { it.subtotal }
        var id = -1L
        db.beginTransaction()
        try {
            val existing = pendingDebtId(db, debtor)
            if (existing != null) {
                id = existing
                db.execSQL("UPDATE debts SET total = total + ? WHERE id = ?", arrayOf<Any?>(total, id))
            } else {
                val cv = ContentValues()
                cv.put("datetime", nowStr())
                cv.put("debtor_name", debtor)
                cv.put("total", total)
                cv.put("paid_amount", 0)
                cv.put("status", "pendiente")
                id = db.insertOrThrow("debts", null, cv)
            }
            insertItems(db, "debt_items", "debt_id", id, items)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return id
    }

    /** Carga deudas ya existentes (ej. anotadas en papel). No toca el stock. */
    fun importDebts(debts: List<Triple<String, String, List<LineItem>>>): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            for ((debtor, datetime, items) in debts) {
                val existing = pendingDebtId(db, debtor)
                val id: Long
                var toAdd = items
                if (existing != null) {
                    id = existing
                    // Si la persona ya tiene esas mismas compras (re-importación), no se duplican:
                    // solo se les completa la fecha. Se descuentan una a una para respetar repetidas reales.
                    val pool = ArrayList<LineItem>(items)
                    val extra = ArrayList<LineItem>()
                    val have = ArrayList<Triple<Long, LineItem, Boolean>>()
                    db.rawQuery("SELECT * FROM debt_items WHERE debt_id=?", arrayOf(id.toString())).use { c ->
                        while (c.moveToNext()) {
                            have.add(Triple(c.l("id"), c.toLine(), c.sn("datetime") != null))
                        }
                    }
                    val used = HashSet<Long>()
                    for (li in pool) {
                        val m = have.firstOrNull { (hid, h, _) ->
                            hid !in used && h.name == li.name && h.qty == li.qty && h.unitPrice == li.unitPrice &&
                                (h.variant ?: "") == (li.variant ?: "") &&
                                (h.date == null || h.date.take(10) == (li.date ?: "").take(10))
                        }
                        if (m != null) {
                            used.add(m.first)
                            if (!m.third) {
                                db.execSQL("UPDATE debt_items SET datetime=? WHERE id=?", arrayOf<Any?>(li.date ?: datetime, m.first))
                            }
                        } else extra.add(li)
                    }
                    toAdd = extra
                    db.execSQL("UPDATE debts SET total = total + ? WHERE id = ?", arrayOf<Any?>(toAdd.sumOf { it.subtotal }, id))
                } else {
                    val cv = ContentValues()
                    cv.put("datetime", datetime)
                    cv.put("debtor_name", debtor)
                    cv.put("total", items.sumOf { it.subtotal })
                    cv.put("paid_amount", 0)
                    cv.put("status", "pendiente")
                    id = db.insertOrThrow("debts", null, cv)
                }
                for (li in toAdd) {
                    val ic = ContentValues()
                    ic.put("debt_id", id)
                    ic.put("product_id", li.productId)
                    ic.put("product_name", li.name)
                    ic.put("quantity", li.qty)
                    ic.put("unit_price", li.unitPrice)
                    ic.put("unit_cost", li.unitCost)
                    ic.put("subtotal", li.subtotal)
                    ic.put("variant", li.variant)
                    ic.put("datetime", li.date ?: datetime)
                    db.insertOrThrow("debt_items", null, ic)
                }
                n++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    fun debts(): List<Debt> =
        query("SELECT * FROM debts WHERE status != 'pagado' ORDER BY datetime DESC") { it.toDebt() }

    fun debtorNames(): List<String> =
        query("SELECT DISTINCT debtor_name FROM debts WHERE status != 'pagado' ORDER BY debtor_name COLLATE NOCASE") {
            it.s("debtor_name")
        }

    fun debtItems(debtId: Long): List<LineItem> =
        query("SELECT * FROM debt_items WHERE debt_id=?", arrayOf(debtId.toString())) { it.toLine() }

    fun addPayment(debtId: Long, amount: Long) {
        writableDatabase.execSQL(
            "UPDATE debts SET paid_amount = paid_amount + ? WHERE id = ?",
            arrayOf<Any?>(amount, debtId)
        )
    }

    /** Pasa la deuda al historial: una venta por cada día de compra, con la fecha en que se compró. */
    fun moveDebtToSales(debtId: Long) {
        val db = writableDatabase
        val debt = query("SELECT * FROM debts WHERE id=?", arrayOf(debtId.toString())) { it.toDebt() }
            .firstOrNull() ?: return
        val items = debtItems(debtId)
        val groups = LinkedHashMap<String, MutableList<LineItem>>()
        for (li in items) {
            val dt = li.date ?: debt.datetime
            groups.getOrPut(dt.take(10)) { ArrayList() }.add(li)
        }
        db.beginTransaction()
        try {
            for ((day, list) in groups) {
                val dt = list.mapNotNull { it.date }.minOrNull() ?: debt.datetime
                val cv = ContentValues()
                cv.put("datetime", dt)
                cv.put("total", list.sumOf { it.subtotal })
                cv.put("profit", list.sumOf { it.qty * (it.unitPrice - it.unitCost) })
                cv.put("source", "deudor")
                cv.put("payment_method", "efectivo")
                val saleId = db.insertOrThrow("sales", null, cv)
                for (li in list) {
                    val ic = ContentValues()
                    ic.put("sale_id", saleId)
                    ic.put("product_id", li.productId)
                    ic.put("product_name", li.name)
                    ic.put("quantity", li.qty)
                    ic.put("unit_price", li.unitPrice)
                    ic.put("unit_cost", li.unitCost)
                    ic.put("subtotal", li.subtotal)
                    ic.put("variant", li.variant)
                    db.insertOrThrow("sale_items", null, ic)
                }
            }
            db.execSQL(
                "UPDATE debts SET status='pagado', paid_amount=total WHERE id=?",
                arrayOf<Any?>(debtId)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ---------------- COPIAS DE SEGURIDAD ----------------

    fun checkpoint() {
        try {
            writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
        } catch (e: Exception) {
            // no pasa nada si no hay WAL
        }
    }

    /** Copia mensual automática dentro de la app. Devuelve true si hizo una nueva. */
    fun monthlyBackup(): Boolean {
        val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        val last = getConfig("last_backup_date")
        if (last != null && last.startsWith(month)) return false
        checkpoint()
        val dir = File(appCtx.filesDir, "backups")
        dir.mkdirs()
        val src = appCtx.getDatabasePath(DB_NAME)
        if (src.exists()) src.copyTo(File(dir, "tienda_backup_$month.db"), overwrite = true)
        setConfig("last_backup_date", dayStr(0))
        return true
    }

    /** Después de importar un ZIP: apunta cada imagen a la carpeta local de esta app. */
    fun relinkImages(imagesDir: File) {
        for (p in products()) {
            val path = p.imagePath ?: continue
            val local = File(imagesDir, File(path).name)
            val newPath: String? = if (local.exists()) local.absolutePath else null
            if (newPath != path) {
                writableDatabase.execSQL(
                    "UPDATE products SET image_path = ? WHERE id = ?",
                    arrayOf<Any?>(newPath, p.id)
                )
            }
        }
    }

    /** Igual que relinkImages pero para las fotos de las variantes. */
    fun relinkVariantImages(imagesDir: File) {
        for (p in products()) {
            for (v in p.variantList) {
                val path = v.imagePath ?: continue
                val local = File(imagesDir, File(path).name)
                val newPath: String? = if (local.exists()) local.absolutePath else null
                if (newPath != path) {
                    writableDatabase.execSQL(
                        "UPDATE product_variants SET image_path = ? WHERE id = ?",
                        arrayOf<Any?>(newPath, v.id)
                    )
                }
            }
        }
    }

    fun exportTo(uri: Uri): Boolean {
        return try {
            checkpoint()
            val out = appCtx.contentResolver.openOutputStream(uri) ?: return false
            out.use { o -> appCtx.getDatabasePath(DB_NAME).inputStream().use { it.copyTo(o) } }
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val DB_NAME = "tienda.db"
        val CATEGORIES = listOf("Sueltos", "De marca")

        lateinit var i: Store

        fun init(ctx: Context) {
            val app = ctx.applicationContext
            i = Store(app)
        }

        /** Reemplaza toda la base por la de un archivo ya copiado en el teléfono. */
        fun replaceWith(ctx: Context, src: File): Boolean {
            val app = ctx.applicationContext
            try {
                val check = SQLiteDatabase.openDatabase(src.path, null, SQLiteDatabase.OPEN_READONLY)
                var ok = false
                try {
                    check.rawQuery("SELECT name FROM sqlite_master WHERE name='products'", null)
                        .use { ok = it.moveToFirst() }
                } finally {
                    check.close()
                }
                if (!ok) return false
                i.close()
                val dbFile = app.getDatabasePath(DB_NAME)
                File(dbFile.path + "-wal").delete()
                File(dbFile.path + "-shm").delete()
                File(dbFile.path + "-journal").delete()
                src.copyTo(dbFile, overwrite = true)
                i = Store(app)
                i.writableDatabase
                return true
            } catch (e: Exception) {
                try { i.writableDatabase } catch (e2: Exception) { }
                return false
            }
        }

        /** Reemplaza toda la base por la del archivo elegido. */
        fun importFrom(ctx: Context, uri: Uri): Boolean {
            val app = ctx.applicationContext
            val tmp = File(app.cacheDir, "import.db")
            try {
                val inp = app.contentResolver.openInputStream(uri) ?: return false
                inp.use { a -> tmp.outputStream().use { a.copyTo(it) } }
                // validar que sea una base de esta app
                val check = SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY)
                var ok = false
                try {
                    check.rawQuery("SELECT name FROM sqlite_master WHERE name='products'", null)
                        .use { ok = it.moveToFirst() }
                } finally {
                    check.close()
                }
                if (!ok) return false

                i.close()
                val dbFile = app.getDatabasePath(DB_NAME)
                File(dbFile.path + "-wal").delete()
                File(dbFile.path + "-shm").delete()
                File(dbFile.path + "-journal").delete()
                tmp.copyTo(dbFile, overwrite = true)
                i = Store(app)
                i.writableDatabase
                return true
            } catch (e: Exception) {
                try { i.writableDatabase } catch (e2: Exception) { }
                return false
            } finally {
                tmp.delete()
            }
        }
    }
}
