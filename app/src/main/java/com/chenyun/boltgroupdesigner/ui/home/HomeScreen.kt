package com.chenyun.boltgroupdesigner.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.validation.geometry
import com.chenyun.boltgroupdesigner.graphics.BoltLayoutCanvas
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel

@Composable
fun HomeScreen(vm: DesignViewModel, design: () -> Unit, fresh: () -> Unit, quick: () -> Unit,
               reference: () -> Unit, history: () -> Unit, settings: () -> Unit) {
    val d = vm.draft
    val geo = remember(d.layout, d.fields, d.custom, d.lengthUnit) { geometry(d) }
    Page {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Heading("螺栓组设计助手", "机械连接 · 工程设计与校核") }
            IconButton(settings, Modifier.size(48.dp)) { Icon(Icons.Default.Settings, "设置") }
        }
        Panel {
            Text(d.name, style = MaterialTheme.typography.titleLarge)
            Text("${d.layout.label} · ${MetricBolts.sizes[d.bolt].label} × ${geo.points.size} · ${MetricBolts.grades[d.grade]} 级",
                style = MaterialTheme.typography.bodyLarge)
            Text(vm.result?.status ?: "待计算", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary)
        }
        Panel {
            Text("布置预览", style = MaterialTheme.typography.titleMedium)
            BoltLayoutCanvas(geo.points, geo.edge, Modifier.height(154.dp), lengthUnit = d.lengthUnit)
        }
        listOf(listOf("新建设计" to fresh, "基础校核" to quick), listOf("标准资料" to reference, "历史项目" to history))
            .forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (title, action) ->
                        ElevatedButton(onClick = action, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = ButtonDefaults.elevatedButtonElevation(defaultElevation = 0.dp)) { Text(title) }
                    }
                }
            }
        Button(design, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("开始螺栓组设计") }
    }
}
