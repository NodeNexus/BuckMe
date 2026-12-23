package com.example.buckme

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.LaunchedEffect
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Colours come from the active theme (Light or AMOLED black), see Theme.kt
internal val Purple: Color @Composable get() = LocalPalette.current.purple
internal val Lavender: Color @Composable get() = LocalPalette.current.lavender
internal val Ink: Color @Composable get() = LocalPalette.current.ink
internal val Cream: Color @Composable get() = LocalPalette.current.cream
internal val Warn: Color @Composable get() = LocalPalette.current.warn
internal val Green: Color @Composable get() = LocalPalette.current.green
internal val Red: Color @Composable get() = LocalPalette.current.red
internal val Bg: Color @Composable get() = LocalPalette.current.bg
internal val Hero: Color @Composable get() = LocalPalette.current.hero
internal val Outline: Color @Composable get() = LocalPalette.current.outline

enum class Screen { Loading, Lock, Home, Savings, Amount, Perks, Send, Split, Requests, Activity, Alerts, Settings, Sandbox, Expenses }

const val ACTION_ADD_EXPENSE = "com.example.buckme.ADD_EXPENSE"

class MainActivity : ComponentActivity() {
    /** Set when the "Add expense" app shortcut was used and not yet acted on. */
    private var quickAdd by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) quickAdd = intent?.action == ACTION_ADD_EXPENSE
        setContent { BuckMeApp(quickAdd) { quickAdd = false } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_ADD_EXPENSE) quickAdd = true
    }
}

@Composable
fun BuckMeApp(quickAdd: Boolean, onQuickAddDone: () -> Unit) {
    val ctx = LocalContext.current
    val bank = remember { Bank(ctx.getSharedPreferences("buckme", Context.MODE_PRIVATE)) }
    val expenses = remember { ExpenseStore(ctx.getSharedPreferences("buckme", Context.MODE_PRIVATE)) }
    remember { bank.expenses = expenses }
    AppTheme(bank.themeMode) { BuckMeContent(bank, expenses, quickAdd, onQuickAddDone) }
}

@Composable
private fun BuckMeContent(bank: Bank, expenses: ExpenseStore, quickAdd: Boolean, onQuickAddDone: () -> Unit) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Loading) }
    // The shortcut skips the splash, and waits behind the PIN if there is one.
    LaunchedEffect(quickAdd, screen) {
        if (!quickAdd) return@LaunchedEffect
        when (screen) {
            Screen.Loading -> screen = if (bank.pin.isNotEmpty()) Screen.Lock else Screen.Expenses
            Screen.Lock -> Unit
            else -> { screen = Screen.Expenses; onQuickAddDone() }
        }
    }
    if (screen == Screen.Loading && !quickAdd) {
        Loading { screen = if (bank.pin.isNotEmpty()) Screen.Lock else Screen.Home }
        return
    }
    BackHandler(enabled = screen !in setOf(Screen.Home, Screen.Loading, Screen.Lock)) {
        screen = if (screen == Screen.Amount) Screen.Savings else Screen.Home
    }

    Column(Modifier.fillMaxSize().background(Bg).systemBarsPadding()) {
        bank.message?.let {
            Text(it, Modifier.fillMaxWidth().background(Purple).clickable { bank.message = null }.padding(10.dp),
                color = Color.White, fontSize = 13.sp)
        }
        Box(Modifier.weight(1f)) {
            val back = { screen = Screen.Home }
            when (screen) {
                Screen.Loading -> Unit
                Screen.Lock -> LockScreen(bank) { screen = Screen.Home }
                Screen.Home -> Home(bank, expenses) { screen = it }
                Screen.Savings -> SavingsDetail(bank, back) { screen = Screen.Amount }
                Screen.Amount -> AmountScreen(bank) { screen = Screen.Savings }
                Screen.Perks -> PerksScreen(bank, back)
                Screen.Send -> SendScreen(bank, back)
                Screen.Split -> SplitScreen(bank, back)
                Screen.Requests -> RequestsScreen(bank, back)
                Screen.Activity -> ActivityScreen(bank, back)
                Screen.Alerts -> AlertsScreen(bank, back)
                Screen.Settings -> SettingsScreen(bank, expenses, back)
                Screen.Sandbox -> SandboxScreen(bank, back)
                Screen.Expenses -> ExpensesScreen(expenses, bank.budget, back)
            }
        }
    }
    // One update dialog for the whole app; checks quietly at most every 12 hours.
    UpdatePrompt(updater = remember { buckMeUpdater(ctx) }, appName = "BuckMe")
}

