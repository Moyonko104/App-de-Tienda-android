@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import android.content.Intent
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider

// =====================  MENÚ "MÁS"  =====================

@Composable
fun MoreScreen() {
    val ctx = LocalContext.current
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    var shareDialog by remember { mutableStateOf(false) }
    var pendingType by remember { mutableStateOf<String?>(null) }
    var pendingHist by remember { mutableStateOf<HistParse?>(null) }
    var pendingDebt by remember { mutableStateOf<DebtParse?>(null) }
    BackHandler(enabled = sub != null) { sub = null }

    val zipImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = Transfer.inspect(ctx, uri)
            if (t == null) toast(ctx, "El archivo no es un ZIP de datos válido") else pendingType = t
        }
    }

    val histImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val p = HistoryImport.read(ctx, uri)
            if (p == null) toast(ctx, "No pude leer el archivo. Revisá que sea un CSV con las columnas indicadas.")
            else pendingHist = p
        }
    }

    val debtImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val p = DebtImport.read(ctx, uri)
            if (p == null) toast(ctx, "No pude leer el archivo. Revisá que sea un CSV con las columnas indicadas.")
            else pendingDebt = p
        }
    }

    fun sendZip(catalogOnly: Boolean) {
        val file = Transfer.createZip(ctx, catalogOnly)
        if (file == null) {
            toast(ctx, "No se pudo crear el ZIP")
            return
        }
        try {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND)
            send.type = "application/zip"
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, "Enviar datos"))
        } catch (e: Exception) {
            toast(ctx, "No se pudo abrir el menú de compartir")
        }
    }

    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            toast(ctx, if (Store.i.exportTo(uri)) "Copia guardada" else "No se pudo guardar la copia")
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmImport = uri
    }

    when (sub) {
        "precios" -> SubScreen("Calculadora de precios", { sub = null }) { PricesScreen() }
        "graficos" -> SubScreen("Gráficos", { sub = null }) { ChartsScreen() }
        "gastos" -> SubScreen("Gastos y ronda mensual", { sub = null }) { ExpensesScreen() }
        else -> Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MenuCard("Calculadora de precios", "Porcentaje de ganancia y precio sugerido") { sub = "precios" }
            MenuCard("Gastos y ronda mensual", "Anotá gastos y mirá si el mes termina en verde") { sub = "gastos" }
            MenuCard("Gráficos", "Cómo vienen las ventas, ganancias y unidades") { sub = "graficos" }
            MenuCard("Importar historial (CSV)", "Cargar ventas anotadas en papel o en una planilla") {
                histImporter.launch(arrayOf("*/*"))
            }
            MenuCard("Importar deudores (CSV)", "Cargar deudas anotadas en papel o en una planilla") {
                debtImporter.launch(arrayOf("*/*"))
            }
            Spacer(Modifier.height(6.dp))
            SectionTitle("Apariencia")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "Automático", "light" to "Claro", "dark" to "Oscuro").forEach { (k, label) ->
                    ChoiceChip(label, ThemeState.mode == k) {
                        ThemeState.mode = k
                        Store.i.setConfig("theme_mode", k)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            SectionTitle("Compartir con otra persona")
            Text(
                "Armás un ZIP con tus datos y fotos, se lo mandás (WhatsApp, Drive, etc.) " +
                    "y la otra persona lo importa en su app.",
                color = C.Muted,
                fontSize = 14.sp
            )
            MenuCard("Enviar mis datos (ZIP)", "Elegís si mandás todo o solo el catálogo") { shareDialog = true }
            MenuCard("Recibir datos (ZIP)", "Importar el ZIP que te mandó otra persona") {
                zipImporter.launch(arrayOf("*/*"))
            }
            Spacer(Modifier.height(6.dp))
            SectionTitle("Copias de seguridad")
            Text(
                "La app hace una copia sola cada mes. Igual conviene guardar una copia afuera " +
                    "(Drive, WhatsApp, la PC) de vez en cuando.",
                color = C.Muted,
                fontSize = 14.sp
            )
            MenuCard("Guardar copia de seguridad", "Exporta todos tus datos a un archivo") {
                exporter.launch("tienda_" + dayStr(0) + ".db")
            }
            MenuCard("Restaurar copia", "Reemplaza los datos actuales por los de un archivo .db") {
                importer.launch(arrayOf("*/*"))
            }
        }
    }

    confirmImport?.let { uri ->
        Confirm(
            title = "Restaurar copia",
            text = "Esto REEMPLAZA todos los datos actuales (productos, ventas y deudas) por los del archivo. ¿Seguro?",
            confirmLabel = "Restaurar",
            onNo = { confirmImport = null }
        ) {
            val ok = Store.importFrom(ctx, uri)
            confirmImport = null
            if (ok) AppState.bump()
            toast(ctx, if (ok) "Datos restaurados" else "El archivo no es una copia válida")
        }
    }

    if (shareDialog) {
        AlertDialog(
            onDismissRequest = { shareDialog = false },
            containerColor = C.Card,
            title = { Text("¿Qué querés enviar?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Todo", Modifier.fillMaxWidth()) {
                        shareDialog = false
                        sendZip(false)
                    }
                    Text(
                        "Productos, ventas, deudas y fotos. Para pasar tus datos a otro celular tuyo.",
                        color = C.Muted,
                        fontSize = 13.sp
                    )
                    BigButton("Solo catálogo", Modifier.fillMaxWidth(), color = C.AccentDark) {
                        shareDialog = false
                        sendZip(true)
                    }
                    Text(
                        "Productos, precios y fotos. Sin ventas ni deudas: ideal para compartir con otra persona.",
                        color = C.Muted,
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { shareDialog = false }) { Text("Cancelar", fontSize = 16.sp) } }
        )
    }

    pendingDebt?.let { p ->
        Confirm(
            title = "Importar deudores",
            text = "Se agregan ${p.debts} deuda(s) pendientes (${p.rows.size} línea(s)). No cambia el stock." +
                (if (p.outside > 0) "\n\n${p.outside} producto(s) no están en el catálogo actual: se cargan igual con su nombre, sin agregarse al catálogo." else "") +
                (if (p.unmatched > 0) "\n${p.unmatched} de ellos no traen costo en el archivo: se cargan sin costo." else "") +
                (if (p.badLines > 0) "\n\nSe ignoraron ${p.badLines} línea(s) con datos incompletos." else "") +
                "\n\nSi ya importaste este mismo archivo antes, las deudas se van a duplicar.",
            confirmLabel = "Importar",
            onNo = { pendingDebt = null }
        ) {
            val n = DebtImport.apply(p.rows)
            pendingDebt = null
            AppState.bump()
            toast(ctx, "$n deuda(s) agregadas")
        }
    }

    pendingHist?.let { p ->
        Confirm(
            title = "Importar historial",
            text = "Se agregan ${p.sales} venta(s) (${p.rows.size} línea(s)) al historial. No cambia el stock." +
                (if (p.outside > 0) "\n\n${p.outside} producto(s) no están en el catálogo actual: se cargan igual con su nombre y el costo del archivo, sin agregarse al catálogo." else "") +
                (if (p.unmatched > 0) "\n${p.unmatched} de ellos no traen costo en el archivo: su ganancia saldrá igual al total." else "") +
                (if (p.badLines > 0) "\n\nSe ignoraron ${p.badLines} línea(s) con datos incompletos." else "") +
                "\n\nSi ya importaste este mismo archivo antes, las ventas se van a duplicar.",
            confirmLabel = "Importar",
            onNo = { pendingHist = null }
        ) {
            val n = HistoryImport.apply(p.rows)
            pendingHist = null
            AppState.bump()
            toast(ctx, "$n venta(s) agregadas al historial")
        }
    }

    pendingType?.let { type ->
        val full = type == "completo"
        Confirm(
            title = if (full) "Importar todos los datos" else "Importar catálogo",
            text = if (full)
                "Esto REEMPLAZA todos tus datos actuales (productos, ventas y deudas) por los del ZIP. ¿Seguro?"
            else
                "Se agregan los productos nuevos y se actualizan precios, categoría, variantes y foto de los que ya tenés (se comparan por nombre). Tu stock, ventas y deudas no se tocan. Los productos nuevos entran con stock 0.",
            confirmLabel = "Importar",
            onNo = { pendingType = null }
        ) {
            val msg = Transfer.applyImport(ctx, type)
            pendingType = null
            if (msg != null) AppState.bump()
            toast(ctx, msg ?: "No se pudo importar el ZIP")
        }
    }
}

