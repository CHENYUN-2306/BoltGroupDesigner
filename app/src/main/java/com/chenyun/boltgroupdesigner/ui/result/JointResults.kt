package com.chenyun.boltgroupdesigner.ui.result

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.JointAssembly
import com.chenyun.boltgroupdesigner.graphics.JointSectionCanvas
import com.chenyun.boltgroupdesigner.graphics.PreloadCurve
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
internal fun ComprehensiveSummary(result: JointResult, force: Units, moment: Units) {
    Panel {
        Text(result.status,style = MaterialTheme.typography.titleLarge)
        val pass = result.checks.count { it.state == CheckState.Pass }
        val fail = result.checks.count { it.state == CheckState.Fail }
        val unfinished = result.checks.count { it.required && it.state !in listOf(CheckState.Pass,CheckState.Fail) }
        KeyValue("已完成 / 满足 / 不满足 / 待完成","${pass+fail} / $pass / $fail / $unfinished")
        val max = result.checks.maxOfOrNull { it.utilization ?: -1.0 }
        KeyValue("最大利用率",max?.takeIf { it >= 0 }?.let { number(it*100) + "%" } ?: "—")
        if (max != null && max >= 0) KeyValue("控制位置",result.checks.filter { it.utilization == max }
            .joinToString("；") { "${it.name} ${it.location}" })
        KeyValue("接触状态",result.contact?.state?.label ?: "请查看分离校核")
        KeyValue("滑移状态",result.slip?.state?.label ?: "请查看滑移校核")
        result.preload?.let { p ->
            fun rangeText(r: LoadRange) = listOf(r.min,r.target,r.max).joinToString(" / ") {
                format(it / force.factor,3)
            } + " ${force.label}"
            KeyValue("装配预紧 · 下限 / 目标 / 上限",rangeText(p.initial))
            KeyValue("运行剩余预紧 · 下限 / 目标 / 上限",rangeText(p.remaining))
            val precision = LocalPrecision.current
            p.torque?.let { t -> KeyValue("估算扭矩 · 下限 / 目标 / 上限",
                listOf(t.min,t.target,t.max).joinToString(" / ") { format(it/moment.factor,precision) } + " ${moment.label}") }
        }
        result.strengthContact?.let { KeyValue("最大运行螺栓力","${number(it.bolt / force.factor)} ${force.label}") }
        result.operatingContact?.let {
            KeyValue("目标预紧工况螺栓力","${number(it.bolt / force.factor)} ${force.label}")
            KeyValue("目标预紧工况夹紧力","${number(it.clamp / force.factor)} ${force.label}")
        }
    }
}
@Composable
internal fun FailureCards(result: JointResult, assembly: JointAssembly?, unit: Units) {
    var expanded by rememberSaveable { mutableIntStateOf(-1) }
    result.checks.forEachIndexed { i, check ->
        Panel {
            Text(check.name,style = MaterialTheme.typography.titleMedium)
            KeyValue(check.location.ifBlank { "计算状态" },check.state.label)
            check.value?.let { KeyValue("计算值","${number(it)} ${check.unit}") }
            TextButton({ expanded = if (expanded == i) -1 else i },Modifier.heightIn(min = 48.dp)) {
                Text(if (expanded == i) "收起" else "模型与计算详情")
            }
            if (expanded == i) {
                if (assembly != null) JointSectionCanvas(assembly,result,unit)
                FormulaBlock(*check.formula.split("，").map(::equation).toTypedArray())
                KeyValue("许用值或容量",check.limit?.let { "${number(it)} ${check.unit}" } ?: "—")
                KeyValue("利用率",check.utilization?.let { "${number(it*100)}%" } ?: "—")
                KeyValue("裕度比",check.margin?.let { number(it) } ?: "—")
                check.inputs.forEach { (key,value) -> KeyValue(key,number(value)) }
                Text(check.explanation)
                Text("依据：${check.source}")
                if (check.state == CheckState.Fail && check.suggestion.isNotBlank()) Text("候选改善：${check.suggestion}")
            }
        }
    }
}
internal fun jointTrace(result: JointResult, fmt: (Double) -> String): List<ReportSection> = buildList {
    result.preload?.let { p ->
        fun range(v: LoadRange) = listOf(v.min,v.target,v.max).joinToString(" / ",transform = fmt)
        add(ReportSection("12 装配预紧与运行预紧",
            "下限 / 目标 / 上限\n装配 ${range(p.initial)} N\n运行 ${range(p.remaining)} N\n估算扭矩：${p.torque?.let { range(it) + " N·mm" } ?: "缺少 K"}",
            listOf(equation("T = K · Fᵥ · d"))))
    }
    listOf("螺栓" to result.boltStiffness,"连接件" to result.memberStiffness).forEach { (label,stiffness) ->
        if (stiffness != null) {
            val segments = stiffness.segments.joinToString("\n") {
                "${it.name}：长度 ${fmt(it.length)} mm，模量 ${fmt(it.modulus)} MPa，面积 ${fmt(it.area)} mm²，柔度 ${fmt(it.flexibility)} mm/N"
            }
            add(ReportSection("13 $label 串联刚度","刚度 ${fmt(stiffness.value)} N/mm\n${segments.ifBlank { "用户输入刚度" }}",
                listOf(fraction("k = ","1","Σ(L/EA)"))))
        }
    }
    result.contact?.let { p ->
        add(ReportSection("14 同轴接触与分离","相对刚度 ${result.ratio?.let(fmt) ?: "—"}。最小剩余预紧工况：外力 ${fmt(p.external)} N，螺栓力 ${fmt(p.bolt)} N，夹紧力 ${fmt(p.clamp)} N，残差 ${fmt(p.balanceResidual)} N，临界外载 ${fmt(p.separationLoad)} N。",
            listOf(equation("残差 = Fᵦ − Fₖ − Fₐ"),fraction("Fₐ,sep = ","Fᵥ","1 − C"))))
    }
    result.checks.forEach { check ->
        val inputs = check.inputs.entries.joinToString("；") { "${it.key}  ${fmt(it.value)}" }
        add(ReportSection(check.name,"${check.location} · ${check.state.label}\n输入：$inputs\n计算值：${check.value?.let(fmt) ?: "—"} ${check.unit}；边界：${check.limit?.let(fmt) ?: "—"} ${check.unit}\n${check.explanation}",
            check.formula.split("，").map(::equation)))
    }
}
