package com.chenyun.boltgroupdesigner.ui.optimization

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.optimization.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.mesh.*
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.result.ReportSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val pages=listOf("工况","设计变量","约束","材料与成本","目标与算法","运行","方案")
private val modes=listOf("快速选型","约束优化","多目标优化")

@Composable
internal fun OptimizationScreen(vm:OptimizationViewModel, design:DesignViewModel, openDesign:()->Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Heading("智能选型")
        Choice("步骤",pages,vm.page,{vm.page=it})
        if(vm.message.isNotBlank()) Text(vm.message,style=MaterialTheme.typography.bodyMedium,
            color=if(vm.result?.feasible?.isNotEmpty()==true)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Box(Modifier.weight(1f)) {
            key(vm.page){
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    when(vm.page){
                        0 -> Cases(vm,design.draft)
                        1 -> Panel {
                            if(vm.mode==0)Text("快速选型沿用当前设计坐标，搜索可用标准规格和板厚。")
                            else Pattern.entries.forEach { pattern -> Toggle(pattern.label,pattern in vm.patterns) {
                                vm.patterns=if(it)vm.patterns+pattern else vm.patterns-pattern } }
                            Inputs(vm,listOf(Parameter.MinDia,Parameter.MaxDia,Parameter.Thickness)+
                                if(vm.mode==0)emptyList() else listOf(Parameter.Rows,Parameter.Cols,Parameter.Dx,Parameter.Dy,Parameter.Ring))
                        }
                        2 -> Panel {
                            Inputs(vm,listOf(Parameter.Width,Parameter.Height,Parameter.Pitch,Parameter.Edge,Parameter.MinCount,
                                Parameter.MaxCount,Parameter.Margin,Parameter.MaxMass,Parameter.MaxCost))
                            Text("筛选包含孔距、工具包络、夹紧长度、六分量平衡及名义应力。板承压、净截面、螺纹脱扣、接触和滑移需另行校核。")
                        }
                        3 -> ManufacturingInputs(vm)
                        4 -> Panel {
                            Objective.entries.forEach { objective -> Toggle(objective.label,objective in vm.objectives) {
                                vm.objectives=if(it)vm.objectives+objective else vm.objectives-objective } }
                            if(vm.mode==2){
                                Choice("算法",Algorithm.entries.map{it.label},vm.algorithm.ordinal,{vm.algorithm=Algorithm.entries[it]})
                                if(vm.algorithm==Algorithm.Single) Text("单目标按上述顺序使用首个选中目标。")
                                if(vm.algorithm==Algorithm.Nsga2) Inputs(vm,listOf(Parameter.Population,Parameter.Generations,
                                    Parameter.Seed,Parameter.Cross,Parameter.Mutation))
                                Inputs(vm,listOf(Parameter.Weights))
                            }
                            Text("综合评分按可行方案指标极差归一化，再按权重相加。")
                        }
                        5 -> RunStatus(vm)
                        6 -> Results(vm,design,openDesign)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton({if(vm.page>0)vm.page-- else vm.save()},Modifier.weight(1f).heightIn(min=48.dp)) {
                Text(if(vm.page>0)"上一步" else "保存设置")
            }
            Button({
                if(vm.page<4)vm.page++
                else if(vm.page==5 && vm.result!=null)vm.page=6
                else vm.start(design.draft)
            },Modifier.weight(1f).heightIn(min=48.dp),enabled=!vm.running||vm.page<4) {
                Text(if(vm.page<4)"下一步" else if(vm.page==5&&vm.result!=null)"查看方案" else "运行搜索")
            }
        }
    }
}

@Composable
private fun Toggle(label:String,value:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),horizontalArrangement=Arrangement.SpaceBetween,
        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Checkbox(value,onChange)
    }
}

@Composable
private fun Inputs(vm:OptimizationViewModel,fields:List<Parameter>) {
    fields.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            pair.forEach { p ->
                Column(Modifier.weight(1f)) {
                    Input(p.label,vm.raw(p),{vm.values[p]=it},signed=p==Parameter.Seed,
                        numeric=!(p==Parameter.Material||p==Parameter.Source||p in listOf(Parameter.Rows,Parameter.Cols,Parameter.Dx,
                            Parameter.Dy,Parameter.Ring,Parameter.Thickness,Parameter.Weights)))
                }
            }
        }
    }
}