// ---------- Small UI pieces ----------
@Composable
fun Logo(size: Int = 72, tint: Color = Color.White) {
    // Same "b" as the splash screen and the launcher icon
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 100f, this.size.height / 100f, pivot = Offset.Zero) {
            drawPath(BuckMeLogoFill, tint)
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(50))
            .border(BorderStroke(1.dp, if (dark) Color.Gray else Outline), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (dark) Color.White else Ink, fontSize = 14.sp) }
}

@Composable
fun PrimaryBtn(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick, modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Purple), shape = RoundedCornerShape(14.dp)) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun OutlineBtn(text: String, modifier: Modifier = Modifier.fillMaxWidth().height(52.dp), onClick: () -> Unit) {
    OutlinedButton(onClick, modifier, shape = RoundedCornerShape(14.dp)) { Text(text, color = Purple) }
}

@Composable
fun Banner(text: String) {
    Text(text, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Warn).padding(12.dp), fontSize = 13.sp)
}

@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text("‹", fontSize = 30.sp, color = Purple, modifier = Modifier.clickable(onClick = onBack))
        Text(title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Purple,
            fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
fun AmountField(value: String, onChange: (String) -> Unit, quick: List<Int> = listOf(100, 500, 1000, 5000)) {
    Column {
        OutlinedTextField(value, { onChange(it.filter(Char::isDigit).take(9)) },
            label = { Text("Amount ($CURRENCY)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            quick.forEach { q ->
                OutlinedButton({ onChange(q.toString()) }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(money(q), color = Purple, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun ChipRow(options: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (label, value) ->
            val on = value == selected
            Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) Purple else Lavender)
                .clickable { onSelect(value) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(label, color = if (on) Color.White else Ink, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun SwitchRow(label: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.Medium)
            Text(desc, fontSize = 12.sp, color = Color.Gray)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun MenuRow(text: String, badge: Int = 0, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontWeight = FontWeight.Medium)
        if (badge > 0) Box(Modifier.clip(CircleShape).background(Purple).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text("$badge", color = Color.White, fontSize = 12.sp)
        }
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 20.sp)
    }
}

private val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)

@Composable
fun TxRow(t: Tx) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t.text, fontSize = 14.sp)
            Text("${t.kind} • ${fmt.format(Date(t.time))}", fontSize = 11.sp, color = Color.Gray)
        }
        if (t.amount != 0) Text((if (t.amount > 0) "+" else "") + money(t.amount),
            color = if (t.amount > 0) Green else Red, fontWeight = FontWeight.SemiBold)
    }
}

// ---------- Screens ----------
private val BuckMeLogo = SplashLogo(
    strokes = BuckMeLogoOutlines,
    fill = BuckMeLogoFill,
    strokeWidth = 1.5f,
)

@Composable
fun Loading(onDone: () -> Unit) {
    AnimatedSplash(
        appName = "buckme",
        logo = BuckMeLogo,
        accent = Color(0xFFAD65FB),
        background = Color(0xFF121212),
        textColor = Color.White,
        subtleColor = BrandLavender,
        onFinished = onDone,
    )
}

@Composable
fun LockScreen(bank: Bank, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val fingerprint = bank.biometric && canUseFingerprint(ctx)
    LaunchedEffect(Unit) { if (fingerprint) askFingerprint(ctx, onUnlock) { bank.message = it } }
    Box(Modifier.fillMaxSize().background(BrandPurple), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).clip(RoundedCornerShape(20.dp)).background(Bg).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(48, Purple)
            Text("Enter your PIN", fontWeight = FontWeight.Bold)
            OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(4); wrong = false },
                singleLine = true, isError = wrong, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            if (wrong) Text("Wrong PIN", color = Red, fontSize = 12.sp)
            PrimaryBtn("Unlock") { if (pin == bank.pin) onUnlock() else wrong = true }
            if (fingerprint) OutlineBtn("Use fingerprint") { askFingerprint(ctx, onUnlock) { bank.message = it } }
        }
    }
}

