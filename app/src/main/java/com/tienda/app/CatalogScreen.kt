@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.ui.window.DialogProperties

@Composable
fun CatalogScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Product?>(null) }
    var creating by remember { mutableStateOf(false) }

    val all = remember(AppState.version) { Store.i.products() }
    var sort by remember { mutableStateOf(loadSort("sort_catalog", SortMode.NAME)) }
    var stockFilter by remember { mutableStateOf(Store.i.getConfig("filter_catalog") ?: "all") }
    val list = remember(all, query, sort, stockFilter) {
        val searched = if (query.isBlank()) all
        else {
            val q = normalize(query.trim())
            all.filter { normalize(it.name).contains(q) || it.code.contains(q) }
        }
        val filtered = when (stockFilter) {
            "in" -> searched.filter { it.stock > 0 }
            "out" -> searched.filter { it.stock <= 0 }
            else -> searched
        }
        filtered.applySort(sort)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchField(value = query, hint = "Buscar por nombre o código…", modifier = Modifier.weight(1f)) { query = it }
                SortButton("sort_catalog", sort, SortMode.values().toList()) { sort = it }
            }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "all" to "Todos (${all.size})",
                    "in" to "Con stock (${all.count { it.stock > 0 }})",
                    "out" to "Sin stock (${all.count { it.stock <= 0 }})"
                ).forEach { (k, label) ->
                    ChoiceChip(label, stockFilter == k) {
                        stockFilter = k
                        Store.i.setConfig("filter_catalog", k)
                    }
                }
            }
            Text(
                "${list.size} producto(s) · tocá uno para editarlo",
                color = C.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            if (list.isEmpty()) {
                EmptyState("No hay productos. Tocá \"Nuevo\" para cargar el primero.")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list, key = { it.id }) { p ->
                        ProductCard(p, showStock = true) { editing = p }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = C.Accent,
            contentColor = Color.White,
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Nuevo producto", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        )
    }

    if (creating) ProductEditor(null) { creating = false }
    editing?.let { p -> ProductEditor(p) { editing = null } }
}

/** Variante mientras se edita (el stock es texto para poder tipearlo). */
data class VarDraft(val id: Long?, val name: String, val stock: String, val image: String?)