@Composable
private fun ManufacturingInputs(vm:OptimizationViewModel) {
    var group by remember { mutableIntStateOf(0) }
    Panel {
        Choice("参数组",listOf("材料与装配","孔与有效截面","项目估算成本"),group,{group=it})
        when(group){
            0 -> {
                val materials=EngineeringLibrary.records.filter{it.kind==CatalogKind.Material}.map{it.name}.distinct()
                val choices=listOf("自定义") + materials
                Choice("板材料目录",choices,choices.indexOf(vm.raw(Parameter.Material)).coerceAtLeast(0),
                    {vm.values[Parameter.Material]=if(it==0)"" else choices[it]})
                Inputs(vm,listOf(Parameter.Material,Parameter.PlateDensity,Parameter.Layers,Parameter.Extra))
            }
            1 -> Inputs(vm,listOf(Parameter.Envelope,Parameter.Hole,Parameter.Engagement,Parameter.Area,Parameter.Source))
            else -> Inputs(vm,listOf(Parameter.Purchase,Parameter.PlateCost,Parameter.Process,Parameter.Assembly))
        }
    }
}

@Composable
private fun Cases(vm:OptimizationViewModel,draft:DesignInput) {
    var editing by remember { mutableIntStateOf(-1) }
    Panel {
        Choice("设计模式",modes,vm.mode,{vm.mode=it})
        Text("可从设计页录入六分量载荷和空间作用点，再加入工况列表。空列表使用当前草稿。")
        OutlinedButton({
            val name=generateSequence(1){it+1}.map{"工况 "+it}.first{n->vm.cases.none{it.name==n}}
            vm.cases+=CaseInput(name,"使用工况","1",draft)
            editing=vm.cases.lastIndex
        },Modifier.heightIn(min=48.dp),enabled=vm.cases.size<20){Text("加入当前草稿工况")}
    }
    vm.cases.forEachIndexed { i,c ->
        Panel {
            KeyValue(c.name,c.type+" · 系数 "+c.factor)
            val load=spatialLoads(c.draft).load
            Text(if(load==null)"输入无效" else "F "+load.force+" N · M "+load.moment+" N·mm")
            Row {
                TextButton({editing=i},Modifier.heightIn(min=48.dp)){Text("编辑")}
                TextButton({vm.cases.removeAt(i)},Modifier.heightIn(min=48.dp)){Text("移除")}
            }
        }
    }
    val selected=vm.cases.getOrNull(editing)
    if(selected!=null){
        var name by remember(selected){mutableStateOf(selected.name)}
        var type by remember(selected){mutableStateOf(selected.type)}
        var factor by remember(selected){mutableStateOf(selected.factor)}
        AlertDialog(onDismissRequest={editing=-1},title={Text("编辑工况")},
            text={Column {
                Input("名称",name,{name=it},numeric=false)
                val types=listOf("使用工况","极端工况","装配工况")
                Choice("工况类型",types,types.indexOf(type).coerceAtLeast(0),{type=types[it]})
                Input("载荷系数",factor,{factor=it})
            }},
            confirmButton={TextButton({vm.cases[editing]=selected.copy(name=name.trim(),type=type,factor=factor);editing=-1},
                enabled=name.isNotBlank()&&factor.toDoubleOrNull()?.let{it.isFinite()&&it>0}==true){Text("保存")}},
            dismissButton={TextButton({editing=-1}){Text("返回")}})
    }
}