@Composable
fun Home(bank: Bank, expenses: ExpenseStore, go: (Screen) -> Unit) {
    var editBalance by remember { mutableStateOf(false) }
    if (editBalance) BalanceDialog(bank) { editBalance = false }
    Page {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Logo(30, Purple)
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(Purple).padding(horizontal = 18.dp, vertical = 6.dp)) {
                Text(bank.tier.name, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(30.dp))
        }

        if (bank.frozen) Banner("Your card is frozen. Purchases and transfers from your balance are blocked.")

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hero)
            .clickable { editBalance = true }.padding(16.dp)) {
            Text("buckme", color = Color.White, fontWeight = FontWeight.Bold)
            Text("PREMIUM", color = Color.Gray, fontSize = 10.sp)
            Text(if (bank.balanceSet) money(bank.balanceCents) else "Set balance", color = Color.White,
                fontSize = if (bank.balanceSet) 36.sp else 30.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End, maxLines = 1)
            Text(if (bank.balanceSet) "Tap to change" else "Tap to enter what you have now", color = Color.Gray,
                fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            Spacer(Modifier.height(8.dp))
            Pill("Balance", Modifier.fillMaxWidth(), dark = true)
        }
        BudgetBar(bank.budget, expenses.total(Range.Month))

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .border(1.dp, Outline, RoundedCornerShape(20.dp))
                .clickable { go(Screen.Savings) }.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(14.dp)).background(Cream),
                contentAlignment = Alignment.Center) { Text(if (bank.savings >= GOAL) "🏝️" else "🐷", fontSize = 56.sp) }
            Spacer(Modifier.height(8.dp))
            Text(money(bank.savings), color = Purple, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = { (bank.savings / GOAL.toFloat()).coerceIn(0f, 1f) },
                color = Purple, trackColor = Lavender, modifier = Modifier.width(140.dp).padding(vertical = 4.dp))
            Text("${money((GOAL - bank.savings).coerceAtLeast(0))} to goal", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Pill("Family Savings", Modifier.fillMaxWidth())
        }

        Text("Pocket cash: ${money(bank.pocket)}  •  Chapter ${bank.chapter}",
            color = Color.Gray, fontSize = 13.sp)

        MenuRow("Expense Log") { go(Screen.Expenses) }
        MenuRow("Send & Request") { go(Screen.Send) }
        MenuRow("Split a Bill") { go(Screen.Split) }
        MenuRow("Requests", bank.requests.size) { go(Screen.Requests) }
        MenuRow("Activity & Insights") { go(Screen.Activity) }
        MenuRow("Notifications", bank.alerts.size) { go(Screen.Alerts) }
        MenuRow("Advantages") { go(Screen.Perks) }
        MenuRow("Settings") { go(Screen.Settings) }
        MenuRow("Sandbox (test game events)") { go(Screen.Sandbox) }
    }
}

@Composable
fun SavingsDetail(bank: Bank, onBack: () -> Unit, onBuck: () -> Unit) {
    var showTx by remember { mutableStateOf(false) }
    Page {
        TopBar("Family Savings", onBack)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(110.dp).clip(CircleShape).background(Lavender), contentAlignment = Alignment.Center) { Text("🐷", fontSize = 52.sp) }
            Text(money(bank.savings), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Purple)
            Pill("Goal ${money(GOAL)}")
            Text("Locked savings account. Deposits can't be withdrawn.", color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        PrimaryBtn("Buck Yourself", onClick = onBuck)
        OutlineBtn(if (showTx) "Hide Transactions" else "View Transactions") { showTx = !showTx }
        if (showTx) {
            val list = bank.tx.filter { it.kind == "Savings" }
            if (list.isEmpty()) Text("No savings transactions yet", color = Color.Gray)
            list.take(20).forEach { TxRow(it) }
        }
    }
}

