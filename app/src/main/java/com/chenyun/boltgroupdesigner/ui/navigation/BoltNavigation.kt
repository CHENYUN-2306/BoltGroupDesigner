package com.chenyun.boltgroupdesigner.ui.navigation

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
import com.chenyun.boltgroupdesigner.domain.model.Connection
import com.chenyun.boltgroupdesigner.ui.design.*
import com.chenyun.boltgroupdesigner.ui.home.HomeScreen
import com.chenyun.boltgroupdesigner.ui.reference.ReferenceScreen
import com.chenyun.boltgroupdesigner.ui.result.ResultScreen
import com.chenyun.boltgroupdesigner.ui.settings.*

private enum class Menu(val label: String, val icon: ImageVector) {
    Home("首页", Icons.Filled.Home), Design("设计", Icons.Filled.Build),
    Result("结果", Icons.Filled.List), Reference("资料", Icons.Filled.Info),
    Settings("我的", Icons.Filled.Person),
}

@Composable
fun BoltNavigation(vm: DesignViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    fun show(menu: Menu) {
        nav.navigate(menu.name) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        bottomBar = {
            if (route !in listOf("history", "projects")) {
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
            enterTransition = { fadeIn(tween(130)) }, exitTransition = { fadeOut(tween(100)) },
            popEnterTransition = { fadeIn(tween(130)) }, popExitTransition = { fadeOut(tween(100)) }) {
            composable(Menu.Home.name) {
                HomeScreen(vm, { show(Menu.Design) }, { confirmNew = true }, {
                    if (vm.draft.connection != Connection.Friction) vm.step = 3
                    else vm.step = 0
                    show(Menu.Design)
                }, { show(Menu.Reference) }, { nav.navigate("history") }, { show(Menu.Settings) })
            }
            composable(Menu.Design.name) { DesignScreen(vm) { show(Menu.Result) } }
            composable(Menu.Result.name) { ResultScreen(vm) { show(Menu.Design) } }
            composable(Menu.Reference.name) { ReferenceScreen() }
            composable(Menu.Settings.name) { SettingsScreen(vm, { nav.navigate("history") }, { nav.navigate("projects") }) }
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