@Composable
private fun RunStatus(vm:OptimizationViewModel){
    Panel {
        val p=vm.progress
        if(p!=null){
            LinearProgressIndicator(progress={(p.current.toDouble()/p.total.coerceAtLeast(1)).toFloat().coerceIn(0f,1f)},
                modifier=Modifier.fillMaxWidth())
            KeyValue("进度",""+p.current+" / "+p.total)
            KeyValue("已评价／可行／非支配",""+p.evaluations+" / "+p.feasible+" / "+p.frontier)
            KeyValue("最小质量",p.minMass?.let{number(it)+" kg"}?:"—")
            KeyValue("最低成本",p.minCost?.let{number(it)+" 元"}?:"—")
            KeyValue("最大安全裕度",p.maxMargin?.let{number(it)}?:"—")
            KeyValue("计算时间",number(p.elapsed/1000.0)+" s")
        }
        Row {
            if(vm.running){
                TextButton(vm::pause,Modifier.heightIn(min=48.dp)){Text(if(vm.paused)"继续" else "暂停")}
                TextButton(vm::finish,Modifier.heightIn(min=48.dp)){Text("提前结束")}
                TextButton(vm::cancel,Modifier.heightIn(min=48.dp)){Text("取消")}
            } else TextButton(vm::save,Modifier.heightIn(min=48.dp)){Text("保存设置")}
        }
        vm.result?.rejected?.entries?.sortedByDescending{it.value}?.take(6)?.forEach{KeyValue(it.key,it.value.toString())}
    }
}

@Composable
private fun Results(vm:OptimizationViewModel,design:DesignViewModel,openDesign:()->Unit) {
    if(vm.previous!=null) OutlinedButton({
        vm.previous?.let{design.update(it);design.storeDraft()}
        vm.previous=null
    },Modifier.heightIn(min=48.dp)){Text("撤销应用")}
    val result=vm.result ?: run { Text("运行搜索后查看方案。");return }
    val task=vm.session?:return
    if(result.feasible.isEmpty()){ Text("无可行方案"); result.rejected.entries.sortedByDescending{it.value}.take(6).forEach{KeyValue(it.key,it.value.toString())};return }
    var selectedIndex by remember(result){mutableIntStateOf(0)}
    var filter by remember(result){mutableIntStateOf(0)}
    var tab by remember(result){mutableIntStateOf(0)}
    var compare by remember(result){mutableStateOf(setOf<Int>())}
    var confirming by remember(result){mutableStateOf(false)}
    val all=result.feasible
    val selected=all[selectedIndex.coerceIn(all.indices)]
    val draft=applyCandidate(design.draft,selected,task,vm.runMaterial)
    val baseline=remember(result){runCatching { JSONObject(vm.runConfig).getJSONObject("baseline") }.getOrNull()}
    Panel {
        Choice("结果视图",listOf("推荐与 Pareto","方案详情","2–5 方案对比","导出"),tab,{tab=it})
        if(tab!=3)Choice("候选方案",all.mapIndexed{i,e->(i+1).toString()+" · "+e.design.bolt.name+" · "+e.design.positions.size+" 栓"},
            selectedIndex,{selectedIndex=it})
    }
    when(tab){
        0 -> Panel {
            var recommendation by remember(result){mutableIntStateOf(0)}
            val recommended=listOf(Objective.Mass,Objective.Cost,Objective.Margin,Objective.Footprint,Objective.Count)
            Choice("推荐",listOf("综合推荐","最轻量","最低成本","最高裕度","最紧凑","最少螺栓"),recommendation,{
                recommendation=it
                selectedIndex=all.indexOf(if(it==0)all.first() else all.minBy{e->Pareto.ordered(e,recommended[it-1])})
            })
            Text("同一方案可能满足多项推荐。结果为启用约束下的候选。")
            Choice("解集",listOf("非支配解","全部保留可行方案"),filter,{filter=it})
            Scatter(if(filter==0)result.front else all,result.front,selected,{selectedIndex=all.indexOf(it)})
        }
        1 -> Panel {
            Text(selected.design.bolt.name+" · "+selected.design.bolt.standard)
            Text("供应商 SKU "+selected.design.bolt.sku+" · "+vm.runMaterial)
            Text(selected.design.bolt.source,style=MaterialTheme.typography.bodyMedium)
            CandidateScene(selected,task,draft)
            selected.metrics.forEach{(o,v)->KeyValue(o.label,number(v)+" "+o.unit)}
            KeyValue("板厚／层数",number(selected.design.plateThickness)+" mm / "+task.manufacturing.layers)
            KeyValue("安装宽／高",selected.checks.take(2).map{number(it.actual?:0.0)}.joinToString(" / ")+" mm")
            selected.cases.sortedByDescending{it.utilization}.forEach {
                KeyValue(it.name,"#"+it.critical+" · "+number(it.peakStress)+" MPa · "+number(it.utilization*100)+"%")
            }
            selected.checks.forEach{KeyValue(it.name,if(it.actual==null)"满足" else number(it.actual)+" / "+number(it.limit?:0.0)+" "+it.unit)}
            Button({confirming=true},Modifier.heightIn(min=48.dp)){Text("应用到当前设计")}
        }
        2 -> Panel {
            Toggle("加入对比所选方案",selectedIndex in compare) {
                compare=if(it&&compare.size<5)compare+selectedIndex else if(!it)compare-selectedIndex else compare
            }
            if(compare.size<2)Text("请选择 2–5 个保留方案。")
            else {
                baseline?.let{Text("原始草稿已随优化配置保存。原草稿缺少统一的成本及校核输入时仅保存参数。")}
                compare.forEach { i ->
                    val e=all[i]
                    Text("方案 "+(i+1)+" · "+e.design.bolt.name,style=MaterialTheme.typography.titleMedium)
                    e.metrics.forEach{(o,v)->KeyValue(o.label,number(v)+" "+o.unit)}
                    OutlinedButton({selectedIndex=i;tab=1},Modifier.heightIn(min=48.dp)){Text("查看此方案三维")}
                }
            }
        }
        else -> OptimizationExports(vm,result,selected)
    }
    if(confirming) AlertDialog(onDismissRequest={confirming=false},title={Text("应用优化方案？")},
        text={Text("将用 "+selected.design.bolt.name+"、"+selected.design.positions.size+" 栓及 "+number(selected.design.plateThickness)+
            " mm 单层板厚替换当前几何与规格。写入利用率最高的折算工况。优化记录保留全部工况。")},
        confirmButton={TextButton({vm.previous=design.draft;design.update(draft);design.storeDraft();confirming=false;openDesign()}){Text("确认应用")}},
        dismissButton={TextButton({confirming=false}){Text("返回")}})
}

