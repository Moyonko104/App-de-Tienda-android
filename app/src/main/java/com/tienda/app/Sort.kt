@file:OptIn(ExperimentalMaterial3Api::class)

package com.tienda.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class SortMode(val label: String, val short: String) {
    NAME("Nombre A–Z", "A–Z"),
    NAME_DESC("Nombre Z–A", "Z–A"),
    PRICE_ASC("Precio: de menor a mayor", "\$ ↑"),
    PRICE_DESC("Precio: de mayor a menor", "\$ ↓"),
    NEWEST("Más nuevos primero", "Nuevos"),
    OLDEST("Más antiguos primero", "Antiguos"),
    STOCK_ASC("Stock: de menor a mayor", "Stock ↑"),
    STOCK_DESC("Stock: de mayor a menor", "Stock ↓")
}

val SELL_SORTS = listOf(
    SortMode.NAME, SortMode.NAME_DESC, SortMode.PRICE_ASC,
    SortMode.PRICE_DESC, SortMode.NEWEST, SortMode.OLDEST
)

fun List<Product>.applySort(m: SortMode): List<Product> = when (m) {
    SortMode.NAME -> sortedBy { normalize(it.name) }
    SortMode.NAME_DESC -> sortedByDescending { normalize(it.name) }
    SortMode.PRICE_ASC -> sortedWith(compareBy<Product>({ it.sale }, { normalize(it.name) }))
    SortMode.PRICE_DESC -> sortedWith(compareByDescending<Product> { it.sale }.thenBy { normalize(it.name) })
    SortMode.NEWEST -> sortedByDescending { it.id }
    SortMode.OLDEST -> sortedBy { it.id }
    SortMode.STOCK_ASC -> sortedWith(compareBy<Product>({ it.stock }, { normalize(it.name) }))
    SortMode.STOCK_DESC -> sortedWith(compareByDescending<Product> { it.stock }.thenBy { normalize(it.name) })
}

/** Lee el orden que se había elegido la última vez. */
fun loadSort(key: String, default: SortMode): SortMode =
    try {
        SortMode.valueOf(Store.i.getConfig(key) ?: "")
    } catch (e: Exception) {
        default
    }

@Composable
fun SortButton(key: String, mode: SortMode, options: List<SortMode>, onChange: (SortMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.height(56.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = C.Card)
        ) {
            Text("↕ " + mode.short, fontWeight = FontWeight.Bold, color = C.Title, fontSize = 15.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = {
                        Text(
                            (if (o == mode) "✓  " else "     ") + o.label,
                            fontWeight = if (o == mode) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        open = false
                        Store.i.setConfig(key, o.name)
                        onChange(o)
                    }
                )
            }
        }
    }
}