@Composable
fun AmountScreen(bank: Bank, onDone: () -> Unit) {
    var text by remember { mutableStateOf("100") }
    val amount = text.toIntOrNull() ?: 0
    Page {
        TopBar("Amount", onDone)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(16.dp), contentAlignment = Alignment.Center) {
            Text(money(amount), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Purple)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(14.dp)) {
            Text("Balance after"); Text(money(bank.balanceCents - amount * 100L), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Family Savings"); Text(money(bank.savings + amount), fontWeight = FontWeight.Bold)
            Text("Goal ${money(GOAL)}", color = Color.Gray, fontSize = 12.sp)
            LinearProgressIndicator(progress = { ((bank.savings + amount) / GOAL.toFloat()).coerceIn(0f, 1f) },
                color = Purple, trackColor = Bg, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        AmountField(text, { text = it })
        PrimaryBtn("Buck Yourself") { bank.toSavings(amount); onDone() }
        OutlineBtn("Cancel", onClick = onDone)
    }
}

@Composable
fun PerksScreen(bank: Bank, onBack: () -> Unit) {
    Page {
        TopBar("Advantages", onBack)
        Text("Active: RydeMe ${bank.discount("Ride")}% • Garage ${bank.discount("Garage")}% • Liveries ${bank.discount("Livery")}%",
            fontWeight = FontWeight.Medium, color = Purple)
        TIERS.forEach { t ->
            val active = t == bank.tier
            val unlocked = bank.savings >= t.need
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (active) Purple else Lavender).padding(12.dp)) {
                val c = if (active) Color.White else Ink
                Text(t.name + if (unlocked) "  ✓" else "", color = c, fontWeight = FontWeight.Bold)
                Text("Saved ${money(t.need)}", color = c, fontSize = 12.sp)
                Text(t.perk, color = c, fontSize = 13.sp)
            }
        }
        Text("Livery discount also unlocks for everyone at the start of Chapter 4.",
            color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun SendScreen(bank: Bank, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val amount = text.toIntOrNull() ?: 0
    val ctx = LocalContext.current
    var askUpi by remember { mutableStateOf(false) }

    fun requestByQr() {
        bank.message = runCatching { shareUpiRequest(ctx, bank.upiId, bank.upiName, amount) }
            .getOrElse { "Could not create the request: ${it.message}" }
    }

    if (askUpi) UpiDialog(bank, onDismiss = { askUpi = false }) { askUpi = false; requestByQr() }

    Page {
        TopBar("Send & Request", onBack)
        Text("Balance: ${money(bank.balanceCents)}")
        AmountField(text, { text = it })
        PrimaryBtn("Send") { if (bank.send("a contact", amount)) text = "" }
        OutlineBtn("Request ${money(amount)} on WhatsApp (UPI QR)") {
            when {
                amount <= 0 -> bank.message = "Enter an amount"
                !isValidUpiId(bank.upiId) -> askUpi = true
                else -> requestByQr()
            }
        }
        Text("Requests are real UPI payments in rupees. WhatsApp asks you whom to send the QR to.",
            color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun SplitScreen(bank: Bank, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var people by remember { mutableIntStateOf(3) }
    val total = text.toIntOrNull() ?: 0
    val share = total / people
    Page {
        TopBar("Split a Bill", onBack)
        AmountField(text, { text = it }, listOf(50, 120, 300, 800))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ if (people > 2) people-- }) { Text("−", color = Purple) }
            Text("$people people", fontWeight = FontWeight.Bold)
            OutlinedButton({ if (people < 10) people++ }) { Text("+", color = Purple) }
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(16.dp), contentAlignment = Alignment.Center) {
            Text("${money(share)} each", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Purple)
        }
        PrimaryBtn("Request ${money(share)} from ${people - 1} friends") {
            if (share > 0) { bank.receive(total - share, "Split bill reimbursements"); text = "" }
            else bank.message = "Enter an amount"
        }
    }
}

@Composable
fun RequestsScreen(bank: Bank, onBack: () -> Unit) {
    Page {
        TopBar("Requests", onBack)
        if (bank.requests.isEmpty()) Text("No pending requests. Use the Sandbox to simulate one.", color = Color.Gray)
        bank.requests.toList().forEach { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(12.dp)) {
                Text("${r.from} requested ${money(r.amount)}", fontWeight = FontWeight.Bold)
                if (r.note.isNotBlank()) Text(r.note, fontSize = 12.sp, color = Color.Gray)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ bank.payRequest(r) }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Pay") }
                    OutlinedButton({ bank.declineRequest(r) }) { Text("Decline", color = Purple) }
                }
            }
        }
    }
}

