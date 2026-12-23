package com.example.buckme

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

/** Change this to switch the currency symbol shown everywhere (for example "₹" or "€"). */
const val CURRENCY = "₹"

/** Largest single expense, in the main currency unit. */
const val MAX_AMOUNT = 10_000_000L

/** Formats an amount held in cents/paise, e.g. 123456 -> "$1,234.56". */
fun money(cents: Long): String {
    val shown = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(kotlin.math.abs(cents) / 100.0)
    return (if (cents < 0) "-" else "") + CURRENCY + shown
}

/** "12.5" -> 1250. Returns 0 for empty or unreadable text. */
fun parseCents(text: String): Long {
    val clean = text.trim().trimEnd('.')
    if (clean.isEmpty()) return 0L
    return try {
        BigDecimal(clean).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    } catch (e: NumberFormatException) {
        0L
    }
}

/** Keeps digits and at most one dot, with up to two decimals, as the user types. */
fun cleanAmountInput(raw: String): String {
    val sb = StringBuilder()
    var dot = -1
    for (ch in raw) {
        when {
            ch.isDigit() -> if (dot < 0 && sb.length < 9 || dot >= 0 && sb.length - dot <= 2) sb.append(ch)
            ch == '.' && dot < 0 -> { dot = sb.length; sb.append('.') }
        }
    }
    return sb.toString()
}

val CATEGORIES = listOf("Food", "Travel", "Bills", "Shopping", "Other")

data class Expense(val id: Long, val name: String, val cents: Long, val time: Long, val category: String = "Other")

enum class Range(val label: String) { Today("Today"), Month("This month"), All("All") }

/** Expense log: every expense is saved on the phone as soon as it is added. Separate from [Bank]. */
class ExpenseStore(private val prefs: SharedPreferences) {
    val items = mutableStateListOf<Expense>()
    var message by mutableStateOf<String?>(null)
    var undoable by mutableStateOf<Expense?>(null)
        private set
    var range by mutableIntStateOf(prefs.getInt("range", Range.Month.ordinal))
        private set

    var nextId = prefs.getLong("nextExpenseId", 1L)
        private set

    init {
        (prefs.getString("expenses", "") ?: "").split("\n").filter { it.isNotBlank() }.forEach {
            val p = it.split("~")
            if (p.size >= 4) {
                items.add(Expense(p[0].toLongOrNull() ?: 0L, p[1], p[2].toLongOrNull() ?: 0L, p[3].toLongOrNull() ?: 0L,
                    p.getOrNull(4)?.takeIf { it in CATEGORIES } ?: "Other"))
            }
        }
        items.sortByDescending { it.time }
    }

    private fun clean(s: String) = s.replace("~", " ").replace("\n", " ")

    private fun save() {
        prefs.edit()
            .putString("expenses", items.joinToString("\n") { "${it.id}~${clean(it.name)}~${it.cents}~${it.time}~${it.category}" })
            .putLong("nextExpenseId", nextId)
            .putInt("range", range)
            .apply()
    }

    fun setRange(r: Range) { range = r.ordinal; save() }

    private fun problem(label: String, cents: Long): String? = when {
        label.isEmpty() -> "Enter what the expense was for"
        cents <= 0L -> "Enter an amount above 0"
        cents > MAX_AMOUNT * 100 -> "That amount is too large"
        else -> null
    }

    /** Returns true when the expense was added. */
    fun add(name: String, amountText: String, category: String = "Other"): Boolean {
        val label = name.trim().take(60)
        val cents = parseCents(amountText)
        problem(label, cents)?.let { message = it; return false }
        items.add(0, Expense(nextId++, label, cents, System.currentTimeMillis(), category))
        undoable = null
        message = "Added ${money(cents)} for $label"
        save()
        return true
    }

    /** Changes an expense in place. The id is kept, so the balance stays right. */
    fun update(old: Expense, name: String, amountText: String, category: String, time: Long): Boolean {
        val label = name.trim().take(60)
        val cents = parseCents(amountText)
        problem(label, cents)?.let { message = it; return false }
        val i = items.indexOfFirst { it.id == old.id }
        if (i < 0) return false
        items[i] = old.copy(name = label, cents = cents, category = category, time = time)
        items.sortByDescending { it.time }
        undoable = null
        message = "Updated $label"
        save()
        return true
    }

    /**
     * Adds rows from a CSV backup, skipping ones already here. Rows dated after [balanceSetAt] get
     * a new id and so count against the balance; older ones get a negative id and do not.
     */
    fun restore(csv: String, balanceSetAt: Long) {
        val incoming = parseCsv(csv)
        if (incoming == null) { message = "That file is not a BuckMe expense CSV"; return }
        val fresh = missingFrom(items, incoming)
        var oldId = minOf(0L, items.minOfOrNull { it.id } ?: 0L)
        fresh.forEach {
            val id = if (balanceSetAt > 0 && it.time >= balanceSetAt) nextId++ else --oldId
            items.add(it.copy(id = id))
        }
        items.sortByDescending { it.time }
        undoable = null
        message = "Restored ${fresh.size} of ${incoming.size} expenses"
        save()
    }

    fun delete(e: Expense) {
        items.remove(e)
        undoable = e
        message = "Deleted ${e.name}"
        save()
    }

    fun undoDelete() {
        undoable?.let {
            items.add(it)
            items.sortByDescending { x -> x.time }
            message = "Restored ${it.name}"
            save()
        }
        undoable = null
    }

    fun dismissMessage() { message = null; undoable = null }

    fun clearAll() {
        items.clear()
        undoable = null
        message = "All expenses deleted"
        save()
    }

    // ---------- totals ----------
    fun spentSinceId(id: Long): Long = items.filter { it.id >= id }.sumOf { it.cents }

    fun byCategory(r: Range): List<Pair<String, Long>> = inRange(r).groupBy { it.category }
        .map { (c, list) -> c to list.sumOf { it.cents } }.sortedByDescending { it.second }

    /** Totals for the last [count] calendar months, oldest first, labelled "Jan", "Feb", ... */
    fun lastMonths(count: Int): List<Pair<String, Long>> = (count - 1 downTo 0).map { back ->
        val start = Calendar.getInstance().apply { timeInMillis = startOfMonth(); add(Calendar.MONTH, -back) }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        val label = start.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: ""
        label to items.filter { it.time >= start.timeInMillis && it.time < end.timeInMillis }.sumOf { it.cents }
    }

    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun startOfMonth(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun since(r: Range): Long = when (r) {
        Range.Today -> startOfDay()
        Range.Month -> startOfMonth()
        Range.All -> 0L
    }

    fun inRange(r: Range): List<Expense> = items.filter { it.time >= since(r) }
    fun total(r: Range): Long = inRange(r).sumOf { it.cents }
}
