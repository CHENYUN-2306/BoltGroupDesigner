package com.chenyun.boltgroupdesigner.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import com.chenyun.boltgroupdesigner.ui.scene.SceneScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chenyun.boltgroupdesigner.ui.optimization.OptimizationScreen
import com.chenyun.boltgroupdesigner.ui.optimization.OptimizationViewModel
import com.chenyun.boltgroupdesigner.ui.reference.EngineeringLibraryScreen
import com.chenyun.boltgroupdesigner.ui.theme.DesignTokens
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.chenyun.boltgroupdesigner.ui.design.*
import com.chenyun.boltgroupdesigner.ui.home.HomeScreen
import com.chenyun.boltgroupdesigner.ui.reference.ReferenceScreen
import com.chenyun.boltgroupdesigner.ui.result.ResultScreen
import com.chenyun.boltgroupdesigner.ui.settings.*

private enum class Menu(val label: String, val icon: ImageVector) {
    Home("概览", Icons.Filled.Home), Design("设计", Icons.Filled.Build),
    Optimization("优化", Icons.Filled.Info), Result("结果", Icons.Filled.List),
    Settings("更多", Icons.Filled.Person),
}

@Composable
fun BoltNavigation(vm: DesignViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    BackHandler(route == Menu.Home.name) { confirmExit = true }
    fun show(menu: Menu) {
        vm.sceneFullscreen=false
        nav.navigate(menu.name) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        bottomBar = {
            if (!vm.sceneFullscreen && route !in listOf("history", "projects", "reference", "catalog")) {
                Column {
                    HorizontalDivider()
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        Menu.entries.forEach { menu ->
                            NavigationBarItem(selected = route == menu.name, onClick = { show(menu) },
                                icon = { Icon(menu.icon, null, Modifier.size(22.dp)) }, label = { Text(menu.label) })
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Menu.Home.name, modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(DesignTokens.motionMillis)) }, exitTransition = { fadeOut(tween(100)) },
            popEnterTransition = { fadeIn(tween(DesignTokens.motionMillis)) }, popExitTransition = { fadeOut(tween(100)) }) {
            composable(Menu.Home.name) {
                HomeScreen(vm, { show(Menu.Design) }, { confirmNew = true }, {
                    vm.step = 5
                    show(Menu.Design)
                }, { nav.navigate("reference") }, { nav.navigate("history") }, { show(Menu.Settings) },
                    { vm.calculate { show(Menu.Result) } })
            }
            composable(Menu.Design.name) {
                Column {
                    TextButton({ nav.navigate("scene") },Modifier.heightIn(min=48.dp)){Text("三维")}
                    Box(Modifier.weight(1f)){DesignScreen(vm) { show(Menu.Result) }}
                }
            }
            composable(Menu.Result.name) {
                Column {
                    TextButton({ nav.navigate("scene") },Modifier.heightIn(min=48.dp)){Text("三维")}
                    Box(Modifier.weight(1f)){ResultScreen(vm) { show(Menu.Design) }}
                }
            }
            composable("scene") { SceneScreen(vm) { vm.resultTab=3; show(Menu.Result) } }
            composable(Menu.Optimization.name) {
                val optimizer: OptimizationViewModel = viewModel()
                OptimizationScreen(optimizer,vm) { show(Menu.Design) }
            }
            composable("catalog") { EngineeringLibraryScreen { nav.popBackStack() } }
            composable("reference") {
                Column(Modifier.fillMaxSize()) {
                    Row {
                        TextButton({ nav.popBackStack() }, Modifier.heightIn(min=48.dp)) { Text("返回") }
                        TextButton({ nav.navigate("catalog") }, Modifier.heightIn(min=48.dp)) { Text("工程数据库") }
                    }
                    Box(Modifier.weight(1f)) { ReferenceScreen() }
                }
            }
            composable(Menu.Settings.name) { SettingsScreen(vm, { nav.navigate("history") }, { nav.navigate("projects") }, { nav.navigate("reference") }) }
            composable("history") {
                HistoryScreen(vm, { nav.popBackStack() }, {
                    vm.begin(it)
                    show(Menu.Design)
                })
            }
            composable("projects") {
                HistoryScreen(vm, { nav.popBackStack() }, { vm.begin(it); show(Menu.Design) }, historical = false)
            }
        }
    }

    if (confirmExit) AlertDialog(onDismissRequest={confirmExit=false},title={Text("退出工作台？")},
        text={Text("当前输入可作为草稿恢复。")},
        confirmButton={TextButton({vm.storeDraft(); confirmExit=false; activity?.finish()}){Text("保存并退出")}},
        dismissButton={TextButton({confirmExit=false}){Text("继续编辑")}})

    if (confirmNew) AlertDialog(
        onDismissRequest = { confirmNew = false },
        title = { Text("新建设计") },
        text = { Text("将以默认参数替换当前草稿。已计算的项目可在历史项目中打开。") },
        confirmButton = {
            TextButton({ confirmNew = false; vm.begin(); show(Menu.Design) }, Modifier.heightIn(min = 48.dp)) {
                Text("新建")
            }
        },
        dismissButton = {
            TextButton({ confirmNew = false }, Modifier.heightIn(min = 48.dp)) { Text("取消") }
        },
    )
}