@Composable
fun ActivityScreen(bank: Bank, onBack: () -> Unit) {
    var filter by remember { mutableIntStateOf(0) }
    val spend = bank.insights()
    val max = maxOf(1, spend.values.maxOrNull() ?: 1)
    Page {
        TopBar("Activity & Insights", onBack)
        Text("Spending by category", fontWeight = FontWeight.Bold)
        if (spend.isEmpty()) Text("Nothing spent yet", color = Color.Gray)
        spend.entries.sortedByDescending { it.value }.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.key, Modifier.width(72.dp), fontSize = 13.sp)
                Box(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(e.value / max.toFloat()).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Purple))
                }
                Text(money(e.value), Modifier.padding(start = 8.dp), fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        ChipRow(listOf("All" to 0, "Spent" to 1, "Received" to 2), filter) { filter = it }
        val list = bank.tx.filter { if (filter == 1) it.amount < 0 else if (filter == 2) it.amount > 0 else true }
        if (list.isEmpty()) Text("No transactions", color = Color.Gray)
        list.take(50).forEach { TxRow(it) }
    }
}

@Composable
fun AlertsScreen(bank: Bank, onBack: () -> Unit) {
    Page {
        TopBar("Notifications", onBack)
        if (bank.alerts.isEmpty()) Text("You're all caught up", color = Color.Gray)
        bank.alerts.forEach {
            Text(it, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(12.dp), fontSize = 13.sp)
        }
        if (bank.alerts.isNotEmpty()) OutlineBtn("Clear all") { bank.edit { alerts.clear() } }
    }
}

