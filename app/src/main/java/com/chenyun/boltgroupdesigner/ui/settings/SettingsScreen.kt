package com.chenyun.boltgroupdesigner.ui.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.design.LengthUnitChoice

@Composable
fun SettingsScreen(vm: DesignViewModel, history: () -> Unit) {
    Page {
        Heading("我的")
        Panel {
            Text("项目与偏好", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(history, Modifier.heightIn(min = 48.dp)) { Text("历史项目") }
            Choice("力单位", listOf("N", "kN"), if (vm.draft.forceUnit == Units.Newton) 0 else 1,
                { vm.changeUnit(if (it == 0) Units.Newton else Units.Kilonewton) })
            Choice("力矩单位", listOf("N·mm", "N·m"), if (vm.draft.momentUnit == Units.NewtonMillimetre) 0 else 1,
                { vm.changeUnit(if (it == 0) Units.NewtonMillimetre else Units.NewtonMetre) })
            LengthUnitChoice(vm)
        }
        Panel {
            KeyValue("版本", "V1.1.0")
            Text("草稿与已计算项目保存在本机。", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun HistoryScreen(vm: DesignViewModel, back: () -> Unit, open: (DesignInput) -> Unit) {
    Page {
        Heading("历史项目", "最近 30 个已计算方案")
        TextButton(back, Modifier.heightIn(min = 48.dp)) { Text("返回") }
        if (vm.history.isEmpty()) Panel { Text("完成一次计算后，方案会显示在这里。") }
        vm.history.forEach { project ->
            Panel {
                Text(project.name, style = MaterialTheme.typography.titleMedium)
                Text(project.layout.label, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton({ open(project) }, Modifier.heightIn(min = 48.dp)) { Text("打开设计") }
            }
        }
    }
}
