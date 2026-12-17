@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class CartEntry(val product: Product, val variant: String?, val qty: Int) {
    val key: String get() = "${product.id}|${variant ?: ""}"
    val name: String get() = if (variant != null) "${product.name} ($variant)" else product.name
}

/** El carrito vive acá para que no se pierda al cambiar de pestaña. */
object CartState {
    val items = mutableStateListOf<CartEntry>()
    private val undoStack = ArrayList<Pair<String, Int>>()
    var payment by mutableStateOf("")

    fun total(): Long = items.sumOf { it.qty * it.product.sale }
    fun costTotal(): Long = items.sumOf { it.qty * it.product.purchase }
    fun count(): Int = items.sumOf { it.qty }

    fun add(p: Product, variant: String?, qty: Int) {
        val key = "${p.id}|${variant ?: ""}"
        val idx = items.indexOfFirst { it.key == key }
        if (idx >= 0) items[idx] = items[idx].copy(qty = items[idx].qty + qty)
        else items.add(CartEntry(p, variant, qty))
        undoStack.add(key to qty)
    }

    fun setQty(key: String, qty: Int) {
        val idx = items.indexOfFirst { it.key == key }
        if (idx < 0) return
        if (qty <= 0) items.removeAt(idx) else items[idx] = items[idx].copy(qty = qty)
    }

    fun undoLast(): Boolean {
        if (undoStack.isEmpty()) return false
        val (key, q) = undoStack.removeAt(undoStack.size - 1)
        val idx = items.indexOfFirst { it.key == key }
        if (idx >= 0) setQty(key, items[idx].qty - q)
        return true
    }

    fun clear() {
        items.clear()
        undoStack.clear()
        payment = ""
    }
}

@Composable
fun ProductCard(p: Product, showStock: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = C.Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, C.Border)
    ) {
        Column {
            ProductImage(p.imagePath, Modifier.fillMaxWidth().aspectRatio(1f))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    p.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(money(p.sale), color = C.Price, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                if (showStock) {
                    Text(
                        if (p.stock <= 0) "Sin stock (${p.stock})" else "Stock: ${p.stock}",
                        color = if (p.stock <= 0) C.Price else C.Muted,
                        fontSize = 13.sp
                    )
                    p.variantList.forEach { v ->
                        Text(
                            "${v.name}: ${v.stock}",
                            color = if (v.stock <= 0) C.Price else C.Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SellScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(Store.CATEGORIES[0]) }
    var picked by remember { mutableStateOf<Product?>(null) }
    var showCart by remember { mutableStateOf(false) }

    val all = remember(AppState.version) { Store.i.products().filter { it.stock > 0 } }
    val searching = query.isNotBlank()
    var sort by remember { mutableStateOf(loadSort("sort_sell", SortMode.NAME)) }
    val list = remember(all, query, category, sort) {
        val base = if (query.isBlank()) {
            all.filter { it.category == category }
        } else {
            val q = normalize(query.trim())
            all.filter { normalize(it.name).contains(q) }
        }
        base.applySort(sort)
    }
    val cartHasItems = CartState.items.isNotEmpty()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchField(value = query, hint = "Buscar producto…", modifier = Modifier.weight(1f)) { query = it }
                SortButton("sort_sell", sort, SELL_SORTS) { sort = it }
            }

            if (!searching) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Store.CATEGORIES.forEach { c ->
                        ChoiceChip("$c (${all.count { it.category == c }})", category == c) { category = c }
                    }
                }
            } else {
                Text(
                    "Resultados en todo el catálogo",
                    color = C.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (list.isEmpty()) {
                EmptyState(
                    if (searching) "No encontré ningún producto con ese nombre."
                    else "No hay productos con stock en esta categoría."
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp, end = 12.dp, top = 6.dp,
                        bottom = if (cartHasItems) 100.dp else 12.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list, key = { it.id }) { p ->
                        ProductCard(p, showStock = false) { picked = p }
                    }
                }
            }
        }

        if (cartHasItems) {
            CartBar(Modifier.align(Alignment.BottomCenter)) { showCart = true }
        }
    }

    picked?.let { p -> QuantitySheet(p) { picked = null } }
    if (showCart) CartSheet { showCart = false }
}

@Composable
fun CartBar(modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp),
        shape = RoundedCornerShape(18.dp),
        color = C.AccentDark,
        shadowElevation = 8.dp
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${CartState.count()} unidad(es)", color = Color(0xFFBFE3D8), fontSize = 13.sp)
                Text(money(CartState.total()), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            Text("VER CARRITO", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

/** Tira deslizable con la foto de cada variante; debajo de cada foto, su nombre y su stock. */
@Composable
fun VariantGallery(p: Product, selected: String?, onPick: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        p.variantList.forEach { v ->
            val sel = selected == v.name
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier
                    .width(140.dp)
                    .clip(shape)
                    .border(if (sel) 3.dp else 1.dp, if (sel) C.Accent else C.Border, shape)
                    .background(C.Card)
                    .clickable { onPick(v.name) }
            ) {
                ProductImage(v.imagePath ?: p.imagePath, Modifier.fillMaxWidth().aspectRatio(1f))
                Text(
                    v.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp)
                )
                Text(
                    "Stock: ${v.stock}",
                    color = if (v.stock <= 0) C.Price else C.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                )
            }
        }
    }
}

