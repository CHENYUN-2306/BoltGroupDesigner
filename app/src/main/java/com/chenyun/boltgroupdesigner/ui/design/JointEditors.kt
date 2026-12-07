package com.chenyun.boltgroupdesigner.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.JointSectionCanvas
import com.chenyun.boltgroupdesigner.graphics.PreloadCurve
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
internal fun JointInput(vm: DesignViewModel, key: JointField, label: String? = null) {
    val d = vm.draft
    val type = d.joint.type(key)
    val units = d.unitText(type)
    val caption=(label ?: key.label)+if(units.isEmpty())"" else "（$units）"
    val change: (String)->Unit = { vm.update(vm.draft.copy(joint=vm.draft.joint.with(key,it))) }
    val tag="joint-${key.name}"
    if(type==JointUnit.Count) {
        val base=when(key) {
            JointField.Washers -> (0..12)
            JointField.Faces -> (1..12)
            else -> (1..20)
        }.map(Int::toString)
        val old=d.joint[key]
        val options=if(old.isNotBlank()&&old !in base)base+old else base
        Picker(caption,listOf("未指定")+options,options.indexOf(old)+1){change(if(it==0)"" else options[it-1])}
    } else if(type==JointUnit.Text) Input(caption,d.joint[key],change,modifier=Modifier.testTag(tag),numeric=false)
    else CompactNumber(caption,d.joint[key],change,tag=tag)

}

