@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tienda.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// ---------- Tema claro / oscuro ----------

object ThemeState {
    /** "system", "light" o "dark" */
    var mode by mutableStateOf("system")
    var systemDark by mutableStateOf(false)
    val dark: Boolean
        get() = when (mode) {
            "dark" -> true
            "light" -> false
            else -> systemDark
        }
}

/** Colores de la app. Cambian solos según el modo claro u oscuro. */
object C {
    private fun pick(light: Long, dark: Long): Color = Color(if (ThemeState.dark) dark else light)

    val Bg: Color get() = pick(0xFFF3EFE6, 0xFF121614)
    val Card: Color get() = pick(0xFFFFFFFF, 0xFF1E2421)
    val Border: Color get() = pick(0xFFDDD5C4, 0xFF39433F)
    val Accent: Color get() = Color(0xFF2E7D6B)
    val AccentDark: Color get() = Color(0xFF1F5949)
    val AccentLight: Color get() = pick(0xFFE4F0EC, 0xFF234039)
    /** Verde para textos e íconos (oscuro en modo claro, claro en modo oscuro). */
    val Title: Color get() = pick(0xFF1F5949, 0xFF86D6BF)
    val Text: Color get() = pick(0xFF2B2B2B, 0xFFE9EDEB)
    val Muted: Color get() = pick(0xFF767267, 0xFF9DA8A3)
    val Price: Color get() = pick(0xFF8B1A1A, 0xFFE57373)
    val SelfUse: Color get() = pick(0xFF7B5EA7, 0xFFA88BD6)
    val Chip: Color get() = pick(0xFFE7E1D2, 0xFF2D3532)
    val ImgBg: Color get() = pick(0xFFF1EDE2, 0xFF2A312E)
    val SurfaceVar: Color get() = pick(0xFFEAE4D5, 0xFF2A312E)
    val TopBar: Color get() = pick(0xFF2E7D6B, 0xFF1B3D34)
}

