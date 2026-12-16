package com.rafaelzary.meufinanceiro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

private val Bg = Color(0xFF101719)
private val Panel = Color(0xFF1B2629)
private val Mint = Color(0xFF65D6B0)
private val Muted = Color(0xFF9AABAA)

data class Entry(val title: String, val amount: Double, val date: String, val income: Boolean)

class MainActivity : ComponentActivity() {
    private var financeBackupListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("meu_financeiro", MODE_PRIVATE)
        financeBackupListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
            if (key != "backup_automatico_ativo" && changed.getBoolean("backup_automatico_ativo", true)) {
                writeAutomaticBackup(this, changed)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(financeBackupListener)
        if (prefs.getBoolean("backup_automatico_ativo", true)) writeAutomaticBackup(this, prefs)
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 700)
        }
        setContent {
            var entries by remember {
                mutableStateOf(loadEntries(prefs.getString("entries", "[]") ?: "[]"))
            }
            var tab by remember { mutableStateOf(0) }
            var showAdd by remember { mutableStateOf(false) }
            val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
            val income = entries.filter { it.income }.sumOf { it.amount }
            val expenses = entries.filter { !it.income }.sumOf { it.amount }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Bg, surface = Panel, primary = Mint,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Scaffold(
                    containerColor = Bg,
                    floatingActionButton = {
                        if (tab in 0..2) {
                            FloatingActionButton(onClick = { showAdd = true }, containerColor = Mint, contentColor = Bg) {
                                Icon(Icons.Default.Add, contentDescription = "Adicionar lançamento")
                            }
                        }
                    },
                    bottomBar = {
                        NavigationBar(containerColor = Panel) {
                            val labels = listOf("Início", "Calendário", "Lançamentos", "Contas", "Cartões", "Empréstimos", "Relatórios")
                            val icons = listOf(Icons.Default.Home, Icons.Default.CalendarMonth, Icons.Default.ReceiptLong, Icons.Default.Notifications, Icons.Default.CreditCard, Icons.Default.AccountBalance, Icons.Default.Assessment)
                            labels.forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = tab == index,
                                    onClick = { tab = index },
                                    icon = { Icon(icons[index], contentDescription = label) },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                        Spacer(Modifier.height(18.dp))
                        Text("MEU FINANCEIRO", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        when (tab) {
                            0 -> Dashboard(income, expenses, entries, money, prefs)
                            1 -> CalendarScreen(entries, money)
                            2 -> EntriesScreen(entries, money)
                            3 -> FinanceBillsScreen(this@MainActivity, prefs)
                            4 -> FinanceCardsScreen(this@MainActivity, prefs)
                            5 -> FinanceLoansScreen(prefs)
                            else -> FinanceToolsScreen(prefs)
                        }
                    }
                }
                if (showAdd) {
                    AddEntryDialog(
                        onDismiss = { showAdd = false },
                        onSave = { title, amount, date, isIncome ->
                            val updated = entries + Entry(title, amount, date, isIncome)
                            entries = updated
                            prefs.edit().putString("entries", saveEntries(updated)).apply()
                            showAdd = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Dashboard(income: Double, expenses: Double, entries: List<Entry>, money: NumberFormat, prefs: android.content.SharedPreferences) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Visão geral", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(YearMonth.now().let { "${it.month.getDisplayName(java.time.format.TextStyle.FULL, Locale("pt", "BR")).replaceFirstChar(Char::uppercase)} de ${it.year}" }, color = Muted)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("SALDO REGISTRADO", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Text(money.format(income - expenses), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Mint)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("Receitas", color = Muted); Text(money.format(income), color = Mint, fontWeight = FontWeight.SemiBold) }
                    Column { Text("Despesas", color = Muted); Text(money.format(expenses), color = Color(0xFFFF8C82), fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        CommitmentsPanel(prefs, money)
        Text("Últimos lançamentos", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (entries.isEmpty()) EmptyState("Nenhum lançamento ainda", "Toque no botão + para registrar sua primeira receita ou despesa.")
        else entries.takeLast(5).reversed().forEach { EntryRow(it, money) }
    }
}


@Composable
private fun CommitmentsPanel(prefs: android.content.SharedPreferences, money: NumberFormat) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    val bills = remember(month, prefs.getString("bills_v2", "[]")) {
        runCatching {
            val a = JSONArray(prefs.getString("bills_v2", "[]"))
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val date = LocalDate.parse(o.getString("date"))
                if (YearMonth.from(date) == month) (o.optDouble("amount") to o.optBoolean("paid", false)) else null
            }
        }.getOrDefault(emptyList())
    }
    val loans = remember(month, prefs.getString("loans_v1", "[]")) {
        runCatching {
            val a = JSONArray(prefs.getString("loans_v1", "[]"))
            (0 until a.length()).flatMap { i ->
                val parts = a.getJSONObject(i).optJSONArray("installments") ?: JSONArray()
                (0 until parts.length()).mapNotNull { j ->
                    val part = parts.getJSONObject(j)
                    val date = LocalDate.parse(part.getString("dueDate"))
                    if (YearMonth.from(date) == month) part.optDouble("amount") to part.optBoolean("paid", false) else null
                }
            }
        }.getOrDefault(emptyList())
    }
    val cards = remember(month, prefs.getString("buys_v2", "[]")) {
        runCatching {
            val a = JSONArray(prefs.getString("buys_v2", "[]"))
            (0 until a.length()).sumOf { i ->
                val o = a.getJSONObject(i)
                val first = YearMonth.parse(o.getString("first"))
                val parts = o.optInt("parts", 1).coerceAtLeast(1)
                if (month >= first && month < first.plusMonths(parts.toLong())) o.optDouble("total") / parts else 0.0
            }
        }.getOrDefault(0.0)
    }
    val billsPending = bills.filterNot { it.second }.sumOf { it.first }
    val billsPaid = bills.filter { it.second }.sumOf { it.first }
    val loansPending = loans.filterNot { it.second }.sumOf { it.first }
    val loansPaid = loans.filter { it.second }.sumOf { it.first }
    val pending = billsPending + loansPending + cards
    val paid = billsPaid + loansPaid
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Compromissos do mês", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹ Anterior") }
                Text(month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale("pt", "BR"))), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { month = month.plusMonths(1) }) { Text("Próximo ›") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Pendente / previsto", color = Muted, fontSize = 11.sp)
                    Text(money.format(pending), color = Color(0xFFFFB86B), fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text("Já pago", color = Muted, fontSize = 11.sp)
                    Text(money.format(paid), color = Mint, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
            }
            HorizontalDivider(color = Color.DarkGray)
            CommitmentLine("Contas pendentes", billsPending, money)
            CommitmentLine("Parcelas de empréstimos", loansPending, money)
            CommitmentLine("Cartões previstos", cards, money)
            CommitmentLine("Contas e empréstimos pagos", paid, money, Mint)
            Text("Cartões são valores previstos pelas compras parceladas cadastradas; não são marcados como pagos neste painel.", color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun CommitmentLine(label: String, amount: Double, money: NumberFormat, color: Color = Color.White) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(money.format(amount), color = color, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

@Composable
private fun EntriesScreen(entries: List<Entry>, money: NumberFormat) {
    Column {
        Text("Lançamentos", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (entries.isEmpty()) EmptyState("Sua lista está vazia", "Use o botão + para adicionar um lançamento.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries.reversed()) { EntryRow(it, money) }
        }
    }
}

@Composable
private fun CalendarScreen(entries: List<Entry>, money: NumberFormat) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    val totals = entries.filter { !it.income && runCatching { LocalDate.parse(it.date).yearMonth() == month }.getOrDefault(false) }
        .groupBy { LocalDate.parse(it.date).dayOfMonth }.mapValues { it.value.sumOf(Entry::amount) }
    Column {
        Text("Calendário financeiro", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ChevronLeft, null) }
            Text("${month.month.getDisplayName(java.time.format.TextStyle.FULL, Locale("pt", "BR")).replaceFirstChar(Char::uppercase)} ${month.year}", fontWeight = FontWeight.Bold)
            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ChevronRight, null) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("D", "S", "T", "Q", "Q", "S", "S").forEach { Text(it, color = Muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        val offset = month.atDay(1).dayOfWeek.value % 7
        val count = month.lengthOfMonth()
        val cells = List(offset) { 0 } + (1..count).toList()
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(Modifier.weight(1f).padding(3.dp).height(58.dp).background(if (day > 0 && totals.containsKey(day)) Color(0xFF24463E) else Panel, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                        if (day > 0) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(day.toString(), fontWeight = FontWeight.SemiBold)
                            totals[day]?.let { Text(money.format(it).replace("R$", "").trim(), color = Mint, fontSize = 9.sp) }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Despesas registradas no mês", color = Muted)
        Text(money.format(totals.values.sum()), fontSize = 22.sp, color = Mint, fontWeight = FontWeight.Bold)
        Text("Toque em + para lançar uma despesa ou receita. O detalhamento por dia será ampliado na próxima etapa.", color = Muted, fontSize = 12.sp)
    }
}

private fun LocalDate.yearMonth() = YearMonth.of(year, month)

@Composable
private fun EntryRow(entry: Entry, money: NumberFormat) {
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (entry.income) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward, null, tint = if (entry.income) Mint else Color(0xFFFF8C82))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, fontWeight = FontWeight.SemiBold)
            Text(entry.date, color = Muted, fontSize = 12.sp)
        }
        Text((if (entry.income) "+" else "-") + money.format(entry.amount), color = if (entry.income) Mint else Color(0xFFFF8C82), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AddEntryDialog(onDismiss: () -> Unit, onSave: (String, Double, String, Boolean) -> Unit) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var isIncome by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo lançamento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Descrição") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Valor (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(date, { date = it }, label = { Text("Data (AAAA-MM-DD)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = !isIncome, onClick = { isIncome = false }, label = { Text("Despesa") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = isIncome, onClick = { isIncome = true }, label = { Text("Receita") })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = amount.replace(",", ".").toDoubleOrNull()
                if (title.isNotBlank() && value != null && value > 0 && runCatching { LocalDate.parse(date) }.isSuccess) onSave(title.trim(), value, date, isIncome)
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun PlaceholderScreen(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(description, color = Muted)
        EmptyState("Em desenvolvimento", "Esta área será implementada na próxima etapa do projeto.")
    }
}

@Composable
private fun EmptyState(title: String, description: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.AccountBalanceWallet, null, tint = Mint, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Bold)
            Text(description, color = Muted, fontSize = 12.sp)
        }
    }
}

private fun saveEntries(entries: List<Entry>): String {
    val array = JSONArray()
    entries.forEach { e -> array.put(JSONObject().put("title", e.title).put("amount", e.amount).put("date", e.date).put("income", e.income)) }
    return array.toString()
}

private fun loadEntries(raw: String): List<Entry> = runCatching {
    val array = JSONArray(raw)
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        Entry(o.getString("title"), o.getDouble("amount"), o.getString("date"), o.getBoolean("income"))
    }
}.getOrDefault(emptyList())
