package com.sanobld.suite.calculator.bill

import com.sanobld.suite.calculator.ui.JournalType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.rememberNumberStyle
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController

private val TIPS = listOf(0, 5, 10, 15, 20)
private const val MAX_PEOPLE = 50

@Composable
fun BillPage(nav: NavController) = JournalType { BillPageScreen(nav) }

/** The bill of a meal: a tip, and what each person pays. The tip, the number of people and the rounding are kept. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BillPageScreen(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val style = rememberNumberStyle()
    var typed by rememberSaveable { mutableStateOf("") }
    val tip by settings.collectAsState(CalculatorPrefs.billTip)
    val people by settings.collectAsState(CalculatorPrefs.billPeople)
    val roundUp by settings.collectAsState(CalculatorPrefs.billRound)
    val result = split(cents(typed) ?: 0, tip, people, roundUp)
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    PageScaffold(tx("calculator_bill"), onBack = { nav.pop() }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    typed, { new -> if (new.isEmpty() || cents(new) != null) typed = new }, Modifier.fillMaxWidth(),
                    label = { Text(tx("calculator_bill_amount")) }, singleLine = true, textStyle = type.headlineMedium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(20.dp),
                )
                Text(tx("calculator_bill_tip"), style = type.titleSmall, color = scheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in TIPS) M3Chip("$t %", tip == t, { settings.put(CalculatorPrefs.billTip, t) })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("calculator_bill_people"), Modifier.weight(1f), style = type.titleMedium)
                    FilledTonalIconButton({ settings.put(CalculatorPrefs.billPeople, people - 1) }, enabled = people > 1) { Icon(Icons.Rounded.Remove, tx("calculator_bill_fewer")) }
                    Text(people.toString(), Modifier.widthIn(min = 48.dp), style = type.titleLarge, textAlign = TextAlign.Center)
                    FilledTonalIconButton({ settings.put(CalculatorPrefs.billPeople, people + 1) }, enabled = people < MAX_PEOPLE) { Icon(Icons.Rounded.Add, tx("calculator_bill_more")) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("calculator_bill_round"), Modifier.weight(1f), style = type.bodyLarge)
                    Switch(roundUp, { settings.put(CalculatorPrefs.billRound, it) })
                }
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tx("calculator_bill_each"), style = type.titleSmall, color = scheme.onSurfaceVariant)
                        // A big amount shrinks to stay whole on a narrow screen
                        BasicText(
                            money(result.each, style), style = type.displayMedium.copy(color = scheme.primary), maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = type.displayMedium.fontSize),
                        )
                        Line("calculator_bill_tip", money(result.tip, style))
                        Line("calculator_bill_total", money(result.total, style))
                        if (result.extra > 0) Line("calculator_bill_extra", money(result.extra, style))
                        val summary = tx(
                            "calculator_bill_summary",
                            mapOf("total" to money(result.total, style), "n" to people.toString(), "each" to money(result.each, style)),
                        )
                        M3Chip(tx("calculator_copy"), false, { M3Overlay.copy(summary, tx("calculator_copied")) }, icon = Icons.Rounded.ContentCopy)
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(tx(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
