package com.chenyun.boltgroupdesigner.ui.reference

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.catalog.LibraryStore
import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Composable
internal fun EngineeringLibraryScreen(back:()->Unit) {
    val context=LocalContext.current
    val store=remember(context.applicationContext){LibraryStore(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var records by remember{mutableStateOf(emptyList<Pair<CatalogEntry,Boolean>>())}
    var query by rememberSaveable{mutableStateOf("")}
    var category by rememberSaveable{mutableIntStateOf(0)}
    var onlyFavorites by rememberSaveable{mutableStateOf(false)}
    var view by rememberSaveable{mutableIntStateOf(0)}
    var compare by remember{mutableStateOf(setOf<String>())}
    var custom by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    fun mutate(success:String="", action:()->Unit) {
        scope.launch {
            runCatching{withContext(Dispatchers.IO){action();store.items()}}
                .onSuccess{records=it;message=success}.onFailure{message="操作失败。请检查数据格式。"}
        }
    }
    LaunchedEffect(store){
        runCatching { withContext(Dispatchers.IO){store.items()} }.onSuccess{records=it}.onFailure{message="数据库无法读取"}
    }
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)mutate("已导入自定义记录"){
            val bytes=context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer=ByteArray(4096)
                val out=java.io.ByteArrayOutputStream()
                while(true){
                    val n=input.read(buffer)
                    if(n<0)break
                    require(out.size()+n<=256_000)
                    out.write(buffer,0,n)
                }
                out.toByteArray()
            } ?: error("文件不可读")
            val data=JSONArray(String(bytes,Charsets.UTF_8))
            require(data.length()<=300)
            store.custom(List(data.length()){i->
                val o=data.getJSONObject(i)
                CatalogEntry(o.getString("id"),CatalogKind.Custom,o.getString("name").take(120),
                    grade=o.optString("grade").take(80),standard=o.optString("standard").take(80),
                    detail=o.getString("detail").take(4000),source=o.getString("source").take(500))
            })
        }
    }
    val visible=records.filter{(e,f)->
        (view!=1||e.id in compare)&&(view==1||category==0||e.kind.ordinal==category-1)&&
            (view==1||!onlyFavorites||f)&&(view==1||query.trim().split(Regex("\\s+")).all{q->
                listOf(e.name,e.id,e.grade,e.standard,e.detail).any{it.contains(q,true)}
            })
    }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            TextButton(back,Modifier.heightIn(min=48.dp)){Text("返回")}
            Heading("工程数据库")
        }
        Choice("视图",listOf("检索与收藏","对比","自定义管理"),view,{view=it})
        if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodyMedium)
        when(view){
            0->{
                Choice("分类",listOf("全部")+CatalogKind.entries.map{it.label},category,{category=it})
                Input("搜索编号、规格、等级或材料",query,{query=it},numeric=false)
                TextButton({onlyFavorites=!onlyFavorites},Modifier.heightIn(min=48.dp)){
                    Text(if(onlyFavorites)"仅收藏 · 点击查看全部" else "查看收藏")
                }
            }
            2->{
                OutlinedButton({custom=true},Modifier.heightIn(min=48.dp)){Text("新增自定义数据")}
                OutlinedButton({import.launch(arrayOf("application/json","text/plain"))},Modifier.heightIn(min=48.dp)){Text("导入自定义 JSON")}
                FileExport("导出自定义 JSON","bolt-user-catalog.json","application/json"){out->
                    val values=records.map{it.first}.filter{it.kind==CatalogKind.Custom}
                    withContext(Dispatchers.IO){
                        out.write(JSONArray(values.map{e->JSONObject().put("id",e.id).put("name",e.name)
                            .put("grade",e.grade).put("standard",e.standard).put("detail",e.detail).put("source",e.source)}).toString(2).toByteArray())
                    }
                }
                OutlinedButton({mutate("内置数据库已恢复"){store.restoreBuiltins()}},Modifier.heightIn(min=48.dp)){Text("恢复内置数据库")}
            }
        }
        if(view==1&&compare.size<2)Text("在检索页加入 2–5 条记录用于对比。")
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(if(view==2)records.filter{it.first.kind==CatalogKind.Custom} else visible,key={it.first.id}){(e,f)->
                Panel {
                    Text(e.name,style=MaterialTheme.typography.titleMedium)
                    Text(e.status+" · "+e.revisionStatus)
                    if(e.standard.isNotBlank())KeyValue("标准",e.standard)
                    if(e.year!=null)KeyValue("发布年份",e.year.toString())
                    Text(e.detail)
                    KeyValue("来源",e.source)
                    e.verifiedOn?.let{KeyValue("核验日期",it)}
                    Row{
                        TextButton({mutate{store.setFavorite(e.id,!f)}},Modifier.heightIn(min=48.dp)){Text(if(f)"取消收藏" else "收藏")}
                        TextButton({
                            compare=if(e.id in compare)compare-e.id else if(compare.size<5)compare+e.id else compare
                        },Modifier.heightIn(min=48.dp)){Text(if(e.id in compare)"移出对比" else "加入对比")}
                    }
                }
            }
        }
    }
    if(custom){
        var name by remember{mutableStateOf("")}
        var detail by remember{mutableStateOf("")}
        var source by remember{mutableStateOf("")}
        AlertDialog(onDismissRequest={custom=false},title={Text("自定义工程数据")},text={Column{
            Input("名称",name,{name=it},numeric=false)
            Input("内容",detail,{detail=it},numeric=false)
            Input("数据来源",source,{source=it},numeric=false)
        }},confirmButton={TextButton({
            val record=CatalogEntry("user:"+UUID.randomUUID(),CatalogKind.Custom,name.trim(),detail=detail.trim(),source=source.trim())
            custom=false
            mutate("自定义记录已保存"){store.custom(listOf(record))}
        },enabled=name.isNotBlank()&&detail.isNotBlank()&&source.isNotBlank()){Text("保存")}},
            dismissButton={TextButton({custom=false}){Text("取消")}})
    }
}