@Composable
internal fun AssemblyEditor(vm: DesignViewModel) {
    val d = vm.draft
    val j = d.joint
    var tab by rememberSaveable { mutableIntStateOf(-1) }
    var layer by rememberSaveable { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<JointField?>(null) }
    val dims = vm.boltDimensions()
    val a = remember(d, dims) { dims?.let { JointInputReader(d).assembly(it) } }
    var preview by rememberSaveable { mutableStateOf(false) }
    val groups=listOf("紧固件与孔","连接板分层","板件局部校核","螺纹与剪切面")
    Panel {
        Text("连接板 ${j.layers.size} 层 · ${j.end.label}",style=MaterialTheme.typography.titleMedium)
        groups.forEachIndexed { i,label ->
            val subtitle=when(i){
                0->if(j[JointField.Hole].isBlank())"孔径及装配尺寸待填写" else "孔径 ${j[JointField.Hole]} ${d.lengthUnit.label}"
                1->"${j.layers.size} 层 · 材料与厚度"
                2->"承压、净截面和撕裂"
                else->"剪切面和脱扣"
            }
            CompactChoice(label,subtitle){tab=i}
        }
        if(a!=null)CompactChoice("装配剖面","查看示意及尺寸"){preview=true}
    }
    if(preview && a!=null) ParameterDialog("装配剖面",{preview=false}) {
        JointSectionCanvas(a,null,d.lengthUnit){key->preview=false;edit=key}
    }
    if(tab in groups.indices) ParameterDialog(groups[tab],{tab=-1}) {
        when (tab) {
            0 -> {
                LengthUnitChoice(vm)
                listOf(JointField.Total,JointField.Shank,JointField.Thread,JointField.Grip,JointField.Hole,
                    JointField.Engage,JointField.RequiredEdge,JointField.EndDistance).forEach { JointInput(vm,it) }
                if (j.end == FastenerEnd.Nut) JointInput(vm,JointField.Nut)
                listOf(JointField.Washers,JointField.WasherInner,JointField.WasherOuter,JointField.WasherThickness)
                    .forEach { JointInput(vm,it) }
            }
            1, 2 -> {
                Button({ vm.update(d.copy(joint = j.copy(layers = j.layers + emptyMap()))); layer = j.layers.size },
                    enabled = j.layers.size < 20, modifier = Modifier.heightIn(min = 48.dp)) { Text("添加连接板层") }
                if (j.layers.isEmpty()) Text("请添加连接板层。材料与有效受压面积由项目数据确定。")
                else {
                    val index = layer.coerceIn(j.layers.indices)
                    val row = j.layers[index]
                    Choice("编辑层", j.layers.indices.map { "第 ${it+1} 层" }, index, { layer = it })
                    val fields = if (tab == 1) LayerField.entries.take(5).drop(1) else LayerField.entries.drop(5)
                    for (key in fields) {
                        val unit = d.unitText(key.type)
                        Input(key.label + if (unit.isBlank()) "" else "（$unit）", row[key].orEmpty(), { value ->
                            val snapshot = vm.draft
                            val layers = snapshot.joint.layers.toMutableList()
                            if (index < layers.size) {
                                layers[index] = layers[index] + (key to value)
                                vm.update(snapshot.copy(joint = snapshot.joint.copy(layers = layers)))
                            }
                        }, numeric = key.type != JointUnit.Text && key != LayerField.HoleWidths)
                    }
                    if (tab == 1) {
                        val candidates = com.chenyun.boltgroupdesigner.data.standards.MaterialRepository.records.filter {
                            com.chenyun.boltgroupdesigner.data.standards.MaterialRole.Plate in it.roles
                        }
                        val material=row[LayerField.Material].orEmpty()
                        val match=candidates.indexOfFirst{it.name==material}
                        val current=if(material.isBlank())0 else if(match<0)1 else match+2
                        var editMaterial by remember { mutableStateOf(false) }
                        fun setMaterial(name:String) {
                            val snapshot=vm.draft
                            val layers=snapshot.joint.layers.toMutableList()
                            if(index in layers.indices) {
                                layers[index]=layers[index]+(LayerField.Material to name)
                                vm.update(snapshot.copy(joint=snapshot.joint.copy(layers=layers)))
                            }
                        }
                        Picker("板材",listOf("未指定","自定义…")+candidates.map{it.name},current) {
                            if(it==1)editMaterial=true else setMaterial(if(it==0)"" else candidates[it-2].name)
                        }
                        if(editMaterial||current==1)Input("自定义板材及状态",material,::setMaterial,numeric=false)
                        TextButton({ vm.update(d.copy(joint = j.copy(layers = j.layers.filterIndexed { i,_ -> i != index }))) },
                            modifier = Modifier.heightIn(min = 48.dp)) { Text("移除第 ${index+1} 层") }
                    } else Text("单孔作用力及净截面内力需按实际传力路径输入。")
                }
            }
            else -> {
                JointInput(vm,JointField.Planes)
                Choice("多剪切面分担",listOf("尚未验证均匀分担","已核实各面等面积且均匀分担"), if (j.equalPlanes) 1 else 0,
                    { vm.update(d.copy(joint = j.copy(equalPlanes = it == 1))) })
                listOf(JointField.ExternalArea,JointField.InternalArea,JointField.ThreadSource,JointField.ExternalAllow,JointField.InternalAllow)
                    .forEach { JointInput(vm,it) }
            }
        }
    }
    edit?.let { key ->
        AlertDialog(onDismissRequest = { edit = null }, title = { Text(key.label) },
            text = {
                if (key == JointField.BoltDiameter && !d.joint.customBolt) {
                    Text("当前使用目录规格。修改直径需切换为用户自定义规格并提供来源。")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JointInput(vm,key)
                        if (key == JointField.BoltDiameter) {
                            JointInput(vm,JointField.Pitch)
                            JointInput(vm,JointField.BoltSource)
                        }
                    }
                }
            },
            confirmButton = {
                if (key == JointField.BoltDiameter && !d.joint.customBolt && dims != null) {
                    TextButton({
                        val old = vm.draft
                        val factor = old.lengthUnit.factor
                        val custom = old.joint.copy(customBolt = true)
                            .with(JointField.BoltDiameter, (dims.diameter/factor).toString())
                            .with(JointField.Pitch, (dims.pitch/factor).toString())
                        vm.update(old.copy(joint = custom))
                    }, Modifier.heightIn(min = 48.dp)) { Text("使用自定义规格") }
                } else TextButton({ edit = null }, Modifier.heightIn(min = 48.dp)) { Text("完成") }
            })
    }
}

