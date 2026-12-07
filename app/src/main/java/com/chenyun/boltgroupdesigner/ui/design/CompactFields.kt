package com.chenyun.boltgroupdesigner.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.ui.components.Panel

@Composable
internal fun CompactChoice(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(10.dp))
        .clickable(role=Role.Button,onClick=onClick),color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.68f)) {
        Row(Modifier.padding(horizontal=9.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(value,style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Text("▾",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun Picker(label: String, options: List<String>, index: Int, modifier: Modifier = Modifier,
                    onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        CompactChoice(label,options.getOrElse(index) { "请选择" }) { open=true }
        DropdownMenu(open,{open=false},modifier=Modifier.heightIn(max=380.dp)) {
            options.forEachIndexed { i, value ->
                DropdownMenuItem(text={Text(value)},onClick={open=false;onSelect(i)})
            }
        }
    }
}

@Composable
internal fun CompactNumber(label: String,value: String,onChange: (String) -> Unit,modifier: Modifier = Modifier,
    tag: String = "", error: String? = null, signed: Boolean = false, active: Boolean = false,
    onFocus: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Surface(shape=RoundedCornerShape(10.dp),color=if (active) colors.secondaryContainer else colors.surfaceVariant,
            border=if(error != null) androidx.compose.foundation.BorderStroke(1.dp,colors.error) else null) {
            Row(Modifier.heightIn(min=48.dp).padding(start=10.dp,end=if(signed) 0.dp else 10.dp),
                verticalAlignment=Alignment.CenterVertically) {
                BasicTextField(value,onValueChange={ if(it.length<=128)onChange(it) },
                    modifier=Modifier.weight(1f).then(if(tag.isBlank()) Modifier else Modifier.testTag(tag))
                        .semantics { contentDescription=label }.onFocusChanged { if(it.isFocused)onFocus() },
                    textStyle=MaterialTheme.typography.bodyLarge.copy(color=colors.onSurface),singleLine=true,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                    cursorBrush=SolidColor(colors.primary),decorationBox={ inner ->
                        Column(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(vertical=2.dp),
                            verticalArrangement=Arrangement.Center) {
                            Text(label,style=MaterialTheme.typography.labelMedium,
                                color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Box { if (value.isEmpty()) Text("—",color=colors.onSurfaceVariant); inner() }
                        }
                    })
                if (signed) IconButton({ onFocus();onChange(if(value.startsWith("-")) value.drop(1) else "-"+value.trimStart('+')) },
                    modifier=Modifier.size(48.dp)) { Text("±",color=colors.primary) }
            }
        }
        error?.let { Text(it,color=colors.error,style=MaterialTheme.typography.labelMedium) }
    }
}

@Composable
internal fun CompactTabs(labels: List<String>,selected: Int,onSelect: (Int)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i,label ->
            Surface(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(10.dp))
                .clickable(role=Role.Tab,onClick={onSelect(i)}), color=if (i==selected)
                    MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                Box(Modifier.padding(4.dp),contentAlignment=Alignment.Center) {
                    Text(label,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun ParameterDialog(title: String, close: () -> Unit, content: @Composable ColumnScope.()->Unit) {
    AlertDialog(onDismissRequest=close,title={Text(title)},text={
        Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
    },confirmButton={TextButton(close,Modifier.heightIn(min=48.dp)){Text("完成")}})
}
