package id.missmey.android.pos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import id.missmey.android.printer.BluetoothPrinter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PosReceiptState(
    val saleNumber: String,
    val total: Long,
    val paidAmount: Long,
    val items: List<BluetoothPrinter.ReceiptItem>,
    val paymentMethod: String
)

@Composable
fun PosScreen(token: String, pairedPrinters: List<Pair<String, String>> = emptyList(), hasBluetoothPermission: Boolean = true, onRequestBluetoothPermission: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<PosData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var cart by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var paymentMethod by remember { mutableStateOf<String?>( "CASH") }
    var paymentAmount by remember { mutableStateOf("") }
    var paymentReference by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var openingBalance by remember { mutableStateOf("0") }
    var actualCash by remember { mutableStateOf("") }
    var movementType by remember { mutableStateOf("CASH_IN") }
    var movementAmount by remember { mutableStateOf("") }
    var movementReason by remember { mutableStateOf("") }
    var cashBusy by remember { mutableStateOf(false) }
    var selectedPrinter by remember { mutableStateOf("") }
    var receipt by remember { mutableStateOf<PosReceiptState?>(null) }
    var printBusy by remember { mutableStateOf(false) }
    var printMessage by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) { runCatching { PosApi.load(token) } }
            result.onSuccess { data = it }.onFailure { error = it.message ?: "Menu kasir belum dapat dimuat." }
            loading = false
        }
    }

    fun runCashAction(action: () -> String) {
        scope.launch {
            cashBusy = true
            message = null
            val result = withContext(Dispatchers.IO) { runCatching(action) }
            result.onSuccess { message = it; refresh() }.onFailure { message = it.message ?: "Aksi kas belum berhasil." }
            cashBusy = false
        }
    }

    val total = data?.menu?.sumOf { it.price * (cart[it.id] ?: 0) } ?: 0L

    fun checkout() {
        if (total <= 0L) { message = "Pilih produk terlebih dahulu."; return }
        if (paymentMethod == "CASH" && data?.cashSession == null) { message = "Buka sesi kas sebelum menerima pembayaran tunai."; return }
        val receiptItems = data?.menu.orEmpty().filter { (cart[it.id] ?: 0) > 0 }.map {
            BluetoothPrinter.ReceiptItem(it.name, cart[it.id] ?: 0, it.price)
        }
        val paidAmountAtCheckout = if (paymentMethod == null) 0L else (paymentAmount.toLongOrNull() ?: total)
        val paymentLabel = when (paymentMethod) {
            "CASH" -> "Tunai"
            "BANK_TRANSFER" -> "Transfer"
            "QRIS" -> "QRIS"
            "OTHER" -> "Lainnya"
            else -> "Belum dibayar"
        }
        scope.launch {
            submitting = true
            message = null
            val result = withContext(Dispatchers.IO) {
                runCatching { PosApi.createSale(token, cart, paymentMethod, if (paymentMethod == null) 0L else (paymentAmount.toLongOrNull() ?: total), paymentReference) }
            }
            result.onSuccess {
                message = "Penjualan " + it.saleNumber + " berhasil dicatat • " + PosApi.formatRupiah(it.total)
                receipt = PosReceiptState(it.saleNumber, it.total, paidAmountAtCheckout, receiptItems, paymentLabel)
                cart = emptyMap()
                paymentAmount = ""
                refresh()
            }.onFailure { message = it.message ?: "Penjualan belum berhasil." }
            submitting = false
        }
    }

    LaunchedEffect(token) { refresh() }
    LaunchedEffect(pairedPrinters) { if (selectedPrinter.isBlank() && pairedPrinters.isNotEmpty()) selectedPrinter = pairedPrinters.first().second }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sesi kas", style = MaterialTheme.typography.titleMedium)
                if (data?.cashSession != null) {
                    Text("Terbuka sejak ${data!!.cashSession!!.openedTime} WITA")
                    Text("Saldo awal: ${PosApi.formatRupiah(data!!.cashSession!!.openingBalance)}")
                    OutlinedTextField(
                        value = actualCash,
                        onValueChange = { actualCash = it.filter(Char::isDigit) },
                        label = { Text("Kas fisik saat tutup (Rp)") },
                        singleLine = true
                    )
                    Button(
                        onClick = { runCashAction { PosApi.closeCashSession(token, actualCash.toLongOrNull() ?: 0L) } },
                        enabled = !cashBusy && actualCash.isNotBlank()
                    ) { Text("Tutup & rekonsiliasi kas") }
                    Spacer(Modifier.height(8.dp))
                    Text("Mutasi kas manual", style = MaterialTheme.typography.titleSmall)
                    listOf("CASH_IN" to "Kas masuk", "CASH_OUT" to "Kas keluar").forEach { (value, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = movementType == value, onClick = { movementType = value })
                            Text(label)
                        }
                    }
                    OutlinedTextField(
                        value = movementAmount,
                        onValueChange = { movementAmount = it.filter(Char::isDigit) },
                        label = { Text("Jumlah mutasi (Rp)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = movementReason,
                        onValueChange = { movementReason = it },
                        label = { Text("Alasan mutasi") },
                        singleLine = true
                    )
                    TextButton(
                        onClick = { runCashAction { PosApi.recordCashMovement(token, movementType, movementAmount.toLongOrNull() ?: 0L, movementReason.trim()) } },
                        enabled = !cashBusy && (movementAmount.toLongOrNull() ?: 0L) > 0L && movementReason.trim().length >= 3
                    ) { Text("Catat mutasi kas") }
                } else {
                    Text("Belum ada sesi kas terbuka. Pembayaran tunai belum dapat diterima.")
                    OutlinedTextField(
                        value = openingBalance,
                        onValueChange = { openingBalance = it.filter(Char::isDigit) },
                        label = { Text("Saldo awal kas (Rp)") },
                        singleLine = true
                    )
                    Button(
                        onClick = { runCashAction { PosApi.openCashSession(token, openingBalance.toLongOrNull() ?: 0L) } },
                        enabled = !cashBusy
                    ) { Text("Buka sesi kas") }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Menu tersedia", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { refresh() }, enabled = !loading) { Text("Perbarui") }
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        if (data?.menu.isNullOrEmpty()) {
            Text(if (loading) "Memuat menu…" else "Belum ada menu tersedia atau stok hari ini habis.")
        } else {
            data!!.menu.forEach { item ->
                val quantity = cart[item.id] ?: 0
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text("${PosApi.formatRupiah(item.price)} • stok ${item.available}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (quantity == 0) {
                            Button(onClick = { cart = cart + (item.id to 1) }) { Text("Tambah") }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    cart = if (quantity <= 1) cart - item.id else cart + (item.id to quantity - 1)
                                }) { Text("−") }
                                Text(quantity.toString())
                                TextButton(
                                    onClick = { cart = cart + (item.id to quantity + 1) },
                                    enabled = quantity < item.available
                                ) { Text("+") }
                            }
                        }
                    }
                }
            }
        }

        if (receipt != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Struk penjualan terakhir", style = MaterialTheme.typography.titleMedium)
                    Text(receipt!!.saleNumber + " • " + PosApi.formatRupiah(receipt!!.total))
                    if (!hasBluetoothPermission) {
                        Button(onClick = onRequestBluetoothPermission, modifier = Modifier.fillMaxWidth()) { Text("Izinkan Bluetooth") }
                    } else if (pairedPrinters.isEmpty()) {
                        Text("Pasangkan printer AT-5805 melalui Pengaturan Bluetooth Android terlebih dahulu.")
                    } else {
                        pairedPrinters.forEach { device ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selectedPrinter == device.second, onClick = { selectedPrinter = device.second })
                                Text(device.first)
                            }
                        }
                        Button(
                            onClick = {
                                val currentReceipt = receipt!!
                                scope.launch {
                                    printBusy = true
                                    printMessage = null
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { BluetoothPrinter.printReceipt(context, selectedPrinter, currentReceipt.saleNumber, currentReceipt.items, currentReceipt.total, currentReceipt.paidAmount, currentReceipt.paymentMethod) }
                                    }
                                    printMessage = result.fold({ "Perintah cetak struk berhasil dikirim." }, { "Cetak gagal: " + (it.message ?: "koneksi printer") })
                                    printBusy = false
                                }
                            },
                            enabled = !printBusy && selectedPrinter.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (printBusy) "Mencetak…" else "Cetak struk 58 mm") }
                    }
                    if (printMessage != null) Text(printMessage!!, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { receipt = null; printMessage = null }) { Text("Tutup struk") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ringkasan transaksi", style = MaterialTheme.typography.titleMedium)
                Text("Total: ${PosApi.formatRupiah(total)}", style = MaterialTheme.typography.titleLarge)
                listOf(
                    null to "Belum dibayar",
                    "CASH" to "Tunai",
                    "BANK_TRANSFER" to "Transfer bank",
                    "QRIS" to "QRIS",
                    "OTHER" to "Lainnya"
                ).forEach { (method, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = paymentMethod == method, onClick = { paymentMethod = method })
                        Text(label)
                    }
                }
                if (paymentMethod != null) {
                    OutlinedTextField(
                        value = paymentAmount,
                        onValueChange = { paymentAmount = it.filter(Char::isDigit) },
                        label = { Text("Jumlah dibayar (Rp)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = paymentReference,
                        onValueChange = { paymentReference = it },
                        label = { Text("Referensi (opsional)") },
                        singleLine = true
                    )
                }
                if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
                Button(
                    onClick = { checkout() },
                    enabled = !submitting && cart.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (submitting) "Menyimpan…" else "Selesaikan penjualan")
                }
            }
        }
    }
}