@Composable
private fun MenuCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = C.Card),
        border = BorderStroke(1.dp, C.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Title)
            Text(subtitle, fontSize = 14.sp, color = C.Muted)
        }
    }
}

@Composable
private fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(C.Card)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = C.Title)
            }
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Title)
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

// =====================  CALCULADORA DE PRECIOS  =====================

@Composable
fun PricesScreen() {
    val ctx = LocalContext.current
    val avg = remember(AppState.version) { Store.i.averageMarkup() }
    var saved by remember { mutableStateOf(Store.i.getConfig("custom_markup_percent") ?: "") }
    var input by remember { mutableStateOf(saved) }
    var sim by remember { mutableStateOf("") }
    val products = remember(AppState.version) { Store.i.products() }

    val markup = saved.replace(',', '.').toDoubleOrNull() ?: avg ?: 30.0

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = C.Card),
                border = BorderStroke(1.dp, C.Border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle("Porcentaje que se está usando")
                    Text(
                        String.format("%.1f", markup) + "%",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = C.Title
                    )
                    Text(
                        if (saved.isNotBlank()) "Valor manual. El promedio automático del catálogo sería " +
                            (if (avg != null) String.format("%.1f", avg) + "%" else "N/D")
                        else if (avg != null) "Promedio automático de todo el catálogo."
                        else "Todavía no hay productos suficientes: se usa 30% por defecto.",
                        color = C.Muted,
                        fontSize = 14.sp
                    )
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = C.Card),
                border = BorderStroke(1.dp, C.Border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Porcentaje manual (opcional)")
                    Text(
                        "Si lo cargás, se usa este en vez del promedio para sugerir precios de venta.",
                        color = C.Muted,
                        fontSize = 14.sp
                    )
                    NumField("Porcentaje %", input, Modifier.fillMaxWidth(), decimal = true) { input = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Guardar", Modifier.weight(1f)) {
                            Store.i.setConfig("custom_markup_percent", input.trim())
                            saved = input.trim()
                            toast(ctx, "Guardado")
                        }
                        SoftButton("Volver al automático", Modifier.weight(1f)) {
                            Store.i.setConfig("custom_markup_percent", "")
                            saved = ""
                            input = ""
                            toast(ctx, "Se usa el promedio automático")
                        }
                    }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = C.Card),
                border = BorderStroke(1.dp, C.Border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Probar un precio de compra")
                    NumField("Precio de compra", sim, Modifier.fillMaxWidth()) { sim = it }
                    val p = sim.toLongOrNull()
                    if (p != null) {
                        Text(
                            "Precio sugerido: " + money(Math.round(p * (1 + markup / 100.0))),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = C.Price
                        )
                    }
                }
            }
        }
        item { SectionTitle("Margen por producto") }
        items(products, key = { it.id }) { p ->
            val margin = if (p.purchase > 0) (p.sale - p.purchase).toDouble() / p.purchase * 100.0 else null
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = C.Card),
                border = BorderStroke(1.dp, C.Border)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Compra " + money(p.purchase) + "  →  Venta " + money(p.sale),
                            color = C.Muted,
                            fontSize = 13.sp
                        )
                    }
                    Text(
                        if (margin != null) String.format("%.0f", margin) + "%" else "N/D",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (margin != null && margin < 0) C.Price else C.Title
                    )
                }
            }
        }
    }
}

