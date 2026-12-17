package com.rafaelzary.meufinanceiro

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.text.NumberFormat
import java.util.Locale

private val toolMint = Color(0xFF65D6B0)
private val toolPanel = Color(0xFF1B2629)
private val toolMuted = Color(0xFF9AABAA)
private fun toolMoney(v: Double) = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(v)

internal fun makeBackup(prefs: SharedPreferences): String {
    return JSONObject()
        .put("app", "Meu Financeiro")
        .put("backup_version", 1)
        .put("created_at", java.time.Instant.now().toString())
        .put("entries", JSONArray(prefs.getString("entries", "[]")))
        .put("cards_v2", JSONArray(prefs.getString("cards_v2", "[]")))
        .put("buys_v2", JSONArray(prefs.getString("buys_v2", "[]")))
        .put("bills_v2", JSONArray(prefs.getString("bills_v2", "[]")))
        .put("loans_v1", JSONArray(prefs.getString("loans_v1", "[]")))
        .toString(2)
}

internal fun writeAutomaticBackup(context: Context, prefs: SharedPreferences) {
    runCatching {
        File(context.filesDir, "backup_automatico.json").writeText(makeBackup(prefs), Charsets.UTF_8)
    }
}

private fun restoreBackup(prefs: SharedPreferences, raw: String): Boolean {
    return runCatching {
        val root = JSONObject(raw)
        require(root.optString("app") == "Meu Financeiro") { "Este arquivo não é um backup do Meu Financeiro." }
        require(root.has("entries")) { "O arquivo não contém os lançamentos." }
        val entries = root.getJSONArray("entries")
        val cards = root.optJSONArray("cards_v2") ?: JSONArray()
        val buys = root.optJSONArray("buys_v2") ?: JSONArray()
        val bills = root.optJSONArray("bills_v2") ?: JSONArray()
        val loans = root.optJSONArray("loans_v1") ?: JSONArray()
        prefs.edit()
            .putString("entries", entries.toString())
            .putString("cards_v2", cards.toString())
            .putString("buys_v2", buys.toString())
            .putString("bills_v2", bills.toString())
            .putString("loans_v1", loans.toString())
            .apply()
        true
    }.getOrDefault(false)
}

private data class ToolEntry(val amount: Double, val date: LocalDate, val income: Boolean)

