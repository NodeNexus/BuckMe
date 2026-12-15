package com.example.buckme

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Purple = Color(0xFF6A2BD9)
private val Lavender = Color(0xFFEDE6FA)
private val Ink = Color(0xFF16121C)
private val Red = Color(0xFFC62828)

enum class Screen { Loading, Lock, Home, Settings }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(typography = AppTypography) {
                ProvideTextStyle(TextStyle(fontFamily = GoogleSans)) { BuckMeApp() }
            }
        }
    }
}

@Composable
fun BuckMeApp() {
    val ctx = LocalContext.current
    val store = remember { ExpenseStore(ctx.getSharedPreferences("buckme", Context.MODE_PRIVATE)) }
    var screen by remember { mutableStateOf(Screen.Loading) }
    if (screen == Screen.Loading) {
        Loading { screen = if (store.pin.isNotEmpty()) Screen.Lock else Screen.Home }
        return
    }
    BackHandler(enabled = screen == Screen.Settings) { screen = Screen.Home }

    Column(Modifier.fillMaxSize().background(Color.White).systemBarsPadding().imePadding()) {
        store.message?.let { msg ->
            Row(Modifier.fillMaxWidth().background(Purple).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(msg, Modifier.weight(1f).clickable { store.dismissMessage() },
                    color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (store.undoable != null) {
                    Text("UNDO", Modifier.clickable { store.undoDelete() }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Box(Modifier.weight(1f)) {
            when (screen) {
                Screen.Loading -> Unit
                Screen.Lock -> LockScreen(store) { screen = Screen.Home }
                Screen.Home -> Home(store) { screen = Screen.Settings }
                Screen.Settings -> SettingsScreen(store) { screen = Screen.Home }
            }
        }
    }
    // One update dialog for the whole app; checks quietly at most every 12 hours.
    UpdatePrompt(updater = remember { buckMeUpdater(ctx) }, appName = "BuckMe")
}

// ---------- Logo (same shapes as the splash screen and the launcher icon) ----------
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
fun Logo(size: Int = 36, tint: Color = Purple) {
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 100f, this.size.height / 100f, pivot = Offset.Zero) {
            BuckMeLogo.strokes.forEach {
                drawPath(it, tint, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

// ---------- Small UI pieces ----------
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

private val timeFmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)

@Composable
fun ExpenseRow(e: Expense, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lavender).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(timeFmt.format(Date(e.time)), fontSize = 11.sp, color = Color.Gray)
        }
        Text(money(e.cents), color = Ink, fontWeight = FontWeight.SemiBold)
        TextButton(onDelete, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("✕", color = Red) }
    }
}

// ---------- Screens ----------
@Composable
fun Loading(onDone: () -> Unit) {
    AnimatedSplash(
        appName = "buckme",
        logo = BuckMeLogo,
        accent = Color.White,
        background = Purple,
        textColor = Color.White,
        subtleColor = Lavender,
        onFinished = onDone,
    )
}

@Composable
fun LockScreen(store: ExpenseStore, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Purple), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(56)
            Text("Enter your PIN", fontWeight = FontWeight.Bold)
            OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(4); wrong = false },
                singleLine = true, isError = wrong, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            if (wrong) Text("Wrong PIN", color = Red, fontSize = 12.sp)
            PrimaryBtn("Unlock") { if (pin == store.pin) onUnlock() else wrong = true }
        }
    }
}

@Composable
fun Home(store: ExpenseStore, openSettings: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Logo(34)
            Spacer(Modifier.width(8.dp))
            Text("BuckMe", color = Purple, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
            TextButton(openSettings) { Text("Settings", color = Purple) }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink).padding(16.dp)) {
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
    }
}

@Composable
fun SettingsScreen(store: ExpenseStore, onBack: () -> Unit) {
    var pinText by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    Page {
        TopBar("Settings", onBack)
        Text("App PIN (4 digits)", fontWeight = FontWeight.Medium)
        OutlinedTextField(pinText, { pinText = it.filter(Char::isDigit).take(4) }, singleLine = true,
            placeholder = { Text(if (store.pin.isEmpty()) "No PIN set" else "PIN is set") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                if (pinText.length == 4) { store.changePin(pinText); store.message = "PIN saved"; pinText = "" }
                else store.message = "PIN must be 4 digits"
            }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Set PIN") }
            OutlinedButton({ store.changePin(""); store.message = "PIN removed" }) { Text("Remove PIN", color = Purple) }
        }

        if (confirmClear) {
            Text("Delete all ${store.items.size} expenses? This can't be undone.", color = Red, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ store.clearAll(); confirmClear = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Delete all") }
                OutlinedButton({ confirmClear = false }) { Text("Cancel", color = Purple) }
            }
        } else {
            OutlineBtn("Delete all expenses") { if (store.items.isNotEmpty()) confirmClear = true else store.message = "Nothing to delete" }
        }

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
