package com.example.buckme

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BUDGET_STEPS = listOf(500, 1_000, 1_500, 2_000, 2_500, 3_000, 3_500)

@Composable
private fun WholeAmountDialog(title: String, note: String, initial: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it.filter(Char::isDigit).take(9) }, singleLine = true,
                    label = { Text("Amount ($CURRENCY)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text(note, color = Color.Gray, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton({ text.toIntOrNull()?.let { onSave(it); onDismiss() } }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun BalanceDialog(bank: Bank, onDismiss: () -> Unit) {
    WholeAmountDialog(
        "Your balance now",
        "Expenses you log from now on are taken out of this amount.",
        (bank.balanceCents / 100).toInt().coerceAtLeast(0), onDismiss,
    ) { bank.setBalance(it) }
}

/** This month's spending against the budget. Warns from 80%. Shows nothing when no budget is set. */
@Composable
fun BudgetBar(budget: Int, spentCents: Long) {
    if (budget <= 0) return
    val percent = spentCents / budget   // paise / rupees = percent
    val color = if (percent >= 100) Red else if (percent >= 80) Color(0xFFE08600) else Purple
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .background(if (percent >= 80) Warn else Lavender).padding(12.dp)) {
        Text("This month: ${money(spentCents)} of ${money(budget)} ($percent%)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        LinearProgressIndicator(progress = { (percent / 100f).coerceIn(0f, 1f) }, color = color, trackColor = Bg,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        if (percent >= 100) Text("You are over budget.", color = Red, fontSize = 12.sp)
        else if (percent >= 80) Text("You have used over 80% of your budget.", fontSize = 12.sp)
    }
}

@Composable
fun BudgetSetting(bank: Bank) {
    var custom by remember { mutableStateOf(false) }
    if (custom) WholeAmountDialog("Monthly budget", "You get a warning at 80%.", bank.budget, { custom = false }) {
        bank.edit { budget = it }
    }
    Text("Monthly budget", fontWeight = FontWeight.Medium)
    val isCustom = bank.budget > 0 && bank.budget !in BUDGET_STEPS
    ChipRow(
        listOf("Off" to 0) + BUDGET_STEPS.map { money(it) to it } +
            ((if (isCustom) money(bank.budget) else "Custom") to if (isCustom) bank.budget else -1),
        bank.budget,
    ) { v -> if (v < 0 || v > 0 && v !in BUDGET_STEPS) custom = true else bank.edit { budget = v } }
}

/** Saves the expense log to a CSV file the user picks, and reads one back. */
@Composable
fun BackupSetting(store: ExpenseStore, balanceSetAt: Long, say: (String) -> Unit) {
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        say(runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(toCsv(store.items).toByteArray()) }
            "Exported ${store.items.size} expenses"
        }.getOrElse { "Export failed: ${it.message}" })
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
            .onSuccess { store.restore(it, balanceSetAt); say(store.message ?: "") }
            .onFailure { say("Could not read the file: ${it.message}") }
    }
    Text("Backup", fontWeight = FontWeight.Medium)
    OutlineBtn("Export expenses (CSV)") { export.launch("buckme-expenses.csv") }
    // Some file apps label CSV files as plain text or generic data, so accept any type and check the content.
    OutlineBtn("Restore from CSV") { restore.launch(arrayOf("*/*")) }
}
