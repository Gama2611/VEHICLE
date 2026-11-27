package com.fleetguard.app.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fleetguard.app.ui.screens.AddAssetScreen
import com.fleetguard.app.ui.screens.AiScreen
import com.fleetguard.app.ui.screens.AssetDetailScreen
import com.fleetguard.app.ui.screens.AssetsScreen
import com.fleetguard.app.ui.screens.HomeScreen
import com.fleetguard.app.ui.screens.ObdScreen
import com.fleetguard.app.ui.screens.PlansScreen
import com.fleetguard.app.ui.screens.SettingsScreen
import com.fleetguard.app.vm.AiViewModel
import com.fleetguard.app.vm.AppViewModel
import com.fleetguard.app.vm.ObdViewModel

private data class Tab(val base: String, val label: String, val icon: ImageVector)

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val appVm: AppViewModel = viewModel()
    val obdVm: ObdViewModel = viewModel()
    val aiVm: AiViewModel = viewModel()

    val entry by nav.currentBackStackEntryAsState()
    val base = entry?.destination?.route?.substringBefore('?') ?: ""

    val tabs = remember {
        listOf(
            Tab("home", "Inicio", Icons.Filled.Home),
            Tab("assets", "Activos", Icons.Filled.DirectionsCar),
            Tab("obd", "OBD-II", Icons.Filled.Bluetooth),
            Tab("ai", "Mecánico IA", Icons.Filled.SmartToy),
            Tab("settings", "Ajustes", Icons.Filled.Settings)
        )
    }
    val showBar = tabs.any { it.base == base }

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = Color.Black) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = base == t.base,
                            onClick = {
                                nav.navigate(t.base) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label, fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) { pad ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(pad).consumeWindowInsets(pad)
        ) {
            composable("home") {
                HomeScreen(
                    vm = appVm,
                    onOpenAsset = { nav.navigate("asset/$it") },
                    onGoto = { dest ->
                        nav.navigate(dest) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onPlans = { nav.navigate("plans") }
                )
            }
            composable("assets") {
                AssetsScreen(appVm, onOpen = { nav.navigate("asset/$it") }, onAdd = { nav.navigate("asset_add") })
            }
            composable("asset_add") {
                AddAssetScreen(appVm, onBack = { nav.popBackStack() })
            }
            composable("asset/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                val id = e.arguments?.getLong("id") ?: 0L
                AssetDetailScreen(
                    vm = appVm,
                    assetId = id,
                    onBack = { nav.popBackStack() },
                    onAskAi = { nav.navigate("ai?assetId=$it") }
                )
            }
            composable("obd") {
                ObdScreen(obdVm, appVm, onAskAi = { nav.navigate("ai?assetId=$it") })
            }
            composable(
                "ai?assetId={assetId}",
                arguments = listOf(navArgument("assetId") {
                    type = NavType.LongType
                    defaultValue = -1L
                })
            ) { e ->
                val id = e.arguments?.getLong("assetId") ?: -1L
                AiScreen(
                    ai = aiVm,
                    appVm = appVm,
                    initialAssetId = if (id > 0) id else null,
                    onOpenSettings = { nav.navigate("settings") }
                )
            }
            composable("settings") {
                SettingsScreen(aiVm, onPlans = { nav.navigate("plans") })
            }
            composable("plans") {
                PlansScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}
