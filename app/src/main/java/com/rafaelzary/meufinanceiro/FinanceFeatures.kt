package com.rafaelzary.meufinanceiro

import android.app.*
import android.content.*
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.text.NumberFormat
import java.util.Locale

private val fm=Color(0xFF65D6B0)
private val fp=Color(0xFF1B2629)
private fun cash(v:Double)=NumberFormat.getCurrencyInstance(Locale("pt","BR")).format(v)
private data class CCard(val id:Int,val name:String,val close:Int,val due:Int,val limit:Double)
private data class CBuy(val id:Int,val card:Int,val name:String,val total:Double,val parts:Int,val first:String)
private data class CBill(val id:Int,val name:String,val amount:Double,val date:String,val days:Int,val hour:Int,val minute:Int,val paid:Boolean)

@Composable fun FinanceCardsScreen(context:Context,prefs:android.content.SharedPreferences) {
 var cards by remember { mutableStateOf(readCards(prefs)) }; var buys by remember { mutableStateOf(readBuys(prefs)) }
 var month by remember { mutableStateOf(YearMonth.now()) }; var cardForm by remember { mutableStateOf(false) }; var buyForm by remember { mutableStateOf(false) }
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
  Text("Cartões de crédito",fontSize=24.sp,fontWeight=FontWeight.Bold)
  Button({cardForm=true}) { Icon(Icons.Default.Add,null); Text("Cadastrar cartão") }
  cards.forEach { c -> Card(colors=CardDefaults.cardColors(containerColor=fp)) { Column(Modifier.padding(12.dp)) { Text(c.name,fontWeight=FontWeight.Bold); Text("Fecha dia "+c.close+" • Vence dia "+c.due); Text("Limite: "+cash(c.limit),color=fm) } } }
  if(cards.isNotEmpty()) {
   Button({buyForm=true}) { Icon(Icons.Default.Add,null); Text("Lançar compra parcelada") }
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
    TextButton({month=month.minusMonths(1)}) { Text("‹ Anterior") }; Text("Fatura "+month); TextButton({month=month.plusMonths(1)}) { Text("Próxima ›") }
   }
   val items=buys.flatMap { b -> (0 until b.parts).filter { YearMonth.parse(b.first).plusMonths(it.toLong())==month }.map { b to b.total/b.parts } }
   Text("Total previsto: "+cash(items.sumOf { it.second }),color=fm,fontWeight=FontWeight.Bold)
   items.forEach { Text(it.first.name+" • "+cash(it.second)+" • "+it.first.parts+" parcelas") }
  }
 }
 if(cardForm) CardEntry({cardForm=false}) { name,close,due,limit ->
  cards=cards+CCard((System.currentTimeMillis()%Int.MAX_VALUE).toInt(),name,close,due,limit); saveCards(prefs,cards); cardForm=false
 }
 if(buyForm) BuyEntry(cards,{buyForm=false}) { card,name,total,parts,date ->
  val c=cards.first { it.id==card }; val d=LocalDate.parse(date)
  val first=if(d.dayOfMonth>c.close) YearMonth.from(d).plusMonths(1) else YearMonth.from(d)
  buys=buys+CBuy((System.currentTimeMillis()%Int.MAX_VALUE).toInt(),card,name,total,parts,first.toString()); saveBuys(prefs,buys); buyForm=false
 }
}

