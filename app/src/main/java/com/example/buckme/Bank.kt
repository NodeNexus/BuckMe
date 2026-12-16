package com.example.buckme

import android.content.SharedPreferences
import androidx.compose.runtime.*
import java.text.NumberFormat
import java.util.Locale

fun money(v: Int): String =
    (if (v < 0) "-\$" else "\$") + NumberFormat.getInstance(Locale.US).format(kotlin.math.abs(v))

// ---------- Game rules (edit freely) ----------
const val POCKET_CAP = 20_000
const val AUTOPAY_OVER = 1_000
const val MAINTENANCE_FEE = 50
const val GOAL = 2_000_000
const val FINAL_CHAPTER = 6

val CONTACTS = listOf("Alex", "Sam", "Riley", "Jordan", "Casey")
val SPEND_KINDS = setOf("Shop", "Ride", "Garage", "Livery", "Transfer", "Fee")

data class Tier(val name: String, val need: Int, val cap: Int, val perk: String)
data class Tx(val kind: String, val text: String, val amount: Int, val time: Long)
data class Req(val id: Int, val from: String, val amount: Int, val note: String)

val TIERS = listOf(
    Tier("Starter", 0, 15_000, "No perks yet"),
    Tier("Buckin' Broke", 5_000, 15_000, "\$2,000 interest bonus (one time)"),
    Tier("BuckDry", 10_000, 100_000, "20% off RydeMe rides"),
    Tier("BuckMe Gold", 100_000, 500_000, "20% off garage purchases"),
    Tier("BuckMe Premium", 500_000, 2_000_000, "10% off vehicle liveries"),
    Tier("Rich as Buck", 1_000_000, 2_000_000, "Advances Save for the Future"),
    Tier("Offshore Investment", 2_000_000, 2_000_000, "Completes Save for the Future")
)

class Bank(private val prefs: SharedPreferences) {
    var checking by mutableIntStateOf(prefs.getInt("checking", 2193))
    var pending by mutableIntStateOf(prefs.getInt("pending", 0))
    var savings by mutableIntStateOf(prefs.getInt("savings", 0))
    var jason by mutableIntStateOf(prefs.getInt("jason", 1500))
    var lucia by mutableIntStateOf(prefs.getInt("lucia", 800))
    var isLucia by mutableStateOf(prefs.getBoolean("isLucia", false))
    var chapter by mutableIntStateOf(prefs.getInt("chapter", 1))
    var frozen by mutableStateOf(prefs.getBoolean("frozen", false))
    var roundUp by mutableStateOf(prefs.getBoolean("roundUp", false))
    var autoSavePct by mutableIntStateOf(prefs.getInt("autoSavePct", 0))
    var dailyLimit by mutableIntStateOf(prefs.getInt("dailyLimit", 0))
    var pin by mutableStateOf(prefs.getString("pin", "") ?: "")
    var themeMode by mutableIntStateOf(prefs.getInt("themeMode", THEME_SYSTEM))
    var upiId by mutableStateOf(prefs.getString("upiId", "") ?: "")
    var upiName by mutableStateOf(prefs.getString("upiName", "") ?: "")
    var message by mutableStateOf<String?>(null)

    private var bonusPaid = prefs.getBoolean("bonusPaid", false)
    private var spentToday = prefs.getInt("spentToday", 0)
    private var spentDay = prefs.getLong("spentDay", 0L)
    private var nextId = prefs.getInt("nextId", 1)

    val tx = mutableStateListOf<Tx>()
    val alerts = mutableStateListOf<String>()
    val requests = mutableStateListOf<Req>()

    init {
        (prefs.getString("tx", "") ?: "").split("\n").filter { it.isNotBlank() }.forEach {
            val p = it.split("~")
            if (p.size >= 4) tx.add(Tx(p[0], p[1], p[2].toIntOrNull() ?: 0, p[3].toLongOrNull() ?: 0L))
        }
        (prefs.getString("alerts", "") ?: "").split("\n").filter { it.isNotBlank() }.forEach { alerts.add(it) }
        (prefs.getString("reqs", "") ?: "").split("\n").filter { it.isNotBlank() }.forEach {
            val p = it.split("~")
            if (p.size >= 4) requests.add(Req(p[0].toIntOrNull() ?: 0, p[1], p[2].toIntOrNull() ?: 0, p[3]))
        }
    }

    var pocket: Int
        get() = if (isLucia) lucia else jason
        set(v) { if (isLucia) lucia = v else jason = v }

