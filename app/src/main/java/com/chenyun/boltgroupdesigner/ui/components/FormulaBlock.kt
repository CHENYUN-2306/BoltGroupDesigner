package com.chenyun.boltgroupdesigner.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Formula rows carry no body copy. Fraction metadata is explicit rather than inferred from prose. */
data class Equation(val text: String, val numerator: String? = null, val denominator: String? = null,
    val suffix: String = "") {
    fun plainText() = if (numerator != null && denominator != null) "$text$numerator/$denominator$suffix" else text
}

fun equation(text: String) = Equation(text)
fun fraction(prefix: String, numerator: String, denominator: String, suffix: String = "") =
    Equation(prefix,numerator,denominator,suffix)

@Composable
fun FormulaBlock(vararg formulas: Equation, modifier: Modifier = Modifier) {
    if (formulas.isEmpty()) return
    val style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif,
        fontSize = 18.sp, lineHeight = 27.sp, textAlign = TextAlign.Center)
    Surface(modifier.fillMaxWidth().testTag("formula-block"),shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .60f)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp,vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            for (formula in formulas) {
                val numerator = formula.numerator
                val denominator = formula.denominator
                if (numerator == null || denominator == null) {
                    Text(formula.text,style = style,modifier = Modifier.fillMaxWidth())
                } else {
                    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center) {
                        Text(formula.text,style = style,modifier = Modifier.widthIn(max = 100.dp))
                        Column(Modifier.width(IntrinsicSize.Max).widthIn(max = 176.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(numerator,style = style,modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp))
                            HorizontalDivider()
                            Text(denominator,style = style,modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp))
                        }
                        if (formula.suffix.isNotBlank())
                            Text(formula.suffix,style = style,modifier = Modifier.widthIn(max = 82.dp))
                    }
                }
            }
        }
    }
}
