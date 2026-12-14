@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
    val list = remember(all, query) {
        if (query.isBlank()) all
        else {
            val q = normalize(query.trim())
            all.filter { normalize(it.name).contains(q) || it.code.contains(q) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SearchField(
                value = query,
                hint = "Buscar por nombre o código…",
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)
            ) { query = it }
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

@Composable
fun ProductEditor(product: Product?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(product?.name ?: "") }
    var category by remember { mutableStateOf(product?.category ?: Store.CATEGORIES[0]) }
    var purchase by remember { mutableStateOf(product?.purchase?.toString() ?: "") }
    var sale by remember { mutableStateOf(product?.sale?.toString() ?: "") }
    var stock by remember { mutableStateOf(product?.stock?.toString() ?: "0") }
    var variants by remember { mutableStateOf(product?.variants?.joinToString(", ") ?: "") }
    var image by remember { mutableStateOf(product?.imagePath) }
    var confirmDelete by remember { mutableStateOf(false) }
    val markup = remember { Store.i.suggestedMarkup() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = saveProductImage(ctx, uri)
            if (saved != null) image = saved else toast(ctx, "No se pudo cargar la imagen")
        }
    }

    var camUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) {
            val saved = saveProductImage(ctx, u)
            if (saved != null) image = saved else toast(ctx, "No se pudo guardar la foto")
        }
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

    fun stockNow(): Int = stock.toIntOrNull() ?: 0

    fun save() {
        val n = name.trim()
        if (n.isEmpty()) {
            toast(ctx, "El nombre es obligatorio")
            return
        }
        val pp = purchase.toLongOrNull() ?: 0L
        val sp = sale.toLongOrNull() ?: Math.round(pp * (1 + markup / 100.0))
        val vs = variants.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (product == null) {
            Store.i.addProduct(n, category, image, pp, sp, stockNow(), vs)
        } else {
            Store.i.updateProduct(product.id, n, category, image, pp, sp, stockNow(), vs)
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
                            color = C.AccentDark,
                            fontSize = 14.sp
                        )
                    }

                    Text("Stock", color = C.Muted, fontSize = 14.sp)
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

                    OutlinedTextField(
                        value = variants,
                        onValueChange = { variants = it },
                        label = { Text("Variantes (opcional)") },
                        supportingText = { Text("Separadas por coma. Ej: Ariel, Ala, Querúbin") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = fieldColors()
                    )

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
                                TextButton(onClick = { image = null }) {
                                    Text("Quitar imagen", color = C.Price, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White)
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
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedBorderColor = C.Accent,
    unfocusedBorderColor = C.Border
)