    val tier: Tier get() = TIERS.last { savings >= it.need }
    val cap: Int get() = tier.cap
    val nearCap: Boolean get() = checking >= cap * 0.9

    fun discount(kind: String): Int = when (kind) {
        "Ride" -> if (savings >= 10_000) 20 else 0
        "Garage" -> if (savings >= 100_000) 20 else 0
        "Livery" -> if (savings >= 500_000 || chapter >= 4) 10 else 0
        else -> 0
    }

    fun insights(): Map<String, Int> =
        tx.filter { it.amount < 0 && it.kind in SPEND_KINDS }
            .groupBy { it.kind }.mapValues { e -> e.value.sumOf { -it.amount } }

    // ---------- persistence ----------
    private fun clean(s: String) = s.replace("~", " ").replace("\n", " ")

    private fun save() {
        prefs.edit()
            .putInt("checking", checking).putInt("pending", pending).putInt("savings", savings)
            .putInt("jason", jason).putInt("lucia", lucia).putBoolean("isLucia", isLucia)
            .putInt("chapter", chapter).putBoolean("frozen", frozen).putBoolean("roundUp", roundUp)
            .putInt("autoSavePct", autoSavePct).putInt("dailyLimit", dailyLimit).putString("pin", pin).putInt("themeMode", themeMode)
            .putString("upiId", upiId).putString("upiName", upiName)
            .putBoolean("bonusPaid", bonusPaid).putInt("spentToday", spentToday)
            .putLong("spentDay", spentDay).putInt("nextId", nextId)
            .putString("tx", tx.take(100).joinToString("\n") { "${it.kind}~${clean(it.text)}~${it.amount}~${it.time}" })
            .putString("alerts", alerts.take(30).joinToString("\n") { clean(it) })
            .putString("reqs", requests.joinToString("\n") { "${it.id}~${clean(it.from)}~${it.amount}~${clean(it.note)}" })
            .apply()
    }

    /** Use for simple settings changes: bank.edit { frozen = true } */
    fun edit(block: Bank.() -> Unit) { block(); save() }

    // ---------- helpers ----------
    private fun fail(m: String) { message = m }

    private fun addTx(kind: String, text: String, amount: Int) {
        tx.add(0, Tx(kind, text, amount, System.currentTimeMillis()))
        message = text
        save()
    }

    private fun alert(m: String) {
        alerts.add(0, m)
        if (alerts.size > 30) alerts.removeAt(alerts.size - 1)
        message = m
        save()
    }

    private fun rollDay() {
        val d = System.currentTimeMillis() / 86_400_000L
        if (d != spentDay) { spentDay = d; spentToday = 0 }
    }

    private fun addSavings(a: Int) {
        val before = tier
        savings += a
        if (tier != before) alert("Upgraded to ${tier.name}! Checking cap is now ${money(cap)}")
        if (!bonusPaid && savings >= 5_000) {
            bonusPaid = true
            receive(2_000, "Interest bonus", auto = false)
        }
    }

    private fun clearPending() {
        val move = minOf(pending, (cap - checking).coerceAtLeast(0))
        if (move > 0) {
            checking += move; pending -= move
            addTx("Info", "${money(move)} pending payment cleared", 0)
        }
    }

    // ---------- money in ----------
    fun receive(a: Int, label: String = "Payment received", auto: Boolean = true) {
        var incoming = a
        if (auto && autoSavePct > 0) {
            val s = a * autoSavePct / 100
            if (s > 0) {
                incoming = a - s
                addSavings(s)
                addTx("Savings", "Auto-saved $autoSavePct% of $label", -s)
            }
        }
        val add = minOf((cap - checking).coerceAtLeast(0), incoming)
        checking += add
        pending += incoming - add
        addTx("Income", label, a)
        if (incoming > add) alert("${money(incoming - add)} is pending. Free up Checking space to receive it.")
        else if (nearCap) alert("You're near your Checking cap of ${money(cap)}. New payments may not arrive.")
    }

    fun requestMoney(from: String, a: Int) {
        if (a <= 0) { fail("Enter an amount"); return }
        receive(a, "Request paid by $from")
    }

    fun addRequest(from: String, amount: Int, note: String) {
        requests.add(0, Req(nextId++, from, amount, note))
        alert("$from requested ${money(amount)}")
    }