@Composable
private fun Scatter(points:List<Evaluation>,front:List<Evaluation>,selected:Evaluation,onPick:(Evaluation)->Unit){
    var x by remember{mutableStateOf(Objective.Mass)}
    var y by remember{mutableStateOf(Objective.Cost)}
    var z by remember{mutableIntStateOf(0)}
    val objectives=Objective.entries
    Choice("横轴",objectives.map{it.label},x.ordinal,{x=objectives[it]})
    Choice("纵轴",objectives.map{it.label},y.ordinal,{y=objectives[it]})
    Choice("深度轴",listOf("二维")+objectives.map{it.label},z,{z=it})
    fun range(axis:Objective):List<Double>{
        val min=points.minOfOrNull{it.metrics.getValue(axis)}?:0.0
        val max=points.maxOfOrNull{it.metrics.getValue(axis)}?:0.0
        return points.map{if(max>min)(it.metrics.getValue(axis)-min)/(max-min) else .5}
    }
    val xs=range(x);val ys=range(y);val zs=if(z==0)emptyList() else range(objectives[z-1])
    fun place(i:Int,w:Float,h:Float):Offset{
        val depth=zs.getOrElse(i){0.0}
        val scale=if(z==0).80 else .65
        return Offset(w*(.10+scale*xs[i]+.15*depth).toFloat(),h*(.90-scale*ys[i]-.15*depth).toFloat())
    }
    val color=MaterialTheme.colorScheme.primary
    val secondary=MaterialTheme.colorScheme.outline
    val active=MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.fillMaxWidth().height(200.dp).pointerInput(points,x,y,z){
        detectTapGestures { tap ->
            points.indices.minByOrNull{(place(it,size.width.toFloat(),size.height.toFloat())-tap).getDistance()}
                ?.let{onPick(points[it])}
        }
    }){
        val origin=Offset(size.width*.1f,size.height*.9f)
        drawLine(secondary,origin,Offset(size.width*.9f,origin.y),2.dp.toPx())
        drawLine(secondary,origin,Offset(origin.x,size.height*.1f),2.dp.toPx())
        if(z!=0)drawLine(secondary,origin,Offset(size.width*.25f,size.height*.75f),2.dp.toPx())
        points.forEachIndexed{i,e->
            drawCircle(when { e==selected->active;e in front->color;else->secondary },if(e==selected)7.dp.toPx() else 4.dp.toPx(),
                place(i,size.width,size.height))
        }
    }
}

