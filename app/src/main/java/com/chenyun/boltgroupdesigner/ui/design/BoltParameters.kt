package com.chenyun.boltgroupdesigner.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.model.AllowableStresses
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
internal fun BoltParameters(vm: DesignViewModel, limits: AllowableStresses, errors: Map<String,String>) {
    val d=vm.draft
    val spec=MetricBolts.sizes[d.bolt]
    val j=d.joint
    val dims=vm.boltDimensions()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val automatic=j[JointField.AllowableMode]=="proof"
    val catalog=MetricBolts.grades
    val others=MaterialRepository.records.filter { MaterialRole.Bolt in it.roles && it.name !in catalog }.map { it.name }
    val materials=listOf("未指定","自定义…")+catalog.map { "碳钢／合金钢 · $it" }+others
    val material=j[JointField.BoltMaterial]
    val materialIndex=when {
        material.isBlank()->0
        material in catalog->catalog.indexOf(material)+2
        material in others->others.indexOf(material)+2+catalog.size
        else->1
    }
    fun joint(key:JointField,v:String) { vm.update(vm.draft.copy(joint=vm.draft.joint.with(key,v))) }
    Panel {
        CompactTabs(listOf("规格与材料","截面与面积","许用应力"),tab,{tab=it})
        when(tab) {
            0 -> {
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Picker("规格",MetricBolts.sizes.map{it.label}+"自定义…",
                        if(j.customBolt) MetricBolts.sizes.size else d.bolt,Modifier.weight(1f)) {
                        if(it==MetricBolts.sizes.size) dialog="自定义规格"
                        else vm.update(vm.draft.copy(bolt=it,joint=j.copy(customBolt=false,pitchIndex=0)))
                    }
                    if (!j.customBolt) {
                        val pitches=MetricBolts.pitches(spec)
                        Picker("螺距 · mm",pitches.mapIndexed { i,p -> "${if(i==0)"粗牙" else "细牙"} ${number(p)}" },
                            j.pitchIndex.coerceIn(pitches.indices),Modifier.weight(1f)) {
                            vm.update(vm.draft.copy(joint=j.copy(pitchIndex=it)))
                        }
                    } else CompactChoice("自定义尺寸",dims?.let { "M${number(it.diameter)} × ${number(it.pitch)}" } ?: "待填写",Modifier.weight(1f)) {
                        dialog="自定义规格"
                    }
                }
                Picker("螺栓材料／等级",materials,materialIndex) { i ->
                    when {
                        i==1 -> dialog="螺栓材料"
                        i==0 -> joint(JointField.BoltMaterial,"")
                        i<2+catalog.size -> vm.update(d.copy(grade=i-2,joint=j.with(JointField.BoltMaterial,catalog[i-2])))
                        else -> joint(JointField.BoltMaterial,others[i-2-catalog.size])
                    }
                }
                val nuts=MaterialRepository.records.filter { MaterialRole.Nut in it.roles }.map{it.name}
                val nut=j[JointField.NutMaterial]
                Picker("螺母／内螺纹材料", listOf("未指定","自定义…")+nuts,
                    if(nut.isBlank()) 0 else if(nut in nuts) nuts.indexOf(nut)+2 else 1) { i ->
                    if(i==1) dialog="螺母材料" else joint(JointField.NutMaterial,if(i==0)"" else nuts[i-2])
                }
                if(material !in catalog) Picker("图纸所列螺栓等级",catalog,d.grade) { vm.update(d.copy(grade=it)) }
                dims?.let { Text("杆部 ${number(it.shankArea)} · 螺纹拉应力面积 ${number(it.tensionArea)} mm²",
                    style=MaterialTheme.typography.labelMedium) }
            }
            1 -> {
                Picker("剪切截面",listOf("光杆 · 公称面积","光杆 · 自定义面积","螺纹 · 自定义面积"),
                    if(d.threaded)2 else if(d.customArea)1 else 0) {
                    vm.update(d.copy(threaded=it==2,customArea=it==1,confirmSameSection=false))
                }
                Picker("拉伸面积",TensionAreaMode.entries.map{it.label},d.tensionAreaMode.ordinal) {
                    vm.update(d.copy(tensionAreaMode=TensionAreaMode.entries[it],confirmSameSection=false))
                }
                if(d.threaded||d.customArea||d.tensionAreaMode==TensionAreaMode.Custom) {
                    CompactChoice("自定义面积及来源","编辑参数") { dialog="截面参数" }
                    Picker("剪切与拉伸截面",listOf("不同或未确认","已确认同一截面"),if(d.confirmSameSection)1 else 0) {
                        vm.update(d.copy(confirmSameSection=it==1))
                    }
                }
            }
            else -> {
                Picker("许用应力取值",listOf("手动输入／已有标准值","材料等级 + 安全系数"),if(automatic)1 else 0) {
                    vm.update(d.copy(joint=j.with(JointField.AllowableMode,if(it==1)"proof" else "manual")))
                }
                if(automatic) {
                    val factors=BoltAllowablePreset.factors
                    Picker("安全系数（按设计工况选择）",factors.map{it.toString()},factors.indexOf(j[JointField.SafetyFactor].toDoubleOrNull())) {
                        joint(JointField.SafetyFactor,factors[it].toString())
                    }
                    vm.boltProof()?.let { Text("保证应力 ${number(it)} MPa · 初步校核",style=MaterialTheme.typography.labelMedium) }
                    CompactChoice("计算依据","查看公式和适用范围") { dialog="计算依据" }
                } else CompactChoice("手动许用应力",if(limits.tension==null && limits.shear==null && limits.equivalent==null) "编辑三个值" else "修改现有取值") {
                    dialog="手动许用应力"
                }
                Row(horizontalArrangement=Arrangement.SpaceEvenly,modifier=Modifier.fillMaxWidth()) {
                    listOf("拉伸" to limits.tension,"剪切" to limits.shear,"等效" to limits.equivalent).forEach { (name,value)->
                        Column { Text(name,style=MaterialTheme.typography.labelMedium);Text(value?.let { number(it) } ?: "—") }
                    }
                }
                Text("单位 MPa",style=MaterialTheme.typography.labelMedium)
            }
        }
        if(errors.isNotEmpty()) Text(errors.values.distinct().joinToString("；"),color=MaterialTheme.colorScheme.error,
            style=MaterialTheme.typography.labelMedium)
    }
    if(dialog.isNotEmpty()) ParameterDialog(dialog,{dialog=""}) {
        when(dialog) {
            "自定义规格" -> {
                if(!j.customBolt) TextButton({
                    vm.update(d.copy(joint=j.copy(customBolt=true)
                        .with(JointField.BoltDiameter,(spec.diameter/d.lengthUnit.factor).toString())
                        .with(JointField.Pitch,(spec.pitch/d.lengthUnit.factor).toString())))
                },Modifier.heightIn(min=48.dp)) {Text("启用自定义规格")}
                else {
                    JointInput(vm,JointField.BoltDiameter)
                    JointInput(vm,JointField.Pitch)
                    JointInput(vm,JointField.BoltSource)
                }
            }
            "螺栓材料" -> JointInput(vm,JointField.BoltMaterial)
            "螺母材料" -> JointInput(vm,JointField.NutMaterial)
            "截面参数" -> {
                if(d.threaded||d.customArea) {
                    DesignField(vm,Field.Area,errors)
                    Input(Field.Source.label,d[Field.Source],{vm.update(vm.draft.with(Field.Source,it))},numeric=false)
                }
                if(d.tensionAreaMode==TensionAreaMode.Custom) {
                    DesignField(vm,Field.TensionArea,errors)
                    Input(Field.TensionSource.label,d[Field.TensionSource],{vm.update(vm.draft.with(Field.TensionSource,it))},numeric=false)
                }
            }
            "手动许用应力" -> listOf(Field.AllowableTension,Field.Allowable,Field.AllowableEquivalent).forEach { DesignField(vm,it,errors) }
            else -> {
                FormulaBlock(fraction("σ许 = ","Sₚ","n"),fraction("τ许 = ","σ许","√3"),equation("σ等效许 = σ许"))
                Text("Sₚ 为螺栓保证应力，n 为所选安全系数。只用于已确认性能等级的粗牙碳钢或合金钢螺栓初步校核；剪切换算采用 von Mises 关系。板件、螺纹脱扣和疲劳仍按各自依据输入。")
                Text(BoltAllowablePreset.source,style=MaterialTheme.typography.labelMedium)
            }
        }
    }
}
