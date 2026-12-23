package com.example.buckme

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

private const val HEADER = "date,name,category,amount"

private fun stamp() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { isLenient = false }

/** Quotes a field, and stops spreadsheet apps from running a name such as "=1+1" as a formula. */
private fun field(s: String): String {
    val safe = if (s.isNotEmpty() && s[0] in "=+-@'") "'$s" else s
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

fun toCsv(items: List<Expense>): String = buildString {
    append(HEADER).append('\n')
    items.forEach {
        append(stamp().format(it.time)).append(',')
        append(field(it.name)).append(',')
        append(it.category).append(',')
        append(it.cents / 100).append('.').append((it.cents % 100).toString().padStart(2, '0')).append('\n')
    }
}

/** Splits CSV text into rows of fields, honouring quotes. */
private fun rows(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endCell() { row.add(cell.toString()); cell.clear() }
    fun endRow() { endCell(); if (row.any { it.isNotBlank() }) rows.add(row); row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            c == '"' -> quoted = !quoted
            !quoted && c == ',' -> endCell()
            !quoted && c == '\n' -> endRow()
            !quoted && c == '\r' -> Unit
            else -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

/** Returns null when the file is not an expense CSV. Unreadable rows are left out. Ids are 0. */
fun parseCsv(text: String): List<Expense>? {
    val all = rows(text.removePrefix("\uFEFF"))
    if (all.firstOrNull()?.joinToString(",")?.trim()?.lowercase() != HEADER) return null
    return all.drop(1).mapNotNull { r ->
        if (r.size < 4) return@mapNotNull null
        val date = r[0].trim()
        val pos = ParsePosition(0)
        val time = stamp().parse(date, pos)?.time?.takeIf { pos.index == date.length } ?: return@mapNotNull null
        val name = (if (r[1].startsWith("'")) r[1].drop(1) else r[1]).trim().take(60)
        val cents = parseCents(r[3])
        if (name.isEmpty() || cents <= 0L || cents > MAX_AMOUNT * 100) return@mapNotNull null
        Expense(0L, name, cents, time, r[2].trim().takeIf { it in CATEGORIES } ?: "Other")
    }
}

/** The rows of [incoming] not already in [have]. Two identical purchases stay two. */
fun missingFrom(have: List<Expense>, incoming: List<Expense>): List<Expense> {
    fun key(e: Expense) = Triple(e.time / 1000, e.name.replace("~", " ").replace("\n", " "), e.cents)
    val left = have.groupingBy(::key).eachCount().toMutableMap()
    return incoming.filter {
        val n = left[key(it)] ?: 0
        if (n > 0) left[key(it)] = n - 1
        n == 0
    }
}
