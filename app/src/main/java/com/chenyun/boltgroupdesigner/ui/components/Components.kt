package com.chenyun.boltgroupdesigner.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.chenyun.boltgroupdesigner.ui.theme.DesignTokens
import kotlin.math.abs

val LocalPrecision = staticCompositionLocalOf { 3 }

fun format(value: Double, precision: Int = 3): String = when {
    value == 0.0 -> "0"
    abs(value) < Math.pow(10.0, -precision.toDouble()) || abs(value) >= 1e7 ->
        String.format(Locale.ROOT, "%.${(precision + 1).coerceAtLeast(2)}g", value)
    precision == 0 -> String.format(Locale.ROOT, "%.0f", value)
    else -> String.format(Locale.ROOT, "%.${precision}f", value).trimEnd('0').trimEnd('.')
}

@Composable
fun number(value: Double) = format(value, LocalPrecision.current)

@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = DesignTokens.pageGutter, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(DesignTokens.spacing), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun Heading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.secondary)
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Input(label: String, value: String, onChange: (String) -> Unit, error: String? = null,
          modifier: Modifier = Modifier, numeric: Boolean = true, signed: Boolean = false,
          resetValue: String? = null) {
    var focused by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = { if (it.length <= 128) onChange(it) },
        label = { Text(label) }, modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
        isError = error != null,
        trailingIcon = if (signed) {
            {
                TextButton(
                    onClick = { onChange(if (value.startsWith("-")) value.drop(1) else "-" + value.trimStart('+')) },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) { Text("±", style = MaterialTheme.typography.titleMedium) }
            }
        } else null,
        supportingText = if (error != null || numeric && (focused || options) && value.isNotEmpty()) {
            {
                if (error != null) Text(error)
                else Box {
                    TextButton({ options=true },Modifier.heightIn(min=48.dp)) { Text("数值操作") }
                    DropdownMenu(options,{ options=false }) {
                        DropdownMenuItem(text={Text("清空数值")},onClick={options=false;onChange("")})
                        if (resetValue != null) DropdownMenuItem(text={Text("恢复默认值")},onClick={
                            options=false
                            onChange(resetValue)
                        })
                    }
                }
            }
        } else null,
    )
}

@Composable
fun Choice(label: String, options: List<String>, index: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text("$label · ${options[index]}", Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, item ->
                DropdownMenuItem(text = { Text(item, style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onSelect(i) })
            }
        }
    }
}

@Composable
fun KeyValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
