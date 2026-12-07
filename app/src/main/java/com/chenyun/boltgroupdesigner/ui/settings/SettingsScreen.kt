package com.chenyun.boltgroupdesigner.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.repository.StoredProject
import com.chenyun.boltgroupdesigner.data.local.ThemeMode
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.components.ProjectJsonExport

@Composable
fun SettingsScreen(vm: DesignViewModel, history: () -> Unit, projects: () -> Unit, reference: () -> Unit) {
    val settings = vm.settings
    Page {
        Heading("更多")
        Panel {
            OutlinedButton(projects, Modifier.heightIn(min = 48.dp)) { Text("项目管理") }
            OutlinedButton(history, Modifier.heightIn(min = 48.dp)) { Text("历史计算记录") }
            OutlinedButton(reference, Modifier.heightIn(min = 48.dp)) { Text("规格、材料与计算资料") }
        }
        Panel {
            Text("外观与计算", style = MaterialTheme.typography.titleMedium)
            Choice("主题",ThemeMode.entries.map { it.label },settings.theme.ordinal,{ vm.theme(ThemeMode.entries[it]) })
            Choice("计算方式",listOf("手动计算","实时计算"),if (settings.live) 1 else 0,
                { vm.liveMode(it == 1) })
        }
        Panel {
            Text("新项目默认单位", style = MaterialTheme.typography.titleMedium)
            Choice("力", listOf("N", "kN"), if (settings.force == Units.Newton) 0 else 1,
                { vm.defaultUnit(if (it == 0) Units.Newton else Units.Kilonewton) })
            Choice("力矩", listOf("N·mm", "N·m"), if (settings.moment == Units.NewtonMillimetre) 0 else 1,
                { vm.defaultUnit(if (it == 0) Units.NewtonMillimetre else Units.NewtonMetre) })
            Choice("长度", listOf("mm", "m"), if (settings.length == Units.Millimetre) 0 else 1,
                { vm.defaultUnit(if (it == 0) Units.Millimetre else Units.Metre) })
            Choice("显示小数位数", (0..6).map(Int::toString), settings.precision, vm::precision)
        }
        Panel {
            Text("关于软件", style = MaterialTheme.typography.titleMedium)
            KeyValue("版本", "V1.4.1")
            Text("离线分析螺栓组的理想化载荷需求与名义应力。草稿和项目保存在本机。")
        }
    }
}

@Composable
fun HistoryScreen(vm: DesignViewModel, back: () -> Unit, open: (DesignInput) -> Unit, historical: Boolean = true) {
    val entries = if (historical) vm.history else vm.projects
    var naming by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<StoredProject?>(null) }
    var remove by remember { mutableStateOf<StoredProject?>(null) }
    var name by remember { mutableStateOf("") }
    Page {
        Heading(if (historical) "历史计算记录" else "项目管理", if (historical) "最近 30 个已计算方案" else null)
        TextButton(back, Modifier.heightIn(min = 48.dp)) { Text("返回") }
        if (!historical) Panel { ProjectJsonExport(vm.draft) }
        if (!historical) Button({ name = vm.draft.name; naming = true }, Modifier.heightIn(min = 48.dp)) { Text("保存当前草稿") }
        if (entries.isEmpty()) Panel { Text(if (historical) "完成计算后，方案会显示在这里。" else "尚无手动保存的项目。") }
        entries.forEach { project ->
            Panel {
                Text(project.draft.name, style = MaterialTheme.typography.titleMedium)
                Text(project.draft.layout.label)
                if (historical) Text(if (project.engine == StoredProject.ENGINE) project.applicability else "旧计算记录 · 需要重新计算")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton({ open(project.draft) }, Modifier.heightIn(min = 48.dp)) { Text("打开设计") }
                    TextButton({ rename = project; name = project.draft.name; naming = true }, Modifier.heightIn(min = 48.dp)) { Text("重命名") }
                    TextButton({ remove = project }, Modifier.heightIn(min = 48.dp)) { Text("删除") }
                }
            }
        }
    }
    if (naming) {
        val duplicate = !historical && entries.any { it.id != rename?.id && it.draft.name == name.trim() }
        AlertDialog(
            onDismissRequest = { naming = false; rename = null },
            title = { Text(if (rename == null) "保存项目" else "重命名项目") },
            text = { Input("项目名称", name, { name = it }, if (duplicate && rename != null) "该名称已存在" else null, numeric = false) },
            confirmButton = {
                TextButton({
                    val target = rename
                    if (target == null) vm.saveProject(name) else vm.rename(target, name, historical)
                    naming = false
                    rename = null
                }, enabled = name.isNotBlank() && (rename == null || !duplicate)) {
                    Text(if (duplicate && rename == null) "覆盖同名项目" else "确认")
                }
            },
            dismissButton = { TextButton({ naming = false; rename = null }) { Text("取消") } },
        )
    }
    remove?.let { project ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("删除项目？") },
            text = { Text("将删除「${project.draft.name}」这条本机记录。") },
            confirmButton = { TextButton({ vm.delete(project, historical); remove = null }) { Text("确认删除") } },
            dismissButton = { TextButton({ remove = null }) { Text("取消") } })
    }
}
