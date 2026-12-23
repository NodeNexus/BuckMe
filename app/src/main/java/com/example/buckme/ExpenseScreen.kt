package com.example.buckme

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ExpensesScreen(store: ExpenseStore, budget: Int, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }
    var confirmClear by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    val nameFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val range = Range.entries[store.range.coerceIn(0, Range.entries.size - 1)]
    val visible = store.inRange(range)

    fun submit() {
        if (store.add(name, amount, category)) {
            name = ""; amount = ""
            nameFocus.requestFocus()
        }
    }

    editing?.let { e -> EditDialog(store, e) { editing = null } }

    Page {
        TopBar("Expense Log", onBack)
        store.message?.let { msg ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Purple).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(msg, Modifier.weight(1f).clickable { store.dismissMessage() },
                    color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (store.undoable != null) {
                    Text("UNDO", Modifier.clickable { store.undoDelete() }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hero).padding(16.dp)) {
            Text("Spent ${range.label.lowercase()}", color = Color.Gray, fontSize = 13.sp)
            Text(money(store.total(range)), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Text("${visible.size} expense${if (visible.size == 1) "" else "s"}", color = Color.Gray, fontSize = 12.sp)
        }
        BudgetBar(budget, store.total(Range.Month))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Lavender).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add an expense", fontWeight = FontWeight.Bold, color = Purple)
            OutlinedTextField(name, { name = it.take(60) }, label = { Text("What was it for?") },
                singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
            OutlinedTextField(amount, { amount = cleanAmountInput(it) }, label = { Text("Amount ($CURRENCY)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit(); focus.clearFocus() }))
            CategoryChips(category) { category = it }
            PrimaryBtn("Add expense") { submit() }
        }

        ChipRow(Range.entries.map { it.label to it.ordinal }, range.ordinal) { store.setRange(Range.entries[it]) }

        val categories = store.byCategory(range)
        if (categories.isNotEmpty()) {
            Text("By category", fontWeight = FontWeight.Bold)
            Bars(categories)
        }
        if (store.items.isNotEmpty()) {
            Text("Last 6 months", fontWeight = FontWeight.Bold)
            Bars(store.lastMonths(6))
        }

        if (visible.isEmpty()) {
            Text(if (store.items.isEmpty()) "No expenses yet. Add your first one above." else "No expenses in this period.",
                color = Color.Gray, fontSize = 13.sp)
        } else {
            Text("Tap an expense to edit it", color = Color.Gray, fontSize = 12.sp)
        }
        visible.forEach { e -> key(e.id) { ExpenseRow(e, onEdit = { editing = e }) { store.delete(e) } } }

        if (store.items.isNotEmpty()) {
            if (confirmClear) {
                Text("Delete all ${store.items.size} expenses? This can't be undone.", color = Red, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ store.clearAll(); confirmClear = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Delete all") }
                    OutlinedButton({ confirmClear = false }) { Text("Cancel", color = Purple) }
                }
            } else {
                OutlineBtn("Delete all expenses") { confirmClear = true }
            }
        }
    }
}

@Composable
private fun CategoryChips(selected: String, onSelect: (String) -> Unit) {
    ChipRow(CATEGORIES.mapIndexed { i, c -> c to i }, CATEGORIES.indexOf(selected)) { onSelect(CATEGORIES[it]) }
}

/** Horizontal bars, longest = the largest value. */
@Composable
private fun Bars(values: List<Pair<String, Long>>) {
    val max = maxOf(1L, values.maxOf { it.second })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { (label, cents) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.width(72.dp), fontSize = 13.sp)
                Box(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(cents / max.toFloat()).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Purple))
                }
                Text(money(cents), Modifier.padding(start = 8.dp), fontSize = 13.sp)
            }
        }
    }
}

private val expenseTimeFmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)
private val dayFmt = SimpleDateFormat("d MMM yyyy", Locale.US)

@Composable
private fun ExpenseRow(e: Expense, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).clickable(onClick = onEdit)
        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${e.category} • ${expenseTimeFmt.format(Date(e.time))}", fontSize = 11.sp, color = Color.Gray)
        }
        Text(money(e.cents), color = Ink, fontWeight = FontWeight.SemiBold)
        TextButton(onDelete, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("✕", color = Red) }
    }
}

@Composable
private fun EditDialog(store: ExpenseStore, e: Expense, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(e.name) }
    var amount by remember { mutableStateOf("${e.cents / 100}.${(e.cents % 100).toString().padStart(2, '0')}") }
    var category by remember { mutableStateOf(e.category) }
    var time by remember { mutableLongStateOf(e.time) }

    fun pickDate() {
        val c = Calendar.getInstance().apply { timeInMillis = time }
        DatePickerDialog(context, { _, y, m, d -> c.set(y, m, d); time = c.timeInMillis },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("What was it for?") }, singleLine = true)
                OutlinedTextField(amount, { amount = cleanAmountInput(it) }, label = { Text("Amount ($CURRENCY)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                CategoryChips(category) { category = it }
                OutlinedButton({ pickDate() }) { Text("Date: ${dayFmt.format(Date(time))}", color = Purple) }
                store.message?.takeIf { it.startsWith("Enter") || it.startsWith("That amount") }
                    ?.let { Text(it, color = Red, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton({ if (store.update(e, name, amount, category, time)) onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