@Composable
fun ProductEditor(product: Product?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(product?.name ?: "") }
    var category by remember { mutableStateOf(product?.category ?: Store.CATEGORIES[0]) }
    var purchase by remember { mutableStateOf(product?.purchase?.toString() ?: "") }
    var sale by remember { mutableStateOf(product?.sale?.toString() ?: "") }
    var stock by remember { mutableStateOf(product?.stock?.toString() ?: "0") }
    val vars = remember {
        mutableStateListOf<VarDraft>().also { l ->
            product?.variantList?.forEach { l.add(VarDraft(it.id, it.name, it.stock.toString(), it.imagePath)) }
        }
    }
    var image by remember { mutableStateOf(product?.imagePath) }
    var confirmDelete by remember { mutableStateOf(false) }
    val markup = remember { Store.i.suggestedMarkup() }

    var original by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }
    var autoRemove by remember { mutableStateOf(Store.i.getConfig("auto_remove_bg") == "1") }

    fun cutOut(path: String) {
        removing = true
        BgRemoval.remove(ctx, path) { res ->
            removing = false
            if (res != null) {
                original = path
                image = res
            } else {
                toast(ctx, "No se pudo quitar el fondo. Hace falta Google Play Services e internet la primera vez.")
            }
        }
    }

    fun onNewImage(saved: String?) {
        if (saved == null) {
            toast(ctx, "No se pudo cargar la imagen")
            return
        }
        image = saved
        original = null
        if (autoRemove) cutOut(saved)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onNewImage(saveProductImage(ctx, uri))
    }

    var camUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) onNewImage(saveProductImage(ctx, u))
        File(ctx.cacheDir, "camera").listFiles()?.forEach { it.delete() }
    }

    fun takePhoto() {
        try {
            val dir = File(ctx.cacheDir, "camera")
            dir.mkdirs()
            val file = File(dir, "foto_" + System.currentTimeMillis() + ".jpg")
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            camUri = uri
            camera.launch(uri)
        } catch (e: Exception) {
            toast(ctx, "No se pudo abrir la cámara")
        }
    }

    // ---- foto de cada variante ----
    var varTarget by rememberSaveable { mutableStateOf(-1) }

    fun cutOutVar(idx: Int, path: String) {
        toast(ctx, "Quitando el fondo…")
        BgRemoval.remove(ctx, path) { res ->
            if (res != null) {
                if (idx in vars.indices && vars[idx].image == path) vars[idx] = vars[idx].copy(image = res)
            } else {
                toast(ctx, "No se pudo quitar el fondo. Hace falta Google Play Services e internet la primera vez.")
            }
        }
    }

    fun setVarImage(saved: String?) {
        val idx = varTarget
        if (saved == null || idx !in vars.indices) {
            toast(ctx, "No se pudo cargar la imagen")
            return
        }
        vars[idx] = vars[idx].copy(image = saved)
        if (autoRemove) cutOutVar(idx, saved)
    }

    val varPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) setVarImage(saveProductImage(ctx, uri))
    }

    var varCamUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val varCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = varCamUri
        if (ok && u != null) setVarImage(saveProductImage(ctx, u))
        File(ctx.cacheDir, "camera").listFiles()?.forEach { it.delete() }
    }

    fun takeVarPhoto(idx: Int) {
        try {
            val dir = File(ctx.cacheDir, "camera")
            dir.mkdirs()
            val file = File(dir, "foto_var_" + System.currentTimeMillis() + ".jpg")
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            varTarget = idx
            varCamUri = uri
            varCamera.launch(uri)
        } catch (e: Exception) {
            toast(ctx, "No se pudo abrir la cámara")
        }
    }

    fun stockNow(): Int = stock.toIntOrNull() ?: 0

    fun save() {
        val n = name.trim()
        if (n.isEmpty()) {
            toast(ctx, "El nombre es obligatorio")
            return
        }
        val pp = purchase.toLongOrNull() ?: 0L
        val sp = sale.toLongOrNull() ?: Math.round(pp * (1 + markup / 100.0))
        val vs = vars.filter { it.name.isNotBlank() }
            .map { VariantInput(it.id, it.name.trim(), it.stock.toIntOrNull() ?: 0, it.image) }
        if (vs.map { it.name.lowercase() }.distinct().size != vs.size) {
            toast(ctx, "Hay variantes con el mismo nombre")
            return
        }
        val total = if (vs.isEmpty()) stockNow() else vs.sumOf { it.stock }
        if (product == null) {
            Store.i.addProduct(n, category, image, pp, sp, total, vs)
        } else {
            Store.i.updateProduct(product.id, n, category, image, pp, sp, total, vs)
        }
        AppState.bump()
        toast(ctx, "Producto guardado")
        onClose()
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = C.Bg) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(C.Accent)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color.White)
                    }
                    Text(
                        if (product == null) "Nuevo producto" else "Editar producto",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nombre") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        textStyle = TextStyle(fontSize = 18.sp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = fieldColors()
                    )

                    Text("Categoría", color = C.Muted, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Store.CATEGORIES.forEach { c ->
                            ChoiceChip(c, category == c) { category = c }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumField("Precio de compra", purchase, Modifier.weight(1f)) { purchase = it }
                        NumField("Precio de venta", sale, Modifier.weight(1f)) { sale = it }
                    }
                    val pp = purchase.toLongOrNull()
                    if (sale.isBlank() && pp != null && pp > 0) {
                        Text(
                            "Venta vacía: se va a guardar en " + money(Math.round(pp * (1 + markup / 100.0))) +
                                " (+" + String.format("%.0f", markup) + "%)",
                            color = C.Title,
                            fontSize = 14.sp
                        )
                    }

                    val namedVars = vars.filter { it.name.isNotBlank() }
                    Text("Stock", color = C.Muted, fontSize = 14.sp)
                    if (namedVars.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RoundBtn("−", 52.dp) { stock = (stockNow() - 1).toString() }
                            NumField("Cantidad", stock, Modifier.weight(1f), allowNegative = true) { stock = it }
                            RoundBtn("+", 52.dp) { stock = (stockNow() + 1).toString() }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 20).forEach { n ->
                                ChoiceChip("+$n", false) { stock = (stockNow() + n).toString() }
                            }
                        }
                    } else {
                        val sum = namedVars.sumOf { it.stock.toIntOrNull() ?: 0 }
                        Text(
                            "Total: $sum  (suma de las variantes)",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = C.Title
                        )
                        if (product != null && sum != product.stock) {
                            Text(
                                "Antes el producto tenía stock ${product.stock}. Repartilo entre las variantes; al guardar, el total pasa a ser $sum.",
                                color = C.Price,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Text("Variantes (opcional)", color = C.Muted, fontSize = 14.sp)
                    vars.forEachIndexed { i, v ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(C.Card)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = v.name,
                                    onValueChange = { vars[i] = v.copy(name = it) },
                                    label = { Text("Nombre (ej. Glicerina)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    colors = fieldColors()
                                )
                                IconButton(onClick = { vars.removeAt(i) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Quitar variante", tint = C.Price)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RoundBtn("−", 44.dp) { vars[i] = v.copy(stock = ((v.stock.toIntOrNull() ?: 0) - 1).toString()) }
                                NumField("Stock", v.stock, Modifier.weight(1f), allowNegative = true) {
                                    vars[i] = v.copy(stock = it)
                                }
                                RoundBtn("+", 44.dp) { vars[i] = v.copy(stock = ((v.stock.toIntOrNull() ?: 0) + 1).toString()) }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProductImage(
                                    v.image,
                                    Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SoftButton("📷") { takeVarPhoto(i) }
                                        SoftButton("Galería") {
                                            varTarget = i
                                            varPicker.launch("image/*")
                                        }
                                    }
                                    val vi = v.image
                                    if (vi != null) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(onClick = { vars[i] = v.copy(image = null) }) {
                                                Text("Quitar foto", color = C.Price, fontSize = 14.sp)
                                            }
                                            if (!vi.endsWith(".png")) {
                                                TextButton(onClick = { cutOutVar(i, vi) }) {
                                                    Text("✂ Quitar fondo", fontSize = 14.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SoftButton("+ Agregar variante", Modifier.fillMaxWidth()) {
                        vars.add(VarDraft(null, "", "0", null))
                    }

                    Text("Imagen", color = C.Muted, fontSize = 14.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ProductImage(
                            image,
                            Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BigButton("📷 Sacar foto") { takePhoto() }
                            SoftButton("Elegir de la galería") { picker.launch("image/*") }
                            if (image != null) {
                                TextButton(onClick = { image = null; original = null }) {
                                    Text("Quitar imagen", color = C.Price, fontSize = 15.sp)
                                }
                            }
                        }
                    }

                    val cur = image
                    if (cur != null && !cur.endsWith(".png")) {
                        BigButton(
                            if (removing) "Procesando…" else "✂ Quitar fondo",
                            Modifier.fillMaxWidth(),
                            color = C.Title,
                            enabled = !removing
                        ) { cutOut(cur) }
                    }
                    if (original != null) {
                        SoftButton("Volver a la foto original", Modifier.fillMaxWidth()) {
                            image = original
                            original = null
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Switch(
                            checked = autoRemove,
                            onCheckedChange = {
                                autoRemove = it
                                Store.i.setConfig("auto_remove_bg", if (it) "1" else "0")
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = C.Accent)
                        )
                        Text("Quitar el fondo automáticamente al sacar o elegir una foto", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(C.Card)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (product != null) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.size(width = 120.dp, height = 56.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Eliminar", color = C.Price, fontWeight = FontWeight.Bold) }
                    }
                    BigButton("Guardar", Modifier.weight(1f)) { save() }
                }
            }
        }
    }

    if (confirmDelete && product != null) {
        Confirm(
            title = "Eliminar producto",
            text = "¿Eliminar \"${product.name}\" del catálogo?",
            confirmLabel = "Eliminar",
            onNo = { confirmDelete = false }
        ) {
            Store.i.deleteProduct(product.id)
            AppState.bump()
            confirmDelete = false
            onClose()
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = C.Card,
    unfocusedContainerColor = C.Card,
    focusedBorderColor = C.Accent,
    unfocusedBorderColor = C.Border
)