@Composable fun FinanceBillsScreen(context:Context,prefs:android.content.SharedPreferences) {
 var bills by remember { mutableStateOf(readBills(prefs)) }; var form by remember { mutableStateOf(false) }
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
  Text("Contas futuras",fontSize=24.sp,fontWeight=FontWeight.Bold)
  Text("O prazo e o horário do alerta são definidos em cada conta.",fontSize=12.sp,color=Color.Gray)
  Button({form=true}) { Icon(Icons.Default.Add,null); Text("Nova conta") }
  LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
   items(bills) { b -> Card(colors=CardDefaults.cardColors(containerColor=fp)) { Row(Modifier.fillMaxWidth().padding(10.dp)) {
    Column(Modifier.weight(1f)) { Text(b.name,fontWeight=FontWeight.Bold); Text("Vence: "+b.date); Text("Aviso: "+(if(b.days==0) "no dia" else b.days.toString()+" dia(s) antes")+" às "+b.hour.toString().padStart(2,'0')+":"+b.minute.toString().padStart(2,'0'),fontSize=12.sp); Text(cash(b.amount),color=fm) }
    Checkbox(b.paid,{paid -> val v=bills.map { if(it.id==b.id) it.copy(paid=paid) else it }; bills=v; saveBills(prefs,v); if(paid) cancelAlert(context,b.id) else setAlert(context,b.copy(paid=false)) })
    IconButton({cancelAlert(context,b.id);bills=bills.filterNot { it.id==b.id };saveBills(prefs,bills)}) { Icon(Icons.Default.Delete,null,tint=Color.Red) }
   } } }
  }
 }
 if(form) BillEntry({form=false}) { name,amount,date,days,hour,minute ->
  val b=CBill((System.currentTimeMillis()%Int.MAX_VALUE).toInt(),name,amount,date,days,hour,minute,false)
  bills=bills+b;saveBills(prefs,bills);setAlert(context,b);form=false
 }
}