@Composable
internal fun PreloadEditor(vm: DesignViewModel) {
    val d = vm.draft
    val j = d.joint
    val active = j.preloadEnabled || d.connection == Connection.Friction
    var tab by rememberSaveable { mutableIntStateOf(-1) }
    var curve by rememberSaveable { mutableStateOf(false) }
    val groups=listOf("预紧与扭矩","螺栓刚度","连接件与接触","摩擦与疲劳")
    Panel {
        if (d.connection != Connection.Friction)
            Choice("预紧分析",listOf("未启用","启用"),if (active) 1 else 0,
                { vm.update(d.copy(joint = j.copy(preloadEnabled = it == 1))) })
        else Text("预紧摩擦型连接需要有效预紧参数。")
        if (!active) {
            Text("未启用时沿用空间载荷需求分配。")
            return@Panel
        }
        groups.forEachIndexed { i,label -> CompactChoice(label,"选择或填写"){tab=i} }
        CompactChoice("预紧响应曲线","查看计算预览"){curve=true}
    }
    if(active && tab in groups.indices) ParameterDialog(groups[tab],{tab=-1}) {
        when (tab) {
            0 -> {
                Choice("预紧力输入模式",PreloadMode.entries.map { it.label },j.preloadMode.ordinal,
                    { vm.update(d.copy(joint = j.copy(preloadMode = PreloadMode.entries[it], values = j.values - JointField.PreloadTarget))) })
                JointInput(vm, JointField.PreloadTarget, j.preloadMode.label)
                if (j.preloadMode == PreloadMode.Strength) JointInput(vm,JointField.Factor)
                listOf(JointField.Error,JointField.Loss,JointField.Minimum,JointField.Maximum,JointField.NutFactor)
                    .forEach { JointInput(vm,it) }
                Text("K 受螺纹及支承面摩擦、润滑、表面处理和材料影响。留空的误差或损失按未指定修正处理；工程输入请按项目核实。")
            }
            1 -> {
                listOf(JointField.BoltK,JointField.BoltE,JointField.BoltPoisson,JointField.EffectiveShank,
                    JointField.EffectiveThread,JointField.HeadEquivalent,JointField.NutEquivalent).forEach { JointInput(vm,it) }
                Text("提供已知刚度时优先采用。等效段长须由用户提供或按项目验证。")
            }
            2 -> {
                Choice("连接件刚度",MemberModel.entries.map { it.label },j.memberModel.ordinal,
                    { vm.update(d.copy(joint = j.copy(memberModel = MemberModel.entries[it]))) })
                if (j.memberModel == MemberModel.Direct) JointInput(vm,JointField.MemberK)
                else if (j.memberModel == MemberModel.Area) Text("在连接板分层中填写各层 E、厚度与有效受压面积。")
                else Text("压力锥模式尚未验证。")
                Choice("载荷引入",listOf("未确认或非同轴","已确认理想同轴引入"),if (j.coaxial) 1 else 0,
                    { vm.update(d.copy(joint = j.copy(coaxial = it == 1))) })
                Text("仅单螺栓且无倾覆力矩可启用同轴接触与分离曲线。")
            }
            else -> {
                if (d.connection == Connection.Friction) {
                    JointInput(vm,JointField.Faces)
                    JointInput(vm,JointField.Friction)
                    Text("仅开放一个有效摩擦面的纯平移抗滑移。")
                }
                JointInput(vm,JointField.FatigueMin)
                JointInput(vm,JointField.FatigueMax)
            }
        }
    }
    if (active && curve) ParameterDialog("预紧响应",{curve=false}) {
        val preview = remember(d) {
            val layout = geometry(d)
            val (section, allowables) = vm.sectionInputs()
            val dims = vm.boltDimensions()
            val loads = spatialLoads(d).load
            if (layout.points.size != 1 || section == null || dims == null || loads == null) null
            else runCatching {
                val spatial = SpatialBoltGroupCalculator.calculate(layout.points,loads,section,allowables)
                DesignCheckEngine.evaluate(JointInputReader(d).design(layout,dims,section,allowables),spatial)
            }.getOrNull()
        }
        if (preview?.operatingContact != null) PreloadCurve(preview,d.forceUnit) else Text("请先完成可用的单螺栓预紧输入。")
    }
}