@Composable
fun SettingsScreen(bank: Bank, expenses: ExpenseStore, onBack: () -> Unit) {
    var pinText by remember { mutableStateOf("") }
    Page {
        TopBar("Settings", onBack)
        Text("Chapter ${bank.chapter}", color = Color.Gray, fontSize = 13.sp)
        BudgetSetting(bank)
        BackupSetting(expenses, bank.balanceSetAt) { bank.message = it }
        Text("Theme", fontWeight = FontWeight.Medium)
        ChipRow(listOf("System" to THEME_SYSTEM, "Light" to THEME_LIGHT, "AMOLED black" to THEME_AMOLED), bank.themeMode) { v ->
            bank.edit { themeMode = v }
        }
        SwitchRow("Freeze card", "Blocks purchases and transfers from your balance", bank.frozen) { v -> bank.edit { frozen = v } }
        SwitchRow("Round-up savings", "Round purchases up to the next ${CURRENCY}10 and save the change", bank.roundUp) { v -> bank.edit { roundUp = v } }
        Text("Auto-save from incoming payments", fontWeight = FontWeight.Medium)
        ChipRow(listOf("Off" to 0, "5%" to 5, "10%" to 10, "20%" to 20), bank.autoSavePct) { v -> bank.edit { autoSavePct = v } }
        Text("Daily spending limit", fontWeight = FontWeight.Medium)
        ChipRow(listOf("Off" to 0, money(1_000) to 1_000, money(5_000) to 5_000, money(10_000) to 10_000), bank.dailyLimit) { v -> bank.edit { dailyLimit = v } }
        Text("UPI ID for money requests", fontWeight = FontWeight.Medium)
        var editUpi by remember { mutableStateOf(false) }
        if (editUpi) UpiDialog(bank, onDismiss = { editUpi = false }) { editUpi = false; bank.message = "UPI ID saved" }
        OutlineBtn(if (bank.upiId.isEmpty()) "Set your UPI ID" else bank.upiId) { editUpi = true }
        Text("App PIN (4 digits)", fontWeight = FontWeight.Medium)
        OutlinedTextField(pinText, { pinText = it.filter(Char::isDigit).take(4) }, singleLine = true,
            placeholder = { Text(if (bank.pin.isEmpty()) "No PIN set" else "PIN is set") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ if (pinText.length == 4) { bank.edit { pin = pinText; message = "PIN saved" }; pinText = "" } else bank.message = "PIN must be 4 digits" },
                colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Set PIN") }
            OutlinedButton({ bank.edit { pin = ""; biometric = false; message = "PIN removed" } }) { Text("Remove PIN", color = Purple) }
        }
        val context = LocalContext.current
        if (bank.pin.isNotEmpty() && canUseFingerprint(context)) {
            SwitchRow("Fingerprint unlock", "Your PIN still works", bank.biometric) { on ->
                // Turning it on needs one successful scan, so it cannot be enabled on a phone with no fingerprint.
                if (on) askFingerprint(context, { bank.edit { biometric = true } }) { bank.message = it }
                else bank.edit { biometric = false }
            }
        }
        OutlineBtn("Reset all data") { bank.reset() }
        val ctx = LocalContext.current
        val updater = remember { buckMeUpdater(ctx) }
        val updateStatus by updater.status.collectAsState()
        OutlineBtn(if (updateStatus is UpdateStatus.Checking) "Checking for updates…" else "Check for updates") {
            updater.check(manual = true)
        }
        Text("Version ${updater.installedVersionName}", Modifier.fillMaxWidth().padding(top = 8.dp),
            color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
        Text("Creator: Vaishnav Balpande", Modifier.fillMaxWidth(),
            color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun SandboxScreen(bank: Bank, onBack: () -> Unit) {
    Page {
        TopBar("Sandbox", onBack)
        Text("Chapter ${bank.chapter}.",
            fontSize = 13.sp, color = Color.Gray)
        OutlineBtn("Receive payment ₹5,000") { bank.receive(5_000) }
        OutlineBtn("Receive payment ₹20,000") { bank.receive(20_000) }
        OutlineBtn("Incoming request ₹300") { bank.addRequest(CONTACTS.random(), 300, "Dinner") }
        OutlineBtn("Find ₹1,000 cash") { bank.findCash(1_000) }
        OutlineBtn("Buy item ₹250 (cash first)") { bank.pay(250, "Shop", "Store purchase") }
        OutlineBtn("Buy item ₹2,500 (from balance)") { bank.pay(2_500, "Shop", "Big purchase") }
        OutlineBtn("RydeMe ride ₹40") { bank.pay(40, "Ride", "RydeMe ride") }
        OutlineBtn("Garage purchase ₹5,000") { bank.pay(5_000, "Garage", "Garage upgrade") }
        OutlineBtn("Vehicle livery ₹800") { bank.pay(800, "Livery", "Vehicle livery") }
        OutlineBtn("Get Wasted / Busted") { bank.wasted() }
        OutlineBtn("Advance chapter (Ch.1 end wipes)") { bank.advanceChapter() }
        OutlineBtn("Test: +₹100,000 to savings") { bank.cheatSavings(100_000) }
    }
}

@Composable
fun UpiDialog(bank: Bank, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var id by remember { mutableStateOf(bank.upiId) }
    var name by remember { mutableStateOf(bank.upiName) }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your UPI details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(id, { id = it.trim(); wrong = false }, label = { Text("UPI ID (name@bank)") },
                    singleLine = true, isError = wrong,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Your name (shown to payer)") }, singleLine = true)
                if (wrong) Text("That doesn't look like a UPI ID", color = Red, fontSize = 12.sp)
                Text("Check it carefully: money goes to this ID. It is saved only on this phone.",
                    color = Color.Gray, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton({
                if (isValidUpiId(id)) { bank.edit { upiId = id; upiName = name.trim() }; onSaved() } else wrong = true
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
