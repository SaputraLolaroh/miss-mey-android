package id.missmey.android.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FinanceScreen(token: String) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<FinanceData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var capitalType by remember { mutableStateOf("INJECTION") }
    var capitalAmount by remember { mutableStateOf("") }
    var capitalNote by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("CASH") }

    fun refresh() {
        scope.launch {
            loading = true; error = null
            val result = withContext(Dispatchers.IO) { runCatching { FinanceApi.load(token) } }
            result.onSuccess { data = it }.onFailure { error = it.message ?: "Keuangan belum dapat dimuat." }
            loading = false
        }
    }
    fun act(action: () -> String) {
        scope.launch {
            busy = true; message = null
            val result = withContext(Dispatchers.IO) { runCatching(action) }
            result.onSuccess { message = it; refresh() }.onFailure { error = it.message ?: "Transaksi belum berhasil." }
            busy = false
        }
    }
    LaunchedEffect(token) { refresh() }
    val money = NumberFormat.getCurrencyInstance(Locale("id","ID")).apply { maximumFractionDigits = 0 }
    val current = data
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Keuangan usaha", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { refresh() }, enabled = !loading) { Text(if (loading) "Memuat…" else "Perbarui") }
        }
        Text("Ringkasan bulan berjalan • hanya OWNER", style = MaterialTheme.typography.bodySmall)
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        if (current == null) Text("Memuat laporan…") else {
            val s = current.summary
            listOf(
                "Penjualan terkonfirmasi" to s.revenue,
                "HPP terjual" to s.cogs,
                "Laba kotor" to (s.revenue-s.cogs),
                "Pengeluaran" to s.expenses,
                "Laba operasional" to (s.revenue-s.cogs-s.expenses),
                "Pembayaran diterima" to s.paid,
                "Modal masuk" to s.capitalIn,
                "Modal ditarik" to s.capitalOut
            ).forEach { (label,value) ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(label, style = MaterialTheme.typography.bodySmall)
                        Text(money.format(value), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Catat pengeluaran", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(category, { category=it }, label={Text("Kategori")}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(description, { description=it }, label={Text("Keterangan")}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(expenseAmount, { expenseAmount=it.filter(Char::isDigit) }, label={Text("Jumlah (Rp)")}, modifier=Modifier.fillMaxWidth())
                paymentChoices(paymentMethod) { paymentMethod=it }
                Button(onClick={act { FinanceApi.recordExpense(token,category.trim(),description.trim(),expenseAmount.toLongOrNull()?:0L,paymentMethod) }},
                    enabled=!busy && category.trim().length>=2 && description.trim().length>=3 && (expenseAmount.toLongOrNull()?:0L)>0,
                    modifier=Modifier.fillMaxWidth()) { Text("Simpan pengeluaran") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Transaksi modal", style = MaterialTheme.typography.titleMedium)
                listOf("INJECTION" to "Modal masuk", "WITHDRAWAL" to "Penarikan modal").forEach { (v,label) ->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        RadioButton(selected=capitalType==v,onClick={capitalType=v}); Text(label)
                    }
                }
                OutlinedTextField(capitalAmount,{capitalAmount=it.filter(Char::isDigit)},label={Text("Jumlah (Rp)")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(capitalNote,{capitalNote=it},label={Text("Catatan")},modifier=Modifier.fillMaxWidth())
                paymentChoices(paymentMethod) { paymentMethod=it }
                Button(onClick={act { FinanceApi.recordCapital(token,capitalType,capitalAmount.toLongOrNull()?:0L,capitalNote,paymentMethod) }},
                    enabled=!busy && (capitalAmount.toLongOrNull()?:0L)>0,modifier=Modifier.fillMaxWidth()) { Text("Simpan transaksi modal") }
            }
        }
        Text("Pengeluaran terbaru",style=MaterialTheme.typography.titleMedium)
        current?.expenses?.forEach { line -> Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text(line.title,style=MaterialTheme.typography.titleSmall);Text(line.subtitle,style=MaterialTheme.typography.bodySmall);Text(money.format(line.amount))}} }
        Text("Modal terbaru",style=MaterialTheme.typography.titleMedium)
        current?.capitals?.forEach { line -> Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text(line.title,style=MaterialTheme.typography.titleSmall);Text(line.subtitle,style=MaterialTheme.typography.bodySmall);Text(money.format(line.amount))}} }
    }
}

@Composable
private fun paymentChoices(selected: String, onSelect: (String)->Unit) {
    listOf("CASH" to "Tunai","BANK_TRANSFER" to "Transfer","QRIS" to "QRIS","OTHER" to "Lainnya").forEach { (v,label) ->
        Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(selected==v,onClick={onSelect(v)}); Text(label) }
    }
}
