@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val CATEGORIES = listOf("Mercadería", "Alquiler", "Transporte", "Servicios", "Otros")
private val DAY_FMT = SimpleDateFormat("yyyy-MM-dd", Locale.US)

private fun dmy(iso: String): String =
    if (iso.length >= 10) iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4) else iso

/** Fin de la ronda: un mes después del inicio, menos un día (inclusive). */
private fun roundEnd(start: String): String {
    val c = Calendar.getInstance()
    c.time = DAY_FMT.parse(start)!!
    c.add(Calendar.MONTH, 1)
    c.add(Calendar.DAY_OF_YEAR, -1)
    return DAY_FMT.format(c.time)
}

private fun daysBetween(a: String, b: String): Int {
    val x = DAY_FMT.parse(a)!!.time
    val y = DAY_FMT.parse(b)!!.time
    return Math.round((y - x) / 86_400_000.0).toInt()
}

private class GoalDraft(val type: String, val amount: String)

@Composable
fun ExpensesScreen() {
    val ctx = LocalContext.current
    val ver = AppState.version
    var tick by remember { mutableStateOf(0) }
    val today = dayStr(0)

    // Si la ronda activa ya terminó, se cierra sola (cumplida o fallida).
    val data = remember(ver, tick) {
        var a = Store.i.activeRound()
        if (a != null && today > a.end) {
            Store.i.closeRound(a)
            a = Store.i.activeRound()
        }
        a
    }
    val closed = remember(ver, tick) { Store.i.closedRounds() }

    fun refresh() { tick++ }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (data == null) {
            NewRound(closed, onStarted = { refresh() })
        } else {
            ActiveRound(data, today, onChanged = { refresh() })
        }

        if (closed.isNotEmpty()) {
            SectionTitle("Rondas anteriores")
            for (r in closed) {
                val ok = r.status == "cumplida"
                val col = if (ok) C.Accent else C.Price
                Column(
                    Modifier.fillMaxWidth().panel(C.Card).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(dmy(r.start) + " → " + dmy(r.end), color = C.Title, fontWeight = FontWeight.SemiBold)
                        Pill(if (ok) "Cumplida" else "Fallida", col)
                    }
                    Text(
                        "Vendido " + money(r.sold) + " · Gastos " + money(r.spent) + " · Resultado " + money(r.sold - r.spent),
                        color = C.Muted, fontSize = 14.sp
                    )
                    for (g in Store.i.goalsOf(r.id)) {
                        val met = goalMet(g, r.sold, r.spent)
                        Text((if (met) "✓ " else "✗ ") + goalText(g), color = if (met) C.Accent else C.Price, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewRound(closed: List<Round>, onStarted: () -> Unit) {
    val ctx = LocalContext.current
    var startText by remember { mutableStateOf(dmy(dayStr(0))) }
    val drafts = remember {
        val prev = closed.firstOrNull()?.let { Store.i.goalsOf(it.id) } ?: emptyList()
        val list = mutableStateListOf<GoalDraft>()
        if (prev.isEmpty()) list.add(GoalDraft("resultado", "0"))
        else prev.forEach { list.add(GoalDraft(it.type, it.amount.toString())) }
        list
    }

    // Racha de rondas cumplidas seguidas
    var streak = 0
    for (r in closed) { if (r.status == "cumplida") streak++ else break }

    if (closed.isNotEmpty()) {
        val last = closed.first()
        val ok = last.status == "cumplida"
        Column(
            Modifier.fillMaxWidth().panel((if (ok) C.Accent else C.Price).copy(alpha = 0.12f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(if (ok) "¡Ronda cumplida!" else "Ronda fallida", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (ok) C.Accent else C.Price)
            Text("Resultado final: " + money(last.sold - last.spent), color = C.Title, fontSize = 16.sp)
            if (streak >= 2) Text("Racha: $streak rondas cumplidas seguidas", color = C.Title)
            if (streak >= 3) Text("Ya van varias seguidas: podés sumar un objetivo más para la próxima.", color = C.Muted, fontSize = 14.sp)
        }
    } else {
        Column(Modifier.fillMaxWidth().panel(C.Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Ronda mensual", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.Title)
            Text("Durante un mes anotás los gastos. Si lo vendido menos los gastos cumple los objetivos, ganás la ronda.", color = C.Muted)
        }
    }

    SectionTitle("Nueva ronda")
    OutlinedTextField(
        value = startText,
        onValueChange = { startText = it },
        label = { Text("Fecha de inicio (dd/mm/aaaa)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    )
    val parsed = HistoryImport.parseDate(startText)
    if (parsed != null) Text("Termina el " + dmy(roundEnd(parsed)), color = C.Muted, fontSize = 14.sp)

    SectionTitle("Objetivos (se deben cumplir todos)")
    drafts.forEachIndexed { i, g ->
        Column(Modifier.fillMaxWidth().panel(C.Card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Resultado mínimo", g.type == "resultado") { drafts[i] = GoalDraft("resultado", g.amount) }
                ChoiceChip("Vender al menos", g.type == "vendido") { drafts[i] = GoalDraft("vendido", g.amount) }
                ChoiceChip("Gastar como máximo", g.type == "gastos") { drafts[i] = GoalDraft("gastos", g.amount) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(
                    if (g.type == "resultado") "Monto (0 = no terminar en rojo)" else "Monto",
                    g.amount,
                    Modifier.weight(1f),
                    allowNegative = g.type == "resultado"
                ) { drafts[i] = GoalDraft(g.type, it) }
                if (drafts.size > 1) TextButton(onClick = { drafts.removeAt(i) }) { Text("Quitar", color = C.Price) }
            }
        }
    }
    SoftButton("+ Agregar otro objetivo", Modifier.fillMaxWidth()) { drafts.add(GoalDraft("vendido", "")) }

    BigButton("Empezar ronda", Modifier.fillMaxWidth()) {
        if (parsed == null) { toast(ctx, "Fecha de inicio no válida"); return@BigButton }
        val goals = drafts.map { Goal(it.type, it.amount.toLongOrNull() ?: 0L) }
        Store.i.startRound(parsed, roundEnd(parsed), goals)
        onStarted()
    }
}

@Composable
private fun ActiveRound(r: Round, today: String, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val ver = AppState.version
    var adding by remember { mutableStateOf(false) }
    var delId by remember { mutableStateOf<Long?>(null) }
    var endNow by remember { mutableStateOf(false) }

    val sold = remember(ver, r.id, adding, delId) { Store.i.soldBetween(r.start, r.end) }
    val spent = remember(ver, r.id, adding, delId) { Store.i.spentBetween(r.start, r.end) }
    val expenses = remember(ver, r.id, adding, delId) { Store.i.expensesBetween(r.start, r.end) }
    val goals = remember(r.id) { Store.i.goalsOf(r.id) }
    val result = sold - spent
    val allOk = goals.all { goalMet(it, sold, spent) }
    val col = if (allOk) C.Accent else C.Price

    val total = daysBetween(r.start, r.end) + 1
    val notStarted = today < r.start
    val elapsed = if (notStarted) 0 else minOf(total, daysBetween(r.start, today) + 1)
    val left = maxOf(0, daysBetween(today, r.end))

    Column(Modifier.fillMaxWidth().panel(col.copy(alpha = 0.12f)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (allOk) "Vas ganando" else "Vas en rojo", color = col, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(money(result), color = col, fontWeight = FontWeight.Bold, fontSize = 36.sp)
        Text("Vendido " + money(sold) + " − Gastos " + money(spent), color = C.Title, fontSize = 15.sp)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.Border)) {
            Box(Modifier.fillMaxWidth(elapsed.toFloat() / total).height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.AccentDark))
        }
        Text(
            if (notStarted) "Empieza el " + dmy(r.start)
            else "Día $elapsed de $total · " + (if (left == 0) "último día" else "faltan $left días") + " · termina el " + dmy(r.end),
            color = C.Muted, fontSize = 13.sp
        )
    }

    Column(Modifier.fillMaxWidth().panel(C.Card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Objetivos", fontWeight = FontWeight.Bold, color = C.Title)
        for (g in goals) {
            val met = goalMet(g, sold, spent)
            Text((if (met) "✓ " else "✗ ") + goalText(g), color = if (met) C.Accent else C.Price, fontSize = 15.sp)
        }
        Text("Se evalúan al terminar la ronda, con todos cumplidos a la vez.", color = C.Muted, fontSize = 12.sp)
    }

    BigButton("+ Gasto", Modifier.fillMaxWidth()) { adding = true }

    SectionTitle("Gastos de la ronda")
    if (expenses.isEmpty()) {
        Text("Todavía no anotaste gastos.", color = C.Muted)
    }
    for (e in expenses) {
        Row(
            Modifier.fillMaxWidth().panel(C.Card).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(e.category + if (e.description.isNotBlank()) " · " + e.description else "", color = C.Title, fontWeight = FontWeight.SemiBold)
                Text(dmy(e.date), color = C.Muted, fontSize = 13.sp)
            }
            Text("-" + money(e.amount), color = C.Price, fontWeight = FontWeight.Bold)
            TextButton(onClick = { delId = e.id }) { Text("✕", color = C.Muted, fontSize = 18.sp) }
        }
    }

    TextButton(onClick = { endNow = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Terminar ronda ahora", color = C.Muted)
    }

    if (adding) {
        var amount by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf(CATEGORIES[0]) }
        var desc by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(dmy(if (today < r.start) r.start else if (today > r.end) r.end else today)) }
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = C.Card,
            title = { Text("Nuevo gasto", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Monto", amount, Modifier.fillMaxWidth()) { amount = it }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in CATEGORIES) ChoiceChip(c, cat == c) { cat = c }
                    }
                    OutlinedTextField(
                        value = desc, onValueChange = { desc = it },
                        label = { Text("Descripción (opcional)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = date, onValueChange = { date = it },
                        label = { Text("Fecha (dd/mm/aaaa)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val a = amount.toLongOrNull() ?: 0L
                    val d = HistoryImport.parseDate(date)
                    when {
                        a <= 0L -> toast(ctx, "Poné un monto")
                        d == null -> toast(ctx, "Fecha no válida")
                        d < r.start || d > r.end -> toast(ctx, "La fecha debe estar dentro de la ronda")
                        else -> {
                            Store.i.addExpense(d, cat, desc.trim(), a)
                            adding = false
                            onChanged()
                        }
                    }
                }) { Text("Guardar", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancelar", fontSize = 16.sp) } }
        )
    }

    if (delId != null) {
        Confirm("Borrar gasto", "¿Borrar este gasto?", "Borrar", { delId = null }) {
            Store.i.deleteExpense(delId!!)
            delId = null
            onChanged()
        }
    }

    if (endNow) {
        Confirm(
            "Terminar ronda",
            "Se cerrará hoy con el resultado actual (" + money(result) + ") y se marcará como " +
                (if (allOk) "cumplida" else "fallida") + ". Después podrás empezar otra.",
            "Terminar", { endNow = false }
        ) {
            Store.i.closeRound(r)
            endNow = false
            onChanged()
        }
    }
}