@Composable private fun CardEntry(close:()->Unit,save:(String,Int,Int,Double)->Unit) {
 var n by remember { mutableStateOf("") }; var c by remember { mutableStateOf("10") }; var d by remember { mutableStateOf("17") }; var l by remember { mutableStateOf("") }
 AlertDialog(onDismissRequest=close,title={Text("Novo cartão")},text={Column { OutlinedTextField(n,{n=it},label={Text("Nome")});OutlinedTextField(c,{c=it},label={Text("Fechamento")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));OutlinedTextField(d,{d=it},label={Text("Vencimento")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));OutlinedTextField(l,{l=it},label={Text("Limite R$")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal)) }},confirmButton={TextButton({val cv=c.toIntOrNull();val dv=d.toIntOrNull();val lv=l.replace(",",".").toDoubleOrNull();if(n.isNotBlank()&&cv in 1..31&&dv in 1..31&&lv!=null&&lv>=0)save(n,cv!!,dv!!,lv)}){Text("Salvar")}},dismissButton={TextButton(close){Text("Cancelar")}})
}
@Composable private fun BuyEntry(cards:List<CCard>,close:()->Unit,save:(Int,String,Double,Int,String)->Unit) {
 var id by remember { mutableIntStateOf(cards.first().id) };var n by remember { mutableStateOf("") };var v by remember { mutableStateOf("") };var p by remember { mutableStateOf("1") };var d by remember { mutableStateOf(LocalDate.now().toString()) }
 AlertDialog(onDismissRequest=close,title={Text("Compra parcelada")},text={Column { cards.forEach { FilterChip(id==it.id,{id=it.id},label={Text(it.name)}) };OutlinedTextField(n,{n=it},label={Text("Descrição")});OutlinedTextField(v,{v=it},label={Text("Valor total")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(p,{p=it},label={Text("Parcelas (1-48)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));OutlinedTextField(d,{d=it},label={Text("Data AAAA-MM-DD")}) }},confirmButton={TextButton({val vv=v.replace(",",".").toDoubleOrNull();val pp=p.toIntOrNull();if(n.isNotBlank()&&vv!=null&&vv>0&&pp in 1..48&&runCatching{LocalDate.parse(d)}.isSuccess)save(id,n,vv,pp!!,d)}){Text("Salvar")}},dismissButton={TextButton(close){Text("Cancelar")}})
}
@Composable private fun BillEntry(close:()->Unit,save:(String,Double,String,Int,Int,Int)->Unit) {
 var n by remember { mutableStateOf("") };var v by remember { mutableStateOf("") };var d by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) };var days by remember { mutableStateOf("1") };var time by remember { mutableStateOf("09:00") }
 AlertDialog(onDismissRequest=close,title={Text("Nova conta")},text={Column { OutlinedTextField(n,{n=it},label={Text("Descrição")});OutlinedTextField(v,{v=it},label={Text("Valor")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(d,{d=it},label={Text("Vencimento AAAA-MM-DD")});OutlinedTextField(days,{days=it},label={Text("Dias de antecedência (0 = no dia)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));OutlinedTextField(time,{time=it},label={Text("Horário HH:MM")}) }},confirmButton={TextButton({val vv=v.replace(",",".").toDoubleOrNull();val dd=days.toIntOrNull();val t=time.split(":");val h=t.getOrNull(0)?.toIntOrNull();val m=t.getOrNull(1)?.toIntOrNull();if(n.isNotBlank()&&vv!=null&&vv>0&&dd in 0..365&&h in 0..23&&m in 0..59&&runCatching{LocalDate.parse(d)}.isSuccess)save(n,vv,d,dd!!,h!!,m!!)}){Text("Salvar")}},dismissButton={TextButton(close){Text("Cancelar")}})
}

private fun readCards(p:android.content.SharedPreferences)=runCatching{val a=JSONArray(p.getString("cards_v2","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CCard(o.getInt("id"),o.getString("name"),o.getInt("close"),o.getInt("due"),o.getDouble("limit"))}}.getOrDefault(emptyList())
private fun saveCards(p:android.content.SharedPreferences,v:List<CCard>){val a=JSONArray();v.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("close",it.close).put("due",it.due).put("limit",it.limit))};p.edit().putString("cards_v2",a.toString()).apply()}
private fun readBuys(p:android.content.SharedPreferences)=runCatching{val a=JSONArray(p.getString("buys_v2","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CBuy(o.getInt("id"),o.getInt("card"),o.getString("name"),o.getDouble("total"),o.getInt("parts"),o.getString("first"))}}.getOrDefault(emptyList())
private fun saveBuys(p:android.content.SharedPreferences,v:List<CBuy>){val a=JSONArray();v.forEach{a.put(JSONObject().put("id",it.id).put("card",it.card).put("name",it.name).put("total",it.total).put("parts",it.parts).put("first",it.first))};p.edit().putString("buys_v2",a.toString()).apply()}
private fun readBills(p:android.content.SharedPreferences)=runCatching{val a=JSONArray(p.getString("bills_v2","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CBill(o.getInt("id"),o.getString("name"),o.getDouble("amount"),o.getString("date"),o.getInt("days"),o.getInt("hour"),o.getInt("minute"),o.getBoolean("paid"))}}.getOrDefault(emptyList())
private fun saveBills(p:android.content.SharedPreferences,v:List<CBill>){val a=JSONArray();v.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("amount",it.amount).put("date",it.date).put("days",it.days).put("hour",it.hour).put("minute",it.minute).put("paid",it.paid))};p.edit().putString("bills_v2",a.toString()).apply()}
private fun setAlert(ctx:Context,b:CBill){if(b.paid)return;val at=runCatching{LocalDate.parse(b.date).minusDays(b.days.toLong()).atTime(b.hour,b.minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()}.getOrDefault(0L);if(at<=System.currentTimeMillis())return;val i=Intent(ctx,FinanceAlertReceiver::class.java).putExtra("id",b.id).putExtra("name",b.name).putExtra("amount",b.amount);val pi=PendingIntent.getBroadcast(ctx,b.id,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);val am=ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager;if(Build.VERSION.SDK_INT>=23)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)else am.set(AlarmManager.RTC_WAKEUP,at,pi)}
private fun cancelAlert(ctx:Context,id:Int){val pi=PendingIntent.getBroadcast(ctx,id,Intent(ctx,FinanceAlertReceiver::class.java),PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE);if(pi!=null)(ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi)}
class FinanceAlertReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){val nm=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager;if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(NotificationChannel("finance_due","Contas a vencer",NotificationManager.IMPORTANCE_HIGH));val n=if(Build.VERSION.SDK_INT>=26)Notification.Builder(context,"finance_due")else @Suppress("DEPRECATION") Notification.Builder(context);n.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Conta a vencer: "+intent.getStringExtra("name")).setContentText(cash(intent.getDoubleExtra("amount",0.0))).setAutoCancel(true);nm.notify(intent.getIntExtra("id",0),n.build())}}