// =====================  GRÁFICOS  =====================

@Composable
fun ChartsScreen() {
    var days by rememberSaveable { mutableStateOf(30) }
    var metric by rememberSaveable { mutableStateOf("profit") }
    var product by rememberSaveable { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val names = remember(AppState.version) { Store.i.products().map { it.name }.distinct().sorted() }
    val points = remember(AppState.version, days, metric, product) {
        val raw = Store.i.daily(
            from = if (days == 0) null else dayStr(-(days - 1)),
            to = dayStr(0),
            product = product,
            metric = metric
        )
        fillGaps(raw)
    }
    val isMoney = metric != "units"
    val total = points.sumOf { it.value }
    val best = points.maxByOrNull { it.value }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(7 to "7 días", 30 to "30 días", 90 to "90 días", 0 to "Todo").forEach { (d, label) ->
                ChoiceChip(label, days == d) { days = d }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("profit" to "Ganancia", "revenue" to "Ingresos", "units" to "Unidades").forEach { (k, label) ->
                ChoiceChip(label, metric == k, color = C.AccentDark) { metric = k }
            }
        }
        Box {
            SoftButton("Producto: " + (product ?: "Todos"), Modifier.fillMaxWidth()) { menuOpen = true }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Todos", fontWeight = FontWeight.Bold) },
                    onClick = { product = null; menuOpen = false }
                )
                names.forEach { n ->
                    DropdownMenuItem(
                        text = { Text(n) },
                        onClick = { product = n; menuOpen = false }
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .panel(C.AccentDark)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TOTAL DEL PERÍODO", color = Color(0xFFBFE3D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (isMoney) money(total) else "$total u.",
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (best != null && best.value > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("MEJOR DÍA", color = Color(0xFFBFE3D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            best.day.substring(8, 10) + "/" + best.day.substring(5, 7),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = C.Card),
            border = BorderStroke(1.dp, C.Border)
        ) {
            if (points.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    Text("No hay ventas en el rango elegido", color = C.Muted)
                }
            } else {
                AreaChart(
                    points,
                    Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .padding(8.dp)
                )
            }
        }
    }
}

@Composable
fun AreaChart(points: List<DayPoint>, modifier: Modifier = Modifier) {
    val paintR = remember {
        Paint().apply {
            color = android.graphics.Color.parseColor("#767267")
            textSize = 30f
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }
    }
    val paintC = remember {
        Paint().apply {
            color = android.graphics.Color.parseColor("#767267")
            textSize = 30f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
        }
    }
    Canvas(modifier) {
        val n = points.size
        val left = 130f
        val right = 24f
        val top = 24f
        val bottom = 56f
        val w = size.width - left - right
        val h = size.height - top - bottom
        val maxV = maxOf(points.maxOf { it.value }, 1L).toFloat()
        val minV = minOf(points.minOf { it.value }, 0L).toFloat()
        val range = maxV - minV

        fun xAt(i: Int): Float = if (n == 1) left + w / 2f else left + w * i / (n - 1).toFloat()
        fun yAt(v: Long): Float = top + h * (1f - (v - minV) / range)

        // líneas guía y valores del eje vertical
        for (g in 0..4) {
            val frac = g / 4f
            val y = top + h * (1f - frac)
            drawLine(C.Border, Offset(left, y), Offset(left + w, y), strokeWidth = 2f)
            val value = (minV + range * frac).toLong()
            drawContext.canvas.nativeCanvas.drawText(compact(value), left - 12f, y + 10f, paintR)
        }

        // área + línea
        val base = yAt(0L)
        val line = Path()
        val area = Path()
        points.forEachIndexed { i, p ->
            val x = xAt(i)
            val y = yAt(p.value)
            if (i == 0) {
                line.moveTo(x, y)
                area.moveTo(x, base)
                area.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                area.lineTo(x, y)
            }
        }
        area.lineTo(xAt(n - 1), base)
        area.close()
        drawPath(area, C.Accent.copy(alpha = 0.28f))
        drawPath(line, C.Accent, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (n <= 45) {
            points.forEachIndexed { i, p -> drawCircle(C.Title, 7f, Offset(xAt(i), yAt(p.value))) }
        }

        // fechas abajo (primera, del medio, última)
        listOf(0, n / 2, n - 1).distinct().forEach { i ->
            val d = points[i].day
            drawContext.canvas.nativeCanvas.drawText(
                d.substring(8, 10) + "/" + d.substring(5, 7),
                xAt(i),
                size.height - 12f,
                paintC
            )
        }
    }
}
