package com.chenyun.boltgroupdesigner.ui.reference

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialBoltGroupCalculator
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
fun ReferenceScreen() {
    var section by rememberSaveable { mutableIntStateOf(0) }
    Page {
        Heading("资料", "本地规格与计算说明")
        Choice("资料目录", listOf("螺栓规格", "性能等级", "计算公式", "适用条件", "标准库", "材料库"), section, { section = it })
        when (section) {
            0 -> Panel {
                Text("公制粗牙及部分细牙螺距 · M3–M64", style = MaterialTheme.typography.titleMedium)
                Text("规格对照参考 ISO 261 / ISO 262。项目采用的标准版本和产品对应关系待核实。")
                MetricBolts.sizes.sortedBy { it.diameter }.forEach { spec ->
                    KeyValue(spec.label, "${number(spec.pitch)} / ${MetricBolts.pitches(spec).drop(1).joinToString()} mm")
                }
                Text(MetricBolts.PITCH_SOURCE)
            }
            1 -> Panel {
                Text("常见性能等级", style = MaterialTheme.typography.titleMedium)
                Text(MetricBolts.grades.joinToString(" · "))
                Text("等级仅用于记录。参考 ISO 898-1 与 GB/T 3098.1，具体适用范围和条款待按项目核实。许用值由用户输入。")
            }
            2 -> {
                Panel {
                    Text("形心与空间偏心", style = MaterialTheme.typography.titleMedium)
                    Text("C = (Σxi/n, Σyi/n)，n 为螺栓数，坐标单位 mm。Mc = M + e × F，e 为相对形心的作用点，F 以 N 输入，Mc 单位 N·mm。")
                }
                Panel {
                    Text("离散几何与剪力", style = MaterialTheme.typography.titleMedium)
                    Text("Ix = ΣYi²，Iy = ΣXi²，Ixy = ΣXiYi，J = Ix + Iy，单位 mm²。刚性板、等刚度、无摩擦分担时，Vd = (Fx/n, Fy/n)，Vt = Mzc/J · (−Yi, Xi)，单位 N。")
                }
                Panel {
                    Text("轴向支承与名义应力", style = MaterialTheme.typography.titleMedium)
                    Text("Ni = Fz/n + aXi + bYi，系数由离散几何矩阵求解，轴向需求单位 N。τ = |V|/A剪，正轴向需求的 σ = Ni/A拉，单位 MPa。理想化组合指标 √(σ² + 3τ²)。")
                    Text("A = πd²/4，As ≈ π(d − 0.9382P)²/4，面积 mm²，公称直径 d 与螺距 P 单位 mm。")
                    Text(SpatialBoltGroupCalculator.MODEL)
                }
            }
            3 -> Panel {
                Text(SpatialBoltGroupCalculator.MODEL)
                Text("标准索引（版本与项目条款待核实）", style = MaterialTheme.typography.titleMedium)
                listOf("GB/T 3098.1", "GB/T 5782", "GB/T 5783", "GB/T 70.1", "ISO 898-1", "VDI 2230", "GB 50017").forEach { Text(it) }
                Text("应用仅提供所述理想化模型与用户许用值比较。")
            }
            4 -> StandardRepository.records.forEach { record ->
                Panel {
                    Text("${record.code}${record.year?.let { ":$it" }.orEmpty()} · ${record.title}",style = MaterialTheme.typography.titleMedium)
                    KeyValue(record.kind.label,record.verification.label)
                    Text(record.scope)
                    Text("支持：${record.supported}。待实现：${record.unsupported}。")
                    Text(record.source)
                }
            }
            else -> {
                var role by rememberSaveable { mutableIntStateOf(0) }
                Choice("材料类别",MaterialRole.entries.map { it.label },role,{ role = it })
                MaterialRepository.records.filter { MaterialRole.entries[role] in it.roles }.forEach { item ->
                    Panel {
                        Text(item.name,style = MaterialTheme.typography.titleMedium)
                        KeyValue(item.category,item.verification.label)
                        Text("供货状态、尺寸适用范围和材料证明待填。应用不从材料名称赋予工程强度或许用值。")
                        Text(item.source)
                    }
                }
            }
        }
    }
}