    fun payRequest(r: Req) { if (send(r.from, r.amount, " (request)")) { requests.remove(r); save() } }
    fun declineRequest(r: Req) { requests.remove(r); save() }

    // ---------- ATM ----------
    fun deposit(a: Int) {
        when {
            a <= 0 -> fail("Enter an amount")
            a > pocket -> fail("Not enough pocket cash")
            a > cap - checking -> fail("Checking cap reached. Free up space first")
            else -> { pocket -= a; checking += a; addTx("Transfer", "Deposited ${money(a)} at ATM", 0) }
        }
    }

    fun withdraw(a: Int) {
        when {
            a <= 0 -> fail("Enter an amount")
            a > checking -> fail("Not enough in Checking")
            pocket + a > POCKET_CAP -> fail("Pocket cash can't exceed ${money(POCKET_CAP)}")
            else -> { checking -= a; pocket += a; addTx("Transfer", "Withdrew ${money(a)} at ATM", 0); clearPending() }
        }
    }

    // ---------- money out ----------
    /** Family Savings is locked: money goes in, never out. */
    fun toSavings(a: Int) {
        if (a <= 0) { fail("Enter an amount"); return }
        if (a > checking) { fail("Not enough in Checking"); return }
        checking -= a
        addTx("Savings", "Moved ${money(a)} to Family Savings", -a)
        addSavings(a)
        clearPending()
    }

    private fun canSpendFromChecking(cost: Int): Boolean {
        rollDay()
        return when {
            frozen -> { fail("Card is frozen. Unfreeze it in Settings"); false }
            dailyLimit > 0 && spentToday + cost > dailyLimit -> { fail("Daily limit of ${money(dailyLimit)} reached"); false }
            checking < cost -> { fail("Can't afford ${money(cost)}"); false }
            else -> true
        }
    }

    /** Over $1,000 always uses Checking; otherwise cash first, Checking as fallback. Tier perks apply. */
    fun pay(price: Int, kind: String, label: String) {
        val disc = discount(kind)
        val cost = price - price * disc / 100
        val tag = if (disc > 0) " (-$disc% perk)" else ""
        if (cost > AUTOPAY_OVER || pocket < cost) {
            if (!canSpendFromChecking(cost)) return
            checking -= cost; spentToday += cost
            addTx(kind, label + tag, -cost)
            if (roundUp) {
                val up = (10 - cost % 10) % 10
                if (up > 0 && checking >= up) {
                    checking -= up
                    addTx("Savings", "Round-up to Family Savings", -up)
                    addSavings(up)
                }
            }
            clearPending()
        } else {
            pocket -= cost
            addTx(kind, "$label$tag (cash)", -cost)
        }
    }

    fun send(to: String, a: Int, note: String = ""): Boolean {
        if (a <= 0) { fail("Enter an amount"); return false }
        if (!canSpendFromChecking(a)) return false
        checking -= a; spentToday += a
        addTx("Transfer", "Sent to $to$note", -a)
        clearPending()
        return true
    }

    // ---------- game events ----------
    fun wasted() {
        val lost = pocket; pocket = 0
        val fee = minOf(MAINTENANCE_FEE, checking); checking -= fee
        addTx("Fee", "Wasted/Busted: lost ${money(lost)} cash + ${money(fee)} maintenance fee", -fee)
    }

    fun advanceChapter() {
        if (chapter >= FINAL_CHAPTER) { fail("Already in the final chapter"); return }
        if (chapter == 1) {
            checking = 0; pending = 0; jason = 0; lucia = 0
            alert("Chapter 1 ended: Checking and cash wiped. Family Savings kept")
        }
        chapter += 1
        if (chapter == 4) alert("BuckMe Premium livery discount unlocked for everyone")
        if (chapter == 5) alert("Abe: keep contributing to Family Savings")
        if (chapter !in setOf(4, 5)) alert("Chapter $chapter started")
        save()
    }

    fun cheatSavings(a: Int) { addSavings(a); save() }
    fun findCash(a: Int) { pocket = minOf(POCKET_CAP, pocket + a); save() }

    fun reset() {
        checking = 2193; pending = 0; savings = 0; jason = 1500; lucia = 800; isLucia = false
        chapter = 1; frozen = false; roundUp = false; autoSavePct = 0; dailyLimit = 0; pin = ""
        bonusPaid = false; spentToday = 0; nextId = 1
        tx.clear(); alerts.clear(); requests.clear()
        message = "All data reset"
        save()
    }
}
