package com.chenyun.boltgroupdesigner.ui.reference

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialBoltGroupCalculator
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
fun ReferenceScreen() {
    var section by rememberSaveable { mutableIntStateOf(0) }
    Page {
        Heading("资料", "离线规格表与计算依据")
        Choice("资料目录", listOf("公制粗牙", "计算模型", "参考标准"), section, { section = it })
        when (section) {
            0 -> Panel {
                Text("公称规格 / 粗牙螺距", style = MaterialTheme.typography.titleMedium)
                MetricBolts.sizes.forEach { KeyValue(it.label, "${format(it.pitch)} mm") }
            }
            1 -> Panel {
                Text(SpatialBoltGroupCalculator.MODEL)
                Text("J = Σ(Xᵢ² + Yᵢ²) · 单位 mm²")
                Text("Vd = (Fx/n, Fy/n)")
                Text("Vtᵢ = (−Mz·Yᵢ/J, Mz·Xᵢ/J)")
                Text("τᵢ = |Vd + Vtᵢ| / A剪")
                Text("Mc = M + e × F，统一换算至形心。")
                Text("Ni = Fz/n + aXi + bYi；[Iy Ixy; Ixy Ix] · (a, b) = (−Myc, Mxc)。")
                Text("压向结果表示支承反力需求。拉向结果可用于名义拉应力和理想化拉剪指标。")
                Text("光杆面积 A = πd²/4。近似螺纹拉伸应力面积 As = π(d − 0.9382P)²/4。")
            }
            else -> Panel {
                Text("ISO 261 · 公制螺纹总体方案")
                Text("ISO 898-1 · 螺栓、螺钉和螺柱的机械性能")
                Text("工程校核应使用项目适用标准核实有效剪切面积、设计许用值、最小中心距、边距及连接的其他失效模式。")
            }
        }
    }
}