@Composable
fun FinanceToolsScreen(prefs: SharedPreferences) {
    val context = LocalContext.current
    var autoBackup by remember { mutableStateOf(prefs.getBoolean("backup_automatico_ativo", true)) }
    var message by remember { mutableStateOf("") }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var refresh by remember { mutableIntStateOf(0) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "buys_v2" || key == "cards_v2" || key == "bills_v2" || key == "loans_v1" || key == "entries") {
                refresh++
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(makeBackup(prefs).toByteArray(Charsets.UTF_8))
                } ?: error("Não foi possível gravar o arquivo.")
            }.onSuccess { message = "Backup exportado com sucesso." }
             .onFailure { message = "Falha ao exportar: " + (it.message ?: "erro desconhecido") }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Não foi possível ler o arquivo.")
                require(restoreBackup(prefs, raw)) { "Arquivo inválido ou incompatível." }
                if (autoBackup) writeAutomaticBackup(context, prefs)
            }.onSuccess {
                message = "Backup restaurado. Os dados foram atualizados."
                refresh++
                (context as? Activity)?.recreate()
            }.onFailure { message = "Não foi possível restaurar: " + (it.message ?: "erro desconhecido") }
        }
    }

    val entries = remember(refresh, prefs.getString("entries", "[]")) {
        runCatching {
            val a = JSONArray(prefs.getString("entries", "[]"))
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val date = runCatching { LocalDate.parse(o.getString("date")) }.getOrNull()
                if (date == null) null else ToolEntry(o.getDouble("amount"), date, o.getBoolean("income"))
            }
        }.getOrDefault(emptyList())
    }
    val monthly = entries.filter { YearMonth.from(it.date) == month }
    val income = monthly.filter { it.income }.sumOf { it.amount }
    val expenses = monthly.filter { !it.income }.sumOf { it.amount }
    val unpaidBills = remember(refresh, prefs.getString("bills_v2", "[]")) {
        runCatching {
            val a = JSONArray(prefs.getString("bills_v2", "[]"))
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                if (!o.optBoolean("paid", false)) o.optDouble("amount", 0.0) to o.optString("date") else null
            }
        }.getOrDefault(emptyList())
    }.filter { pair -> runCatching { YearMonth.from(LocalDate.parse(pair.second)) == month }.getOrDefault(false) }
    // Lê as compras diretamente das preferências em cada recomposição do relatório.
    // Assim o total não depende de uma lista lembrada de uma visita anterior à tela.
    val cardInstallments = runCatching {
        val a = JSONArray(prefs.getString("buys_v2", "[]"))
        (0 until a.length()).flatMap { i ->
            val o = a.getJSONObject(i)
            val first = YearMonth.parse(o.getString("first"))
            val parts = o.getInt("parts").coerceAtLeast(1)
            (0 until parts).mapNotNull { index ->
                if (first.plusMonths(index.toLong()) == month) o.getDouble("total") / parts else null
            }
        }
    }.getOrDefault(emptyList())

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Relatórios e segurança", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = toolPanel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Backup dos seus dados", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Exporte ou restaure lançamentos, cartões, compras parceladas e contas cadastradas.", color = toolMuted, fontSize = 12.sp)
                Button(onClick = { exportLauncher.launch("meu-financeiro-backup-" + LocalDate.now() + ".json") }, modifier = Modifier.fillMaxWidth()) { Text("Exportar backup") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Restaurar backup") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("Backup automático", fontWeight = FontWeight.SemiBold)
                        Text("Cópia local atualizada quando os dados mudarem.", color = toolMuted, fontSize = 11.sp)
                    }
                    Switch(checked = autoBackup, onCheckedChange = {
                        autoBackup = it
                        prefs.edit().putBoolean("backup_automatico_ativo", it).apply()
                        if (it) writeAutomaticBackup(context, prefs)
                        message = if (it) "Backup automático ativado." else "Backup automático desativado."
                    })
                }
                Text("Arquivo automático: armazenamento interno do aplicativo.", color = toolMuted, fontSize = 11.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = toolPanel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Relatório mensal", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹ Anterior") }
                    Text(month.format(DateTimeFormatter.ofPattern("MM/yyyy")), fontWeight = FontWeight.Bold)
                    TextButton(onClick = { month = month.plusMonths(1) }) { Text("Próximo ›") }
                }
                ReportLine("Receitas registradas", toolMoney(income), toolMint)
                ReportLine("Despesas registradas", toolMoney(expenses), Color(0xFFFF8C82))
                Divider(color = Color.DarkGray)
                ReportLine("Saldo do mês", toolMoney(income - expenses), toolMint)
                ReportLine("Faturas de cartão previstas", toolMoney(cardInstallments.sum()))
                ReportLine("Contas não pagas no mês", toolMoney(unpaidBills.sumOf { it.first }))
                val loanPayments = remember(refresh, prefs.getString("loans_v1", "[]")) {
                    runCatching {
                        val a = JSONArray(prefs.getString("loans_v1", "[]"))
                        (0 until a.length()).flatMap { i ->
                            val parts = a.getJSONObject(i).optJSONArray("installments") ?: JSONArray()
                            (0 until parts.length()).mapNotNull { j ->
                                val p = parts.getJSONObject(j)
                                if (!p.optBoolean("paid", false) && runCatching { YearMonth.from(LocalDate.parse(p.getString("dueDate"))) == month }.getOrDefault(false)) p.optDouble("amount", 0.0) else null
                            }
                        }
                    }.getOrDefault(emptyList())
                }
                ReportLine("Parcelas de empréstimos em aberto", toolMoney(loanPayments.sum()))
                Text("Faturas, contas e parcelas de empréstimos são exibidas separadamente dos lançamentos para evitar somar valores duas vezes.", color = toolMuted, fontSize = 11.sp)
            }
        }
        if (message.isNotBlank()) Text(message, color = toolMint, fontSize = 12.sp)
    }
}

@Composable
private fun ReportLine(label: String, value: String, color: Color = Color.White) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = toolMuted, fontSize = 13.sp)
        Text(value, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