private fun applyCandidate(d:DesignInput,e:Evaluation,task:SelectionTask,material:String):DesignInput{
    val c=e.design
    val m=task.manufacturing
    val bolt=c.bolt
    val area=(bolt.thread.tensileArea*m.areaFactor).toString()
    val edge=maxOf(task.requirements.minEdge,m.envelopeDiameter/2,bolt.headAcrossFlats/kotlin.math.sqrt(3.0),(bolt.diameter+m.holeClearance)/2)
    fun mm(v:Double)=(v/d.lengthUnit.factor).toString()
    val worst=e.cases.maxBy{it.utilization}.name
    val load=task.cases.first{it.name==worst}.factored()
    val ref=load.reference
    val allow=BoltAllowablePreset.estimate(bolt.proof,task.requirements.minMargin)
    val joint=JointDraft(layers=List(m.layers){mapOf(LayerField.Thickness to mm(c.plateThickness),LayerField.Material to material)})
        .with(JointField.Total,mm(bolt.length.toDouble())).with(JointField.Thread,mm(bolt.length.toDouble()))
        .with(JointField.Grip,mm(c.plateThickness*m.layers)).with(JointField.Hole,mm(bolt.diameter+m.holeClearance))
        .with(JointField.Engage,mm(m.engagement)).with(JointField.BoltSource,bolt.source)
        .with(JointField.BoltMaterial,"钢 · "+bolt.grade).with(JointField.RequiredEdge,mm(edge))
    var next=d.copy(connection=Connection.Bearing,layout=Layout.Custom,
        custom=c.positions.map{CoordinateInput(mm(it.x),mm(it.y))},
        bolt=MetricBolts.sizes.indexOf(bolt.thread),grade=MetricBolts.grades.indexOf(bolt.grade),
        threaded=true,customArea=true,tensionAreaMode=TensionAreaMode.Custom,confirmSameSection=true,
        useReference=ref!=null,referenceFrame=ref?.frame?:ReferenceFrame.Centroid,joint=joint)
        .with(Field.Edge,mm(edge)).with(Field.Area,area).with(Field.TensionArea,area)
        .with(Field.Source,m.areaSource).with(Field.TensionSource,m.areaSource)
        .with(Field.Allowable,allow.shear.toString()).with(Field.AllowableTension,allow.tension.toString())
        .with(Field.AllowableEquivalent,allow.equivalent.toString())
    val vectors=listOf(load.force,load.moment,ref?.coordinates?:Vector3.Zero)
    listOf(forceFields,momentFields,referenceFields).zip(vectors).zip(listOf(d.forceUnit,d.momentUnit,d.lengthUnit)).forEach{(entry,unit)->
        entry.first.zip(listOf(entry.second.x,entry.second.y,entry.second.z)).forEach{(key,v)->next=next.with(key,(v/unit.factor).toString())}
    }
    return next
}

