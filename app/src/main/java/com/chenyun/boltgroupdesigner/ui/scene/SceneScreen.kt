package com.chenyun.boltgroupdesigner.ui.scene

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.*
import com.chenyun.boltgroupdesigner.graphics.mesh.*
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.design.transformed
import kotlin.math.PI

@Composable
fun SceneScreen(vm: DesignViewModel, onDetails: () -> Unit) {
    val draft = vm.draft
    val geo = remember(draft.layout,draft.fields,draft.custom,draft.lengthUnit) { geometry(draft) }
    val dims = vm.boltDimensions()
    val assembly = remember(draft.joint,dims,draft.lengthUnit,draft.forceUnit,draft.momentUnit) {
        dims?.let { JointInputReader(draft).assembly(it) }
    }
    if (geo.points.isEmpty() || assembly == null) {
        Page { Heading("三维"); Panel { Text("请先完成有效的布置和螺栓尺寸输入。") } }
        return
    }
    val centroid = remember(geo.points) { BoltGroupGeometry.from(geo.points).centroid }
    var mesh by remember(geo.points,geo.edge,assembly) { mutableStateOf<AssemblyMesh?>(null) }
    LaunchedEffect(geo.points,geo.edge,assembly) {
        val rebuilt = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            MeshBuilder.build(geo.points,centroid,geo.edge,assembly)
        }
        mesh = rebuilt
    }
    val viewMesh = mesh
    if (viewMesh == null) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val result = vm.result
    val joint = vm.jointResult
    val spatial = remember(result,geo,draft.fields,draft.useReference,draft.referenceFrame,draft.forceUnit,draft.momentUnit,draft.lengthUnit) {
        result?.trace?.transformation ?: transformed(geo,spatialLoads(draft))
    }
    var yaw by rememberSaveable { mutableDoubleStateOf(ViewPreset.Iso.yaw) }
    var pitch by rememberSaveable { mutableDoubleStateOf(ViewPreset.Iso.pitch) }
    var zoom by rememberSaveable { mutableDoubleStateOf(1.0) }
    var px by rememberSaveable { mutableDoubleStateOf(0.0) }
    var py by rememberSaveable { mutableDoubleStateOf(0.0) }
    var focused by rememberSaveable { mutableIntStateOf(0) }
    var perspective by rememberSaveable { mutableStateOf(false) }
    var modeIndex by rememberSaveable { mutableIntStateOf(DrawMode.Solid.ordinal) }
    var finishIndex by rememberSaveable { mutableIntStateOf(0) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var axes by rememberSaveable { mutableStateOf(true) }
    var labels by rememberSaveable { mutableStateOf(true) }
    var minimal by rememberSaveable { mutableStateOf(false) }
    var exploded by rememberSaveable { mutableFloatStateOf(.42f) }
    var hiddenMask by rememberSaveable { mutableIntStateOf(0) }
    var loadMask by rememberSaveable { mutableIntStateOf(63) }
    var resultant by rememberSaveable { mutableStateOf(false) }
    var loadScale by rememberSaveable { mutableFloatStateOf(1f) }
    var centroidLoads by rememberSaveable { mutableStateOf(false) }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var showBolt by rememberSaveable { mutableStateOf(false) }
    var planar by rememberSaveable { mutableStateOf(false) }
    var preset by rememberSaveable { mutableIntStateOf(0) }
    val fullscreen = vm.sceneFullscreen
    val mode = DrawMode.entries[modeIndex]
    val explosion by animateFloatAsState(if (mode == DrawMode.Explosion) exploded else 0f,
        animationSpec=tween(180),label="爆炸视图")
    val values = remember(mode,result,joint,draft.connection,draft.joint.preloadEnabled,draft.joint.values) {
        mode.metric?.values(result,joint,draft).orEmpty()
    }
    val active = values.filterNotNull().filter(Double::isFinite)
    val critical = remember(result,joint,draft.connection,draft.joint.preloadEnabled,draft.joint.values) {
        val use = SceneMetric.Utilization.values(result,joint,draft)
        val peak = use.filterNotNull().maxOrNull()
        if (peak == null || peak == 0.0) emptySet()
        else use.mapIndexedNotNull { index,value ->
            if (value != null && (value >= 100 || kotlin.math.abs(value-peak) <= 1e-9*peak)) index+1 else null
        }.toSet()
    }
    fun fit() { zoom=1.0; px=0.0; py=0.0; focused=0 }
    fun selectView(index: Int) {
        preset=index
        val choice=ViewPreset.entries[index]
        yaw=choice.yaw
        pitch=choice.pitch
        fit()
    }
    fun pick(index: Int, focus: Boolean) {
        vm.selectedBolt=index
        if (focus) { focused=index; px=0.0; py=0.0; zoom=2.25 }
        else showBolt=true
    }
    val camera = Camera(yaw,pitch,zoom,px,py,perspective,viewMesh.bolts.getOrNull(focused-1) ?: Vector3.Zero)
    val style = SceneStyle(mode,Finish.entries[finishIndex],explosion*viewMesh.span*.32,
        Part.entries.filterIndexed { i,_ -> hiddenMask and (1 shl i) != 0 }.toSet(),grid,axes,labels,minimal||viewMesh.degraded,
        loadMask,resultant,loadScale.toDouble(),draft.forceUnit.factor,draft.forceUnit.label,
        draft.momentUnit.factor,draft.momentUnit.label,centroidLoads)
    val figure = rememberGraphicsLayer()
    BackHandler(fullscreen) { vm.sceneFullscreen=false }
    Column(Modifier.fillMaxSize().padding(horizontal = if (fullscreen) 6.dp else 12.dp, vertical=6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!fullscreen) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Heading("三维工作台",draft.name) }
            TextButton({ planar=!planar; if (planar) selectView(ViewPreset.Top.ordinal) else selectView(0) },
                Modifier.heightIn(min=48.dp)) { Text(if (planar) "切换三维" else "二维工程图") }
        }
        Box(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surface,MaterialTheme.shapes.large)) {
            val view = Modifier.fillMaxSize().recordForExport(figure).testTag(if (planar) "plan-view" else "solid-view")
            if (planar) {
                PlanDrawing(geo,centroid,spatial,critical,vm.selectedBolt,draft,camera,view,
                    onPick={ pick(it,false) },onZoom={ zoom=(zoom*it).coerceIn(.45,12.0) },
                    onPan={ px=(px+it.x*.0025).coerceIn(-2.0,2.0); py=(py+it.y*.0025).coerceIn(-2.0,2.0) })
            } else {
                SceneCanvas(viewMesh,camera,style,values,critical,spatial,vm.selectedBolt,view,::pick) { pan, scale,multi ->
                    if (multi) {
                        zoom=(zoom*scale).coerceIn(.45,12.0)
                        px=(px+pan.x*.0025).coerceIn(-2.0,2.0)
                        py=(py+pan.y*.0025).coerceIn(-2.0,2.0)
                    } else {
                        yaw=(yaw+pan.x*.009)%(2*PI)
                        pitch=(pitch+pan.y*.009).coerceIn(-PI/2,PI/2)
                    }
                }
                Surface(color=MaterialTheme.colorScheme.surface.copy(alpha=.91f),
                    shape=MaterialTheme.shapes.medium,modifier=Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    IconButton({ showOptions=true },
                        Modifier.size(62.dp).semantics { contentDescription = "方向立方体，打开标准视角" }) {
                        OrientationCube(camera,Modifier.size(58.dp))
                    }
                }
            }
        }
        if (!planar && mode.metric != null) {
            val metric = requireNotNull(mode.metric)
            if (active.isEmpty()) Text("当前工况没有可显示的${metric.label}数据。",style=MaterialTheme.typography.bodyMedium)
            else {
                Text("${metric.label} ${number(active.min())}–${number(active.max())} ${metric.unit} · 螺栓级解析映射",style=MaterialTheme.typography.bodyMedium)
                Box(Modifier.fillMaxWidth().height(4.dp).background(
                    Brush.horizontalGradient(listOf(Color(0xFF14A56B),Color(0xFFE8CA31),Color(0xFFFF860D),Color(0xFFE04447)))))
                if (metric in listOf(SceneMetric.Utilization,SceneMetric.Critical))
                    Text("绿 <50% · 黄 50–80% · 橙 80–100% · 红 ≥100%（显示分级）",style=MaterialTheme.typography.labelMedium)
                else if (metric == SceneMetric.Axial)
                    Text(if (draft.joint.preloadEnabled || draft.connection == com.chenyun.boltgroupdesigner.domain.model.Connection.Friction)
                        "同轴模型运行螺栓总力" else "外载轴向需求；蓝指压向需求，红指拉向需求",style=MaterialTheme.typography.labelMedium)
            }
        }
        if (!planar && mode == DrawMode.Explosion)
            Slider(exploded,{ exploded=it },modifier=Modifier.testTag("explosion-level"))
        if (!fullscreen) {
            Text(if (planar) "中心 C · 直接尺寸为布置包络示意" else
                "${if (viewMesh.degraded || minimal) "轻量 · " else ""}${mode.label} · ${viewMesh.omitted.firstOrNull().orEmpty()}",
                style=MaterialTheme.typography.labelMedium,maxLines=2)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton({ showOptions=true },Modifier.heightIn(min=48.dp)) { Text("工具") }
            TextButton({ if (planar) selectView(ViewPreset.Top.ordinal) else selectView(0) },
                Modifier.heightIn(min=48.dp)) { Text("复位") }
            TextButton(::fit,Modifier.heightIn(min=48.dp)) { Text("适配") }
            TextButton({ vm.sceneFullscreen=!fullscreen },Modifier.heightIn(min=48.dp)) { Text(if(fullscreen)"退出全屏" else "全屏") }
        }
    }
    if (showOptions) {
        AlertDialog(onDismissRequest={showOptions=false},title={Text("视图工具")},text={
            Column(Modifier.heightIn(max=442.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                if (!planar) {
                    Choice("显示模式",DrawMode.entries.map { it.label },modeIndex,{ modeIndex=it })
                    Choice("标准视角",ViewPreset.entries.map { it.label },preset,::selectView)
                    Choice("投影",listOf("正交","透视"),if(perspective)1 else 0,{ perspective=it==1 })
                    Choice("材质外观",Finish.entries.map { it.title },finishIndex,{finishIndex=it})
                    Toggle("显示网格",grid,{grid=it})
                    Toggle("坐标轴 / 原点",axes,{axes=it})
                    Toggle("编号与数值",labels,{labels=it})
                    Toggle("轻量轮廓",minimal,{minimal=it})
                    if (mode == DrawMode.Explosion || mode == DrawMode.Transparent) {
                        Part.entries.forEachIndexed { i,p -> Toggle(p.label,hiddenMask and (1 shl i) == 0,{ hiddenMask=hiddenMask xor (1 shl i) }) }
                        TextButton({ exploded=0f; hiddenMask=0; modeIndex=DrawMode.Solid.ordinal }) { Text("恢复完整装配") }
                    }
                    if (mode == DrawMode.Loads) {
                        Choice("载荷参考",listOf("输入作用点 / 原始力矩","组心 / 等效力矩"),if(centroidLoads)1 else 0,{ centroidLoads=it==1 })
                        listOf("Fx","Fy","Fz","Mx","My","Mz").forEachIndexed { i,key ->
                            Toggle(key,loadMask and (1 shl i) != 0,{ loadMask=loadMask xor (1 shl i) })
                        }
                        Toggle("合力矢量",resultant,{resultant=it})
                        Text("矢量比例 ${number(loadScale.toDouble())}×")
                        Slider(loadScale,{ loadScale=it },valueRange=.35f..2f)
                    }
                    Text(viewMesh.omitted.joinToString("；"),style=MaterialTheme.typography.labelMedium)
                } else Text("编号、中心距、边距及分度圆随视图缩放。蓝箭头为输入合力的平面投影。")
                val kind = if (planar) "layout" else "scene"
                PngExport(figure,"BoltGroupDesigner_V1.4.1-$kind.png",draft.name,
                    "M${assembly.dimensions.diameter} · ${geo.points.size} 栓 · ${draft.connection.label} · V1.4.1" +
                        (spatial?.input?.force?.let { f ->
                            "\nFx/Fy/Fz  ${number(f.x/draft.forceUnit.factor)} / ${number(f.y/draft.forceUnit.factor)} / ${number(f.z/draft.forceUnit.factor)} ${draft.forceUnit.label}"
                        } ?: ""),
                    if (planar) "二维工程图 · ${draft.lengthUnit.label}" else mode.label+" · "+(mode.metric?.unit ?: "")+
                        if (mode == DrawMode.Loads) " · ${draft.forceUnit.label} / ${draft.momentUnit.label}" else "")
            }
        },confirmButton={TextButton({showOptions=false}){Text("完成")}})
    }
    if (showBolt) {
        AlertDialog(onDismissRequest={showBolt=false},title={Text("螺栓 ${vm.selectedBolt}")},text={
            Column(Modifier.heightIn(max=410.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                geo.points.getOrNull(vm.selectedBolt-1)?.let { p ->
                    val unit=draft.lengthUnit
                    KeyValue("全局坐标 X / Y / Z","${number(p.x/unit.factor)} / ${number(p.y/unit.factor)} / 0 ${unit.label}")
                }
                KeyValue("规格 / 性能等级","M${number(assembly.dimensions.diameter)} · ${com.chenyun.boltgroupdesigner.data.standards.MetricBolts.grades[draft.grade]}")
                val bolt = result?.bolts?.getOrNull(vm.selectedBolt-1)?.takeIf { result.balanced }
                if (bolt == null) Text("当前项目尚无有效计算结果。")
                else {
                    KeyValue("外载轴向需求","${number(bolt.axial.total/draft.forceUnit.factor)} ${draft.forceUnit.label}")
                    if (draft.connection != com.chenyun.boltgroupdesigner.domain.model.Connection.Friction)
                        KeyValue("剪力 X / Y","${number(bolt.shear.resultant.x/draft.forceUnit.factor)} / ${number(bolt.shear.resultant.y/draft.forceUnit.factor)} ${draft.forceUnit.label}")
                    for (metric in SceneMetric.entries.filterNot { it in listOf(SceneMetric.Critical,SceneMetric.Axial) }) {
                        val value = metric.values(result,joint,draft).getOrNull(vm.selectedBolt-1)
                        val force = metric.unit == "N"
                        KeyValue(metric.label,value?.let { "${number(if(force) it/draft.forceUnit.factor else it)} ${if(force) draft.forceUnit.label else metric.unit}" } ?: "—")
                    }
                    KeyValue("实际运行螺栓轴向力",joint?.operatingContact?.let { "${number(it.bolt/draft.forceUnit.factor)} ${draft.forceUnit.label}" } ?: "当前模型未求出")
                    KeyValue("校核",joint?.status ?: result.status)
                }
            }
        },confirmButton={TextButton({showBolt=false; vm.sceneFullscreen=false; onDetails()}){Text("查看结果")}},
            dismissButton={TextButton({showBolt=false}){Text("关闭")}})
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.SpaceBetween) {
        Text(label,Modifier.weight(1f))
        Switch(checked,onChange)
    }
}
