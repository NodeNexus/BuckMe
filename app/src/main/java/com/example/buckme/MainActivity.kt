package com.example.buckme

import android.content.Context
import android.os.Bundle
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
private val Purple: Color @Composable get() = LocalPalette.current.purple
private val Lavender: Color @Composable get() = LocalPalette.current.lavender
private val Ink: Color @Composable get() = LocalPalette.current.ink
private val Cream: Color @Composable get() = LocalPalette.current.cream
private val Warn: Color @Composable get() = LocalPalette.current.warn
private val Green: Color @Composable get() = LocalPalette.current.green
private val Red: Color @Composable get() = LocalPalette.current.red
private val Bg: Color @Composable get() = LocalPalette.current.bg
private val Hero: Color @Composable get() = LocalPalette.current.hero
private val Outline: Color @Composable get() = LocalPalette.current.outline

enum class Screen { Loading, Lock, Home, Savings, Amount, Atm, Perks, Send, Split, Requests, Activity, Alerts, Settings, Sandbox, Expenses }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BuckMeApp() }
    }
}

@Composable
fun BuckMeApp() {
    val ctx = LocalContext.current
    val bank = remember { Bank(ctx.getSharedPreferences("buckme", Context.MODE_PRIVATE)) }
    val expenses = remember { ExpenseStore(ctx.getSharedPreferences("buckme", Context.MODE_PRIVATE)) }
    AppTheme(bank.themeMode) { BuckMeContent(bank, expenses) }
}

@Composable
private fun BuckMeContent(bank: Bank, expenses: ExpenseStore) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Loading) }
    if (screen == Screen.Loading) {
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
                Screen.Home -> Home(bank) { screen = it }
                Screen.Savings -> SavingsDetail(bank, back) { screen = Screen.Amount }
                Screen.Amount -> AmountScreen(bank) { screen = Screen.Savings }
                Screen.Atm -> AtmScreen(bank, back)
                Screen.Perks -> PerksScreen(bank, back)
                Screen.Send -> SendScreen(bank, back)
                Screen.Split -> SplitScreen(bank, back)
                Screen.Requests -> RequestsScreen(bank, back)
                Screen.Activity -> ActivityScreen(bank, back)
                Screen.Alerts -> AlertsScreen(bank, back)
                Screen.Settings -> SettingsScreen(bank, back)
                Screen.Sandbox -> SandboxScreen(bank, back)
                Screen.Expenses -> ExpensesScreen(expenses, back)
            }
        }
    }
    // One update dialog for the whole app; checks quietly at most every 12 hours.
    UpdatePrompt(updater = remember { buckMeUpdater(ctx) }, appName = "BuckMe")
}