@Composable
private fun CandidateScene(selected:Evaluation,task:SelectionTask,draft:DesignInput){
    val c=selected.design
    val dimensions=BoltDimensions(c.bolt.diameter.toDouble(),c.bolt.thread.pitch)
    val spatial=remember(c,task,draft){
        val area=c.bolt.thread.tensileArea*task.manufacturing.areaFactor
        val worst=selected.cases.maxBy{it.utilization}
        SpatialBoltGroupCalculator.calculate(c.positions,task.cases.first{it.name==worst.name}.factored(),SectionProperties(area,area,true))
    }
    val mesh=remember(c,draft){
        val geo=geometry(draft)
        MeshBuilder.build(c.positions,Point(c.positions.map{it.x}.average(),c.positions.map{it.y}.average()),geo.edge,
            JointInputReader(draft).assembly(dimensions),c.bolt.headHeight,c.bolt.headAcrossFlats)
    }
    var camera by remember(mesh){mutableStateOf(Camera())}
    var bolt by remember(mesh){mutableIntStateOf(-1)}
    val style=SceneStyle(DrawMode.entries.first(),Finish.entries.first(),0.0,emptySet(),true,true,true,true,
        63,true,1.0,1.0,"N",1.0,"N·mm",true)
    SceneCanvas(mesh,camera,style,spatial.bolts.map{it.stress[StressKind.Equivalent]?.stress},
        setOf(selected.cases.maxBy{it.utilization}.critical),spatial.trace.transformation,bolt,Modifier.fillMaxWidth().height(220.dp),
        onSelect={i,_->bolt=i},onTransform={pan,zoom,multi->
            camera=if(multi)camera.copy(zoom=(camera.zoom*zoom).coerceIn(.4,6.0))
                else camera.copy(yaw=camera.yaw+pan.x*.009,pitch=(camera.pitch+pan.y*.009).coerceIn(-1.55,1.55))
        })
}

@Composable
private fun OptimizationExports(vm:OptimizationViewModel,result:SearchResult,selected:Evaluation){
    Panel {
        FileExport("候选方案 CSV","bolt-candidates.csv","text/csv"){stream->
            withContext(Dispatchers.IO){stream.write(csv(result.feasible).toByteArray())}
        }
        FileExport("Pareto 解集 CSV","bolt-pareto.csv","text/csv"){stream->
            withContext(Dispatchers.IO){stream.write(csv(result.front).toByteArray())}
        }
        FileExport("优化工程 JSON","bolt-optimization.json","application/json"){stream->
            withContext(Dispatchers.IO){
                val obj=JSONObject(vm.runConfig).put("versionName","1.6.0")
                    .put("verified",JSONArray(result.feasible.map(::evaluationJson)))
                stream.write(obj.toString(2).toByteArray())
            }
        }
        FileExport("优化报告 PDF","BoltGroupDesigner_V1.6.0-optimization.pdf","application/pdf"){stream->
            withContext(Dispatchers.IO) {
                writeReport(stream,"螺栓组优化报告",listOf(
                    ReportSection("任务、输入和算法参数",vm.runConfig),
                    ReportSection("模型及数据","工程库 "+EngineeringLibrary.version+"\n"+BoltAllowablePreset.source+
                        "\n等刚度线弹性刚板，按六分量平衡复核。名义应力模型未判定板承载、接触、摩擦、疲劳或标准符合性。"),
                    ReportSection("综合推荐方案",evaluationJson(result.feasible.first()).toString(2)),
                    ReportSection("所选方案工程校核",evaluationJson(selected).toString(2)),
                    ReportSection("运行摘要","V1.6.0 · 已评价 "+result.evaluations+" · 保留可行 "+result.feasible.size+" · Pareto "+result.front.size)
                ))
            }
        }
    }
}

private fun csv(entries:List<Evaluation>)=buildString{
    append("sku,standard,diameter_mm,length_mm,grade,count,pattern,plate_mm,")
    appendLine(Objective.entries.joinToString(","){it.name}+",critical_case,critical_bolt,peak_MPa")
    entries.forEach{e->
        val c=e.design
        val worst=e.cases.maxBy{it.utilization}
        appendLine(listOf(c.bolt.sku,c.bolt.standard,c.bolt.diameter,c.bolt.length,c.bolt.grade,c.positions.size,c.pattern.label,c.plateThickness)
            .plus(Objective.entries.map{e.metrics[it]}).plus(listOf(worst.name,worst.critical,worst.peakStress))
            .joinToString(","){value->"\""+value.toString().replace("\"","\"\"")+"\""})
    }
}