@Composable
fun TiendaTheme(content: @Composable () -> Unit) {
    val scheme = if (ThemeState.dark) {
        darkColorScheme(
            primary = C.Accent,
            onPrimary = Color.White,
            primaryContainer = C.AccentLight,
            onPrimaryContainer = C.Title,
            secondary = C.AccentDark,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Card,
            onSurface = C.Text,
            surfaceVariant = C.SurfaceVar,
            onSurfaceVariant = C.Muted,
            surfaceContainer = C.Card,
            outline = C.Border,
            error = C.Price
        )
    } else {
        lightColorScheme(
            primary = C.Accent,
            onPrimary = Color.White,
            primaryContainer = C.AccentLight,
            onPrimaryContainer = C.Title,
            secondary = C.AccentDark,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Card,
            onSurface = C.Text,
            surfaceVariant = C.SurfaceVar,
            onSurfaceVariant = C.Muted,
            surfaceContainer = C.Card,
            outline = C.Border,
            error = C.Price
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Estado global muy simple: cada vez que cambia la base, se sube la versión y las pantallas se recargan. */
object AppState {
    var version by mutableIntStateOf(0)
    fun bump() { version++ }
}

// ---------- Utilidades ----------

fun money(v: Long): String {
    val digits = Math.abs(v).toString().reversed().chunked(3).joinToString(".").reversed()
    return (if (v < 0) "-\$" else "\$") + digits
}

fun compact(v: Long): String {
    val a = Math.abs(v)
    val sign = if (v < 0) "-" else ""
    return when {
        a >= 1_000_000 -> sign + String.format(Locale.US, "%.1fM", a / 1_000_000.0)
        a >= 10_000 -> sign + (a / 1000) + "k"
        a >= 1_000 -> sign + String.format(Locale.US, "%.1fk", a / 1000.0)
        else -> v.toString()
    }
}

fun normalize(text: String): String {
    val n = Normalizer.normalize(text, Normalizer.Form.NFD)
    return n.replace(Regex("\\p{Mn}+"), "").lowercase()
}

/** "2026-09-01 07:09:22" -> "01/09 07:09" */
fun prettyDate(s: String): String =
    if (s.length >= 16) s.substring(8, 10) + "/" + s.substring(5, 7) + " " + s.substring(11, 16) else s

fun fillGaps(points: List<DayPoint>): List<DayPoint> {
    if (points.size < 2) return points
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val map = points.associate { it.day to it.value }
    val start = fmt.parse(points.first().day) ?: return points
    val end = fmt.parse(points.last().day) ?: return points
    val cal = Calendar.getInstance()
    cal.time = start
    val out = ArrayList<DayPoint>()
    var guard = 0
    while (!cal.time.after(end) && guard < 800) {
        val d = fmt.format(cal.time)
        out.add(DayPoint(d, map[d] ?: 0L))
        cal.add(Calendar.DAY_OF_YEAR, 1)
        guard++
    }
    return out
}

fun toast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

// ---------- Imágenes de producto ----------

object ImgCache {
    val map = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
}

/** Copia la imagen elegida a la carpeta de la app, achicada (máx. 480 px). */
fun saveProductImage(ctx: Context, uri: Uri): String? {
    try {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 960 || bounds.outHeight / sample > 960) sample *= 2
        val opts = BitmapFactory.Options()
        opts.inSampleSize = sample
        var bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val orientation = try {
            ctx.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg != 0f) {
            val m = Matrix()
            m.postRotate(deg)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val big = Math.max(bmp.width, bmp.height)
        if (big > 480) {
            val k = 480f / big
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true)
        }
        val dir = File(ctx.filesDir, "product_images")
        dir.mkdirs()
        val file = File(dir, "img_" + System.currentTimeMillis() + ".jpg")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return file.absolutePath
    } catch (e: Exception) {
        return null
    }
}

@Composable
fun ProductImage(path: String?, modifier: Modifier = Modifier) {
    var bmp by remember(path) { mutableStateOf<Bitmap?>(if (path != null) ImgCache.map.get(path) else null) }
    LaunchedEffect(path) {
        if (path != null && bmp == null) {
            val b = withContext(Dispatchers.IO) {
                try {
                    if (File(path).exists()) BitmapFactory.decodeFile(path) else null
                } catch (e: Exception) {
                    null
                }
            }
            if (b != null) {
                ImgCache.map.put(path, b)
                bmp = b
            }
        }
    }
    val cut = path?.endsWith(".png") == true
    Box(modifier.background(if (cut) Color.White else C.ImgBg), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Text("Sin imagen", color = C.Muted, fontSize = 12.sp)
        }
    }
}

// ---------- Componentes ----------

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = C.Accent,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
    ) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = C.Title)
    }
}

@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    color: Color = C.Accent,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(24.dp),
        color = if (selected) color else C.Chip,
        contentColor = if (selected) Color.White else C.Text
    ) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Pill(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun RoundBtn(label: String, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(C.AccentLight)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = C.Title)
    }
}

@Composable
fun Stepper(value: Int, size: Dp = 48.dp, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundBtn("−", size) { onChange(value - 1) }
        Text(
            value.toString(),
            modifier = Modifier.width(48.dp),
            textAlign = TextAlign.Center,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        RoundBtn("+", size) { onChange(value + 1) }
    }
}

@Composable
fun SearchField(value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(hint, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 15.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Limpiar")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = TextStyle(fontSize = 17.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = C.Card,
            unfocusedContainerColor = C.Card,
            focusedBorderColor = C.Accent,
            unfocusedBorderColor = C.Border
        )
    )
}

@Composable
fun NumField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    allowNegative: Boolean = false,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { s ->
            onChange(s.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) || (allowNegative && it == '-') })
        },
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        textStyle = TextStyle(fontSize = 18.sp),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = C.Card,
            unfocusedContainerColor = C.Card,
            focusedBorderColor = C.Accent,
            unfocusedBorderColor = C.Border
        )
    )
}

@Composable
fun Confirm(
    title: String,
    text: String,
    confirmLabel: String = "Aceptar",
    onNo: () -> Unit,
    onYes: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onNo,
        containerColor = C.Card,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onYes) { Text(confirmLabel, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        },
        dismissButton = {
            TextButton(onClick = onNo) { Text("Cancelar", fontSize = 16.sp) }
        }
    )
}

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
        Text(text, color = C.Muted, fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Title)
}

val SpaceSm = Arrangement.spacedBy(8.dp)