@Composable
fun QuantitySheet(p: Product, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var variant by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableIntStateOf(6) }
    val picked = p.variantList.firstOrNull { it.name == variant }

    fun add(n: Int) {
        if (p.variantList.isNotEmpty() && variant == null) {
            toast(ctx, "Elegí una variante primero")
            return
        }
        CartState.add(p, variant, n)
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = C.Bg) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(p.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    money(p.sale) + "   ·   Stock: " + (picked?.stock ?: p.stock),
                    color = C.Muted,
                    fontSize = 15.sp
                )
            }

            if (p.variantList.isNotEmpty()) {
                Text("Elegí la variante (obligatorio)", color = C.Muted, fontSize = 14.sp)
                if (p.variantList.any { it.imagePath != null }) {
                    VariantGallery(p, variant) { variant = if (variant == it) null else it }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        p.variantList.forEach { v ->
                            ChoiceChip("${v.name} · ${v.stock}", variant == v.name) {
                                variant = if (variant == v.name) null else v.name
                            }
                        }
                    }
                }
            }

            Text("¿Cuántos? (tocá un número)", color = C.Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { n ->
                    BigButton(n.toString(), Modifier.weight(1f).height(68.dp)) { add(n) }
                }
            }

            Text("Otra cantidad", color = C.Muted, fontSize = 14.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Stepper(custom) { custom = maxOf(1, it) }
                BigButton("Agregar $custom", Modifier.weight(1f)) { add(custom) }
            }
        }
    }
}

@Composable
fun CartSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var askName by remember { mutableStateOf(false) }
    val payment = CartState.payment

    LaunchedEffect(CartState.items.size) {
        if (CartState.items.isEmpty()) onDismiss()
    }

    fun buildItems(useCost: Boolean): List<LineItem> = CartState.items.map {
        LineItem(
            productId = it.product.id,
            name = it.name,
            qty = it.qty,
            unitPrice = if (useCost) it.product.purchase else it.product.sale,
            unitCost = it.product.purchase,
            variant = it.variant
        )
    }

    fun finish(msg: String) {
        toast(ctx, msg)
        CartState.clear()
        AppState.bump()
        onDismiss()
    }

    fun receipt(debtor: String?) {
        when (payment) {
            "fiado" -> {
                val name = debtor ?: return
                Store.i.addDebt(name, buildItems(false))
                finish("Deuda anotada a nombre de $name")
            }
            "uso_propio" -> {
                Store.i.registerSale(buildItems(true), source = "autoconsumo", payment = "uso_propio")
                finish("Registrado como uso propio (a precio de costo)")
            }
            "mercado_pago" -> {
                Store.i.registerSale(buildItems(false), payment = "mercado_pago")
                finish("Recibo guardado (Mercado Pago)")
            }
            else -> {
                Store.i.registerSale(buildItems(false), payment = "efectivo")
                finish("Recibo guardado")
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = C.Bg) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Carrito",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = C.Title,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    if (!CartState.undoLast()) toast(ctx, "No hay nada para deshacer")
                }) { Text("↶ Deshacer", fontSize = 15.sp) }
                TextButton(onClick = { CartState.clear() }) {
                    Text("Vaciar", fontSize = 15.sp, color = C.Price)
                }
            }

            CartState.items.toList().forEach { e -> CartRow(e) }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(C.AccentDark)
                    .padding(16.dp)
            ) {
                Column {
                    Text("TOTAL", color = Color(0xFFBFE3D8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        money(CartState.total()),
                        color = Color.White,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text("Forma de pago (si no elegís ninguna, es efectivo)", color = C.Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PayChip("Mercado\nPago", payment == "mercado_pago", C.Accent, Modifier.weight(1f)) {
                    CartState.payment = if (payment == "mercado_pago") "" else "mercado_pago"
                }
                PayChip("Fiado\n(a deber)", payment == "fiado", C.Price, Modifier.weight(1f)) {
                    CartState.payment = if (payment == "fiado") "" else "fiado"
                }
                PayChip("Uso\npropio", payment == "uso_propio", C.SelfUse, Modifier.weight(1f)) {
                    CartState.payment = if (payment == "uso_propio") "" else "uso_propio"
                }
            }
            if (payment == "uso_propio") {
                Text(
                    "Se registra a precio de costo: " + money(CartState.costTotal()) + " (sin ganancia).",
                    color = C.SelfUse,
                    fontSize = 14.sp
                )
            }
            if (payment == "fiado") {
                Text("Te va a pedir el nombre del deudor.", color = C.Price, fontSize = 14.sp)
            }

            BigButton(
                text = if (payment == "fiado") "Anotar deuda" else "Hacer recibo",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                if (payment == "fiado") askName = true else receipt(null)
            }
        }
    }

    if (askName) {
        DebtorDialog(onCancel = { askName = false }) { name ->
            askName = false
            receipt(name)
        }
    }
}

@Composable
fun PayChip(text: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    ChoiceChip(text, selected, modifier.height(64.dp), color, onClick)
}

@Composable
fun CartRow(e: CartEntry) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = C.Card),
        border = BorderStroke(1.dp, C.Border)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(e.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(
                    money(e.qty * e.product.sale),
                    color = C.Price,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(money(e.product.sale) + " c/u", color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Stepper(e.qty, size = 40.dp) { CartState.setQty(e.key, it) }
                IconButton(onClick = { CartState.setQty(e.key, 0) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Quitar", tint = C.Price)
                }
            }
        }
    }
}

@Composable
fun DebtorDialog(onCancel: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val known = remember { Store.i.debtorNames() }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = C.Card,
        title = { Text("¿A nombre de quién?", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nombre o apodo") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                if (known.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Deudores actuales:", color = C.Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        known.forEach { k -> ChoiceChip(k, name == k) { name = k } }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onOk(name.trim()) }) {
                Text("Anotar deuda", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar", fontSize = 16.sp) } }
    )
}
