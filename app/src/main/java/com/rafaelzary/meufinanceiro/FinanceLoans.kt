package com.rafaelzary.meufinanceiro

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val loanMint = Color(0xFF65D6B0)
private val loanPanel = Color(0xFF1B2629)
private val loanMuted = Color(0xFF9AABAA)
private fun loanCash(v: Double) = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(v)

private data class LoanInstallment(val id: Long, val amount: Double, val dueDate: String, val paid: Boolean)
private data class LoanItem(val id: Long, val lender: String, val principal: Double, val notes: String, val installments: List<LoanInstallment>)

@Composable
fun FinanceLoansScreen(prefs: android.content.SharedPreferences) {
    var loans by remember { mutableStateOf(readLoans(prefs)) }
    var showLoanForm by remember { mutableStateOf(false) }
    var addToLoan by remember { mutableStateOf<Long?>(null) }

    fun persist(updated: List<LoanItem>) {
        loans = updated
        prefs.edit().putString("loans_v1", encodeLoans(updated)).apply()
    }

    val totalBorrowed = loans.sumOf { it.principal }
    val totalOpen = loans.sumOf { loan -> loan.installments.filterNot { it.paid }.sumOf { it.amount } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Empréstimos", fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = loanPanel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("TOTAL A DEVOLVER", color = loanMuted, fontSize = 11.sp)
                Text(loanCash(totalBorrowed), color = loanMint, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Parcelas ainda em aberto", color = loanMuted, fontSize = 12.sp)
                Text(loanCash(totalOpen), fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Button(onClick = { showLoanForm = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Cadastrar empréstimo")
        }
        if (loans.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = loanPanel)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = loanMint)
                    Text("Nenhum empréstimo cadastrado", fontWeight = FontWeight.Bold)
                    Text("Informe o total a devolver, a quantidade de parcelas e o primeiro vencimento. O aplicativo calcula as parcelas automaticamente.", color = loanMuted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                items(loans, key = { it.id }) { loan ->
                    var expanded by remember(loan.id) { mutableStateOf(true) }
                    Card(colors = CardDefaults.cardColors(containerColor = loanPanel)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(loan.lender, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    Text("Total a devolver: " + loanCash(loan.principal), color = loanMint)
                                    if (loan.notes.isNotBlank()) Text(loan.notes, color = loanMuted, fontSize = 12.sp)
                                }
                                IconButton(onClick = { persist(loans.filterNot { it.id == loan.id }) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Excluir empréstimo", tint = Color(0xFFFF8C82))
                                }
                            }
                            val open = loan.installments.filterNot { it.paid }
                            Text("Em aberto: ${open.size} parcela(s) • ${loanCash(open.sumOf { it.amount })}", color = loanMuted, fontSize = 12.sp)
                            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Ocultar parcelas" else "Ver parcelas") }
                            if (expanded) {
                                loan.installments.sortedBy { it.dueDate }.forEach { installment ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(loanCash(installment.amount), fontWeight = FontWeight.SemiBold,
                                                color = if (installment.paid) loanMuted else Color.White)
                                            Text("Vencimento: " + runCatching { LocalDate.parse(installment.dueDate).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(installment.dueDate),
                                                color = loanMuted, fontSize = 12.sp)
                                        }
                                        Row {
                                            Checkbox(checked = installment.paid, onCheckedChange = { paid ->
                                                val changed = loan.copy(installments = loan.installments.map { if (it.id == installment.id) it.copy(paid = paid) else it })
                                                persist(loans.map { if (it.id == loan.id) changed else it })
                                            })
                                            IconButton(onClick = {
                                                val changed = loan.copy(installments = loan.installments.filterNot { it.id == installment.id })
                                                persist(loans.map { if (it.id == loan.id) changed else it })
                                            }) { Icon(Icons.Default.Delete, contentDescription = "Excluir parcela", tint = loanMuted) }
                                        }
                                    }
                                    HorizontalDivider(color = Color.DarkGray)
                                }
                                TextButton(onClick = { addToLoan = loan.id }) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Text("Adicionar prestação")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLoanForm) LoanForm(
        close = { showLoanForm = false },
        save = { lender, total, count, firstDate, notes ->
            val start = LocalDate.parse(firstDate)
            val cents = kotlin.math.round(total * 100).toLong()
            val base = cents / count
            val remainder = cents % count
            val generated = (0 until count).map { index ->
                val due = start.plusMonths(index.toLong())
                LoanInstallment(System.nanoTime() + index, (base + if (index < remainder) 1 else 0) / 100.0, due.toString(), false)
            }
            persist(loans + LoanItem(System.currentTimeMillis(), lender, total, notes, generated))
            showLoanForm = false
        }
    )
    addToLoan?.let { loanId ->
        InstallmentForm(close = { addToLoan = null }, save = { amount, date ->
            val changed = loans.map { loan ->
                if (loan.id == loanId) loan.copy(installments = loan.installments + LoanInstallment(System.nanoTime(), amount, date, false)) else loan
            }
            persist(changed)
            addToLoan = null
        })
    }
}

@Composable
private fun LoanForm(close: () -> Unit, save: (String, Double, Int, String, String) -> Unit) {
    var lender by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("1") }
    var firstDate by remember { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Novo empréstimo") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(lender, { lender = it }, label = { Text("Banco ou pessoa") }, singleLine = true)
            OutlinedTextField(total, { total = it }, label = { Text("Valor total a devolver (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            OutlinedTextField(count, { count = it }, label = { Text("Número de parcelas") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            OutlinedTextField(firstDate, { firstDate = it }, label = { Text("Vencimento da 1ª parcela (AAAA-MM-DD)") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { Text("Observações (opcional)") }, singleLine = true)
            Text("As parcelas serão distribuídas mensalmente. Eventuais centavos de diferença serão ajustados nas primeiras parcelas.", color = loanMuted, fontSize = 11.sp)
        } },
        confirmButton = { TextButton(onClick = {
            val value = total.replace(",", ".").toDoubleOrNull()
            val parts = count.toIntOrNull()
            if (lender.isNotBlank() && value != null && value > 0 && parts != null && parts in 1..600 && runCatching { LocalDate.parse(firstDate) }.isSuccess)
                save(lender.trim(), value, parts, firstDate, notes.trim())
        }) { Text("Gerar parcelas") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } }
    )
}
@Composable
private fun InstallmentForm(close: () -> Unit, save: (Double, String) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Adicionar prestação") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amount, { amount = it }, label = { Text("Valor da prestação (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            OutlinedTextField(date, { date = it }, label = { Text("Vencimento (AAAA-MM-DD)") }, singleLine = true)
        } },
        confirmButton = { TextButton(onClick = {
            val value = amount.replace(",", ".").toDoubleOrNull()
            if (value != null && value > 0 && runCatching { LocalDate.parse(date) }.isSuccess) save(value, date)
        }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } }
    )
}

private fun encodeLoans(loans: List<LoanItem>): String {
    val array = JSONArray()
    loans.forEach { loan ->
        val installments = JSONArray()
        loan.installments.forEach { installments.put(JSONObject().put("id", it.id).put("amount", it.amount).put("dueDate", it.dueDate).put("paid", it.paid)) }
        array.put(JSONObject().put("id", loan.id).put("lender", loan.lender).put("principal", loan.principal).put("notes", loan.notes).put("installments", installments))
    }
    return array.toString()
}

private fun readLoans(prefs: android.content.SharedPreferences): List<LoanItem> = runCatching {
    val array = JSONArray(prefs.getString("loans_v1", "[]"))
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        val parts = o.optJSONArray("installments") ?: JSONArray()
        val installments = (0 until parts.length()).map { j ->
            val p = parts.getJSONObject(j)
            LoanInstallment(p.getLong("id"), p.getDouble("amount"), p.getString("dueDate"), p.optBoolean("paid", false))
        }
        LoanItem(o.getLong("id"), o.getString("lender"), o.getDouble("principal"), o.optString("notes"), installments)
    }
}.getOrDefault(emptyList())
