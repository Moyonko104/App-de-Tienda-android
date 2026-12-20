@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tarjeta redondeada de color sólido (para los totales). */
fun Modifier.panel(color: Color): Modifier =
    this.clip(RoundedCornerShape(16.dp)).background(color)

// =====================  DEUDORES  =====================

@Composable
fun DebtsScreen() {
    val ctx = LocalContext.current
    val debts = remember(AppState.version) { Store.i.debts() }
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    var payFor by remember { mutableStateOf<Debt?>(null) }
    var markFor by remember { mutableStateOf<Debt?>(null) }
    var deleteAllDebts by remember { mutableStateOf(false) }

    if (debts.isEmpty()) {
        EmptyState("No hay deudas pendientes.\nPara anotar una, en \"Vender\" elegí \"Fiado\" antes de hacer el recibo.")
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .panel(C.AccentDark)
                        .padding(16.dp)
                ) {
                    Column {
                        Text("TE DEBEN EN TOTAL", color = Color(0xFFBFE3D8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            money(debts.sumOf { it.remaining }),
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("${debts.size} deuda(s) pendiente(s)", color = Color(0xFFBFE3D8), fontSize = 13.sp)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { deleteAllDebts = true }) {
                        Text("Borrar deudores", color = C.Price, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            items(debts, key = { it.id }) { d ->
                val open = expanded == d.id
                Card(
                    modifier = Modifier.clickable { expanded = if (open) null else d.id },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = C.Card),
                    border = BorderStroke(1.dp, C.Border)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.debtor, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Text(prettyDate(d.datetime), color = C.Muted, fontSize = 13.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Resta", color = C.Muted, fontSize = 12.sp)
                                Text(
                                    money(d.remaining),
                                    color = C.Price,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Total " + money(d.total), C.Title)
                            if (d.paid > 0) Pill("Pagó " + money(d.paid), C.Accent)
                        }
                        if (d.remaining <= 0) {
                            Text("Ya está pagada por completo: marcala como pagada.", color = C.Accent, fontSize = 14.sp)
                        }
                        if (open) {
                            val lines = remember(d.id, AppState.version) { Store.i.debtItems(d.id) }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lines.forEach { li ->
                                    Row {
                                        val dd = li.date?.takeIf { it.length >= 10 }?.let { it.substring(8, 10) + "/" + it.substring(5, 7) + " · " } ?: ""
                                        Text(dd + "${li.qty} × ${li.name}", modifier = Modifier.weight(1f), fontSize = 15.sp)
                                        Text(money(li.subtotal), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftButton("Registrar pago", Modifier.weight(1f)) { payFor = d }
                                BigButton("Marcar pagado", Modifier.weight(1f)) { markFor = d }
                            }
                        } else {
                            Text("Tocá para ver productos y cobrar", color = C.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (deleteAllDebts) {
        Confirm(
            title = "Borrar todos los deudores",
            text = "Se borran TODAS las deudas pendientes (${debts.size} deuda(s)), con sus productos y pagos parciales. " +
                "No se puede deshacer y el stock no cambia.\n\nConviene guardar antes una copia de seguridad (Más → Guardar copia).",
            confirmLabel = "Borrar todo",
            onNo = { deleteAllDebts = false }
        ) {
            val n = Store.i.deleteAllDebts()
            deleteAllDebts = false
            expanded = null
            AppState.bump()
            toast(ctx, "$n deuda(s) borradas")
        }
    }

    payFor?.let { d ->
        PaymentDialog(d, onCancel = { payFor = null }) { amount ->
            Store.i.addPayment(d.id, amount)
            AppState.bump()
            payFor = null
            toast(ctx, "Pago registrado: " + money(amount))
        }
    }
    markFor?.let { d ->
        Confirm(
            title = "Marcar como pagado",
            text = "La deuda de ${d.debtor} (${money(d.total)}) pasa al historial de ventas como cobrada.",
            confirmLabel = "Confirmar",
            onNo = { markFor = null }
        ) {
            Store.i.moveDebtToSales(d.id)
            AppState.bump()
            markFor = null
            expanded = null
            toast(ctx, "Pasada al historial de ventas")
        }
    }
}

@Composable
fun PaymentDialog(d: Debt, onCancel: () -> Unit, onOk: (Long) -> Unit) {
    var amount by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = C.Card,
        title = { Text("Pago de ${d.debtor}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Resta pagar " + money(d.remaining), color = C.Muted)
                NumField("Monto pagado", amount, Modifier.fillMaxWidth()) { amount = it }
                SoftButton("Pagó todo lo que resta", Modifier.fillMaxWidth()) {
                    if (d.remaining > 0) onOk(d.remaining)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = amount.toLongOrNull() ?: 0L
                if (a > 0) onOk(a)
            }) { Text("Registrar", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar", fontSize = 16.sp) } }
    )
}

// =====================  HISTORIAL  =====================

private fun paymentLabel(p: String) = when (p) {
    "mercado_pago" -> "Mercado Pago"
    "uso_propio" -> "Uso propio"
    else -> "Efectivo"
}

private val MONTH_NAMES = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
)

/** "2026-04" -> "abril 2026" */
private fun monthLabel(ym: String): String {
    val m = ym.substring(5, 7).toIntOrNull() ?: return ym
    return if (m in 1..12) MONTH_NAMES[m - 1] + " " + ym.substring(0, 4) else ym
}

@Composable
fun HistoryScreen() {
    val ctx = LocalContext.current
    var range by rememberSaveable { mutableStateOf("hoy") }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteFor by remember { mutableStateOf<Sale?>(null) }
    var deleteAll by remember { mutableStateOf(false) }

    val months = remember(AppState.version) { Store.i.saleMonths() }
    val sales = remember(AppState.version, range) {
        if (range.startsWith("m:")) {
            Store.i.salesInMonth(range.substring(2))
        } else {
            val from = when (range) {
                "hoy" -> dayStr(0)
                "7" -> dayStr(-6)
                "30" -> dayStr(-29)
                else -> null
            }
            Store.i.sales(from)
        }
    }
    val real = sales.filter { it.source != "autoconsumo" }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("hoy" to "Hoy", "7" to "7 días", "30" to "30 días", "todo" to "Todo").forEach { (k, label) ->
                ChoiceChip(label, range == k) { range = k; open = null }
            }
        }
        if (months.isNotEmpty()) {
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                months.forEach { ym ->
                    ChoiceChip(monthLabel(ym), range == "m:" + ym) { range = "m:" + ym; open = null }
                }
            }
        }

        if (months.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { deleteAll = true }) {
                    Text("Borrar historial", color = C.Price, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        Box(
            Modifier
                .padding(horizontal = 12.dp)
                .fillMaxWidth()
                .panel(C.AccentDark)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VENDIDO", color = Color(0xFFBFE3D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(money(real.sumOf { it.total }), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("${real.size} venta(s)", color = Color(0xFFBFE3D8), fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("GANANCIA", color = Color(0xFFBFE3D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(money(real.sumOf { it.profit }), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (sales.isEmpty()) {
            EmptyState("No hay ventas en este período.")
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(sales, key = { it.id }) { s ->
                    val isOpen = open == s.id
                    Card(
                        modifier = Modifier.clickable { open = if (isOpen) null else s.id },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = C.Card),
                        border = BorderStroke(1.dp, C.Border)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(prettyDate(s.datetime), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Pill(
                                            paymentLabel(s.payment),
                                            when (s.payment) {
                                                "mercado_pago" -> C.Accent
                                                "uso_propio" -> C.SelfUse
                                                else -> C.Muted
                                            }
                                        )
                                        if (s.source == "deudor") Pill("Deudor pagado", C.Price)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(money(s.total), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.Title)
                                    Text("Ganancia " + money(s.profit), color = C.Muted, fontSize = 13.sp)
                                }
                            }
                            if (isOpen) {
                                val lines = remember(s.id) { Store.i.saleItems(s.id) }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    lines.forEach { li ->
                                        Row {
                                            Text("${li.qty} × ${li.name}", modifier = Modifier.weight(1f), fontSize = 15.sp)
                                            Text(money(li.subtotal), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                TextButton(onClick = { deleteFor = s }) {
                                    Text("Eliminar esta venta", color = C.Price, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (deleteAll) {
        Confirm(
            title = "Borrar todo el historial",
            text = "Se borran TODAS las ventas del historial (${Store.i.sales(null).size} venta(s)), incluidas las que hiciste en la app. " +
                "No se puede deshacer y el stock no cambia.\n\nConviene guardar antes una copia de seguridad (Más → Guardar copia).",
            confirmLabel = "Borrar todo",
            onNo = { deleteAll = false }
        ) {
            val n = Store.i.deleteAllSales()
            deleteAll = false
            open = null
            range = "hoy"
            AppState.bump()
            toast(ctx, "$n venta(s) borradas")
        }
    }

    deleteFor?.let { s ->
        Confirm(
            title = "Eliminar venta",
            text = "Se borra esta venta del historial y el stock de sus productos se devuelve solo.",
            confirmLabel = "Eliminar",
            onNo = { deleteFor = null }
        ) {
            Store.i.deleteSale(s.id)
            AppState.bump()
            deleteFor = null
            open = null
            toast(ctx, "Venta eliminada")
        }
    }
}