// ---------- Small UI pieces ----------
@Composable
fun Logo(size: Int = 72, tint: Color = Color.White) {
    // Same coin-and-"b" shapes as the splash screen and the launcher icon
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 100f, this.size.height / 100f, pivot = Offset.Zero) {
            BuckMeLogo.strokes.forEach {
                drawPath(it, tint, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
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
            label = { Text("Amount (\$)") }, singleLine = true,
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
/** Coin outline, then the "b" stem and bowl draw in. */
private val BuckMeLogo = SplashLogo(
    strokes = listOf(
        LogoPaths.oval(12f, 12f, 88f, 88f),
        LogoPaths.line(40f, 24f, 40f, 74f),
        LogoPaths.oval(40f, 46f, 66f, 74f),
    ),
    fill = LogoPaths.oval(12f, 12f, 88f, 88f),
    fillAlpha = 0.12f,
)

@Composable
fun Loading(onDone: () -> Unit) {
    AnimatedSplash(
        appName = "buckme",
        logo = BuckMeLogo,
        accent = Color.White,
        background = BrandPurple,
        textColor = Color.White,
        subtleColor = BrandLavender,
        onFinished = onDone,
    )
}

@Composable
fun LockScreen(bank: Bank, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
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
        }
    }
}

@Composable
fun Home(bank: Bank, go: (Screen) -> Unit) {
    Page {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Logo(30, Purple)
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(Purple).padding(horizontal = 18.dp, vertical = 6.dp)) {
                Text(bank.tier.name, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(if (!bank.isLucia) 34.dp else 28.dp).clip(CircleShape).background(Color(0xFFE59A7A))
                .clickable { bank.edit { isLucia = false } })
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(if (bank.isLucia) 34.dp else 28.dp).clip(CircleShape).background(Color(0xFFD97A8A))
                .clickable { bank.edit { isLucia = true } })
        }

        if (bank.frozen) Banner("Your card is frozen. Purchases and transfers from Checking are blocked.")
        if (bank.pending > 0) Banner("${money(bank.pending)} pending. Not spendable until it clears. Spend from Checking, withdraw at an ATM, or move money to Family Savings.")
        else if (bank.nearCap) Banner("You're near your Checking cap of ${money(bank.cap)}. New payments may not arrive.")

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hero).padding(16.dp)) {
            Text("buckme", color = Color.White, fontWeight = FontWeight.Bold)
            Text("PREMIUM", color = Color.Gray, fontSize = 10.sp)
            Text(money(bank.checking), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            Text("Cap ${money(bank.cap)}", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            Spacer(Modifier.height(8.dp))
            Pill("Checking account", Modifier.fillMaxWidth(), dark = true)
        }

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

        Text("${if (bank.isLucia) "Lucia" else "Jason"}'s pocket cash: ${money(bank.pocket)}  •  Chapter ${bank.chapter}",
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
        MenuRow("ATM Finder") { go(Screen.Atm) }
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
            Text("Locked joint account shared by Jason and Lucia. Deposits can't be withdrawn.", color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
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
            Text("Checking Account"); Text(money(bank.checking - amount), fontWeight = FontWeight.Bold)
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
fun AtmScreen(bank: Bank, onBack: () -> Unit) {
    var deposit by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    val amount = text.toIntOrNull() ?: 0
    Page {
        TopBar("ATM Finder", onBack)
        Banner("Nearest ATM set as your GPS waypoint. Cash can only be deposited at a physical ATM.")
        Text("${if (bank.isLucia) "Lucia" else "Jason"}'s pocket cash: ${money(bank.pocket)} / ${money(POCKET_CAP)}")
        Text("Checking: ${money(bank.checking)} / ${money(bank.cap)}")
        ChipRow(listOf("Deposit" to 1, "Withdraw" to 0), if (deposit) 1 else 0) { deposit = it == 1 }
        AmountField(text, { text = it })
        PrimaryBtn(if (deposit) "Deposit" else "Withdraw") { if (deposit) bank.deposit(amount) else bank.withdraw(amount) }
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
                Text("Saved ${money(t.need)}  •  Checking cap ${money(t.cap)}", color = c, fontSize = 12.sp)
                Text(t.perk, color = c, fontSize = 13.sp)
            }
        }
        Text("Livery discount also unlocks for everyone at the start of Chapter 4. Savings milestones don't skip the story requirement for raising caps further.",
            color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun SendScreen(bank: Bank, onBack: () -> Unit) {
    var who by remember { mutableIntStateOf(0) }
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
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CONTACTS.forEachIndexed { i, name ->
                Column(Modifier.clickable { who = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(if (i == who) Purple else Lavender),
                        contentAlignment = Alignment.Center) {
                        Text(name.take(1), color = if (i == who) Color.White else Purple, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Text(name, fontSize = 12.sp)
                }
            }
        }
        Text("Checking: ${money(bank.checking)}")
        AmountField(text, { text = it })
        PrimaryBtn("Send to ${CONTACTS[who]}") { if (bank.send(CONTACTS[who], amount)) text = "" }
        OutlineBtn("Request \u20B9$amount on WhatsApp (UPI QR)") {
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
fun SettingsScreen(bank: Bank, onBack: () -> Unit) {
    var pinText by remember { mutableStateOf("") }
    Page {
        TopBar("Settings", onBack)
        Text("Account holders: Jason & Lucia • Chapter ${bank.chapter}", color = Color.Gray, fontSize = 13.sp)
        Text("Theme", fontWeight = FontWeight.Medium)
        ChipRow(listOf("System" to THEME_SYSTEM, "Light" to THEME_LIGHT, "AMOLED black" to THEME_AMOLED), bank.themeMode) { v ->
            bank.edit { themeMode = v }
        }
        SwitchRow("Freeze card", "Blocks purchases and transfers from Checking", bank.frozen) { v -> bank.edit { frozen = v } }
        SwitchRow("Round-up savings", "Round purchases up to the next \$10 and save the change", bank.roundUp) { v -> bank.edit { roundUp = v } }
        Text("Auto-save from incoming payments", fontWeight = FontWeight.Medium)
        ChipRow(listOf("Off" to 0, "5%" to 5, "10%" to 10, "20%" to 20), bank.autoSavePct) { v -> bank.edit { autoSavePct = v } }
        Text("Daily spending limit", fontWeight = FontWeight.Medium)
        ChipRow(listOf("Off" to 0, "\$1,000" to 1_000, "\$5,000" to 5_000, "\$10,000" to 10_000), bank.dailyLimit) { v -> bank.edit { dailyLimit = v } }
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
            OutlinedButton({ bank.edit { pin = ""; message = "PIN removed" } }) { Text("Remove PIN", color = Purple) }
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
        Text("Playing as ${if (bank.isLucia) "Lucia" else "Jason"} (tap the avatars on Home to switch). Chapter ${bank.chapter}.",
            fontSize = 13.sp, color = Color.Gray)
        OutlineBtn("Receive payment \$5,000") { bank.receive(5_000) }
        OutlineBtn("Receive payment \$20,000") { bank.receive(20_000) }
        OutlineBtn("Incoming request \$300") { bank.addRequest(CONTACTS.random(), 300, "Dinner") }
        OutlineBtn("Find \$1,000 cash") { bank.findCash(1_000) }
        OutlineBtn("Buy item \$250 (cash first)") { bank.pay(250, "Shop", "Store purchase") }
        OutlineBtn("Buy item \$2,500 (auto-pay Checking)") { bank.pay(2_500, "Shop", "Big purchase") }
        OutlineBtn("RydeMe ride \$40") { bank.pay(40, "Ride", "RydeMe ride") }
        OutlineBtn("Garage purchase \$5,000") { bank.pay(5_000, "Garage", "Garage upgrade") }
        OutlineBtn("Vehicle livery \$800") { bank.pay(800, "Livery", "Vehicle livery") }
        OutlineBtn("Get Wasted / Busted") { bank.wasted() }
        OutlineBtn("Advance chapter (Ch.1 end wipes)") { bank.advanceChapter() }
        OutlineBtn("Test: +\$100,000 to savings") { bank.cheatSavings(100_000) }
    }
}

// ---------- Expense log ----------
@Composable
fun ExpensesScreen(store: ExpenseStore, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val range = Range.entries[store.range.coerceIn(0, Range.entries.size - 1)]
    val visible = store.inRange(range)

    fun submit() {
        if (store.add(name, amount)) {
            name = ""; amount = ""
            nameFocus.requestFocus()
        }
    }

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
            Text(money(store.total(range)), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text("${visible.size} expense${if (visible.size == 1) "" else "s"}", color = Color.Gray, fontSize = 12.sp)
        }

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
            PrimaryBtn("Add expense") { submit() }
        }

        ChipRow(Range.entries.map { it.label to it.ordinal }, range.ordinal) { store.setRange(Range.entries[it]) }
        if (visible.isEmpty()) {
            Text(if (store.items.isEmpty()) "No expenses yet. Add your first one above." else "No expenses in this period.",
                color = Color.Gray, fontSize = 13.sp)
        }
        visible.forEach { e -> key(e.id) { ExpenseRow(e) { store.delete(e) } } }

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

private val expenseTimeFmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)

@Composable
fun ExpenseRow(e: Expense, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender)
        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(expenseTimeFmt.format(Date(e.time)), fontSize = 11.sp, color = Color.Gray)
        }
        Text(money(e.cents), color = Ink, fontWeight = FontWeight.SemiBold)
        TextButton(onDelete, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("✕", color = Red) }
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
