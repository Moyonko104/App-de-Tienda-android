@file:OptIn(ExperimentalMaterial3Api::class)

package com.tienda.app

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        ThemeState.mode = Store.i.getConfig("theme_mode") ?: "system"
        ThemeState.systemDark =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        try {
            Store.i.monthlyBackup()
        } catch (e: Exception) {
            // si falla la copia automática, la app sigue funcionando igual
        }
        setContent {
            TiendaTheme {
                AppRoot()
            }
        }
    }
}

private data class NavItem(val title: String, val icon: ImageVector)

@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableStateOf(0) }
    val dark = ThemeState.dark
    val barColor = C.Card
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            window.navigationBarColor = barColor.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
        }
    }
    val nav = listOf(
        NavItem("Vender", Icons.Default.ShoppingCart),
        NavItem("Catálogo", Icons.Default.List),
        NavItem("Deudores", Icons.Default.Person),
        NavItem("Historial", Icons.Default.DateRange),
        NavItem("Más", Icons.Default.Menu)
    )

    Scaffold(
        containerColor = C.Bg,
        topBar = {
            TopAppBar(
                title = { Text(nav[tab].title, fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = C.TopBar,
                    titleContentColor = Color.White
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = C.Card) {
                nav.forEachIndexed { i, item ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = C.AccentLight,
                            selectedIconColor = C.Title,
                            selectedTextColor = C.Title,
                            unselectedIconColor = C.Muted,
                            unselectedTextColor = C.Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> SellScreen()
                1 -> CatalogScreen()
                2 -> DebtsScreen()
                3 -> HistoryScreen()
                else -> MoreScreen()
            }
        }
    }
}
