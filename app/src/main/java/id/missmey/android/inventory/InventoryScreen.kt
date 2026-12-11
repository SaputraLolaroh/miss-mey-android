package id.missmey.android.inventory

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InventoryScreen(token: String) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<InventoryData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedIngredient by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var invoice by remember { mutableStateOf("") }
    var purchaseQty by remember { mutableStateOf("") }
    var purchaseCost by remember { mutableStateOf("") }
    var purchaseNotes by remember { mutableStateOf("") }
    var adjustDelta by remember { mutableStateOf("") }
    var adjustReason by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var newBaseUnit by remember { mutableStateOf("g") }
    var newPurchaseUnit by remember { mutableStateOf("kg") }
    var newConversion by remember { mutableStateOf("1000") }
    var newReorder by remember { mutableStateOf("0") }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) { runCatching { InventoryApi.load(token) } }
            result.onSuccess {
                data = it
                if (selectedIngredient.isBlank()) selectedIngredient = it.ingredients.firstOrNull()?.id.orEmpty()
            }.onFailure { error = it.message ?: "Stok bahan belum dapat dimuat." }
            loading = false
        }
    }
    fun act(action: () -> String) {
        scope.launch {
            busy = true
            message = null
            val result = withContext(Dispatchers.IO) { runCatching(action) }
            result.onSuccess { message = it; refresh() }.onFailure { error = it.message ?: "Perubahan stok gagal." }
            busy = false
        }
    }
    LaunchedEffect(token) { refresh() }
    val current = data
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Persediaan bahan", style = MaterialTheme.typography.titleLarge)
                Text("Stok berdasarkan pergerakan bahan baku", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { refresh() }, enabled = !loading) { Text(if (loading) "Memuat…" else "Perbarui") }
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        if (current == null) {
            Text("Memuat persediaan…")
        } else {
            Text("Daftar bahan baku", style = MaterialTheme.typography.titleMedium)
            if (current.ingredients.isEmpty()) Text("Belum ada bahan baku yang terdaftar.")
            current.ingredients.forEach { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text("Stok: ${item.stock} ${item.baseUnit} • batas minimum: ${item.reorderLevel} ${item.baseUnit}")
                        if (item.stock <= item.reorderLevel) Text("Perlu restok", color = MaterialTheme.colorScheme.error)
                        if (current.showCosts) Text("Rata-rata biaya: Rp ${item.averageCost ?: 0} per ${item.baseUnit}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (current.canManage) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Catat pembelian bahan", style = MaterialTheme.typography.titleMedium)
                        current.ingredients.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selectedIngredient == item.id, onClick = { selectedIngredient = item.id })
                                Text("${item.name} • beli per ${item.purchaseUnit}")
                            }
                        }
                        OutlinedTextField(supplier, { supplier = it }, label = { Text("Nama pemasok (opsional)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(invoice, { invoice = it }, label = { Text("Nomor nota (opsional)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(purchaseQty, { purchaseQty = it }, label = { Text("Jumlah pembelian dalam satuan beli") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(purchaseCost, { purchaseCost = it.filter(Char::isDigit) }, label = { Text("Harga per satuan beli (Rp)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(purchaseNotes, { purchaseNotes = it }, label = { Text("Catatan (opsional)") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                val item = current.ingredients.firstOrNull { it.id == selectedIngredient }
                                act { InventoryApi.purchase(token, selectedIngredient, purchaseQty.toDoubleOrNull() ?: 0.0, purchaseCost.toLongOrNull() ?: 0L, supplier, invoice, purchaseNotes) }
                            },
                            enabled = !busy && selectedIngredient.isNotBlank() && (purchaseQty.toDoubleOrNull() ?: 0.0) > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan pembelian & tambah stok") }
                    }
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Penyesuaian stok", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(adjustDelta, { adjustDelta = it }, label = { Text("Perubahan dalam satuan dasar (+ / -)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(adjustReason, { adjustReason = it }, label = { Text("Alasan penyesuaian") }, modifier = Modifier.fillMaxWidth())
                        Text("Gunakan nilai positif untuk menambah dan negatif untuk mengurangi stok. Pengurangan tidak boleh membuat stok negatif.", style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = { act { InventoryApi.adjust(token, selectedIngredient, adjustDelta.toDoubleOrNull() ?: 0.0, adjustReason.trim()) } },
                            enabled = !busy && selectedIngredient.isNotBlank() && (adjustDelta.toDoubleOrNull() ?: 0.0) != 0.0 && adjustReason.trim().length >= 3,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Catat penyesuaian") }
                    }
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tambah bahan baku", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(newName, { newName = it }, label = { Text("Nama bahan") }, modifier = Modifier.fillMaxWidth())
                        Text("Satuan dasar")
                        listOf("g", "ml", "pcs").forEach { unit ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = newBaseUnit == unit, onClick = { newBaseUnit = unit })
                                Text(unit)
                            }
                        }
                        OutlinedTextField(newPurchaseUnit, { newPurchaseUnit = it }, label = { Text("Satuan pembelian (mis. kg, liter, bungkus)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(newConversion, { newConversion = it }, label = { Text("Konversi ke satuan dasar (mis. 1 kg = 1000 g)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(newReorder, { newReorder = it }, label = { Text("Batas minimum stok") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                act { InventoryApi.createIngredient(token, newName.trim(), newBaseUnit, newPurchaseUnit.trim(),
                                    newConversion.toDoubleOrNull() ?: 0.0, newReorder.toDoubleOrNull() ?: 0.0) }
                            },
                            enabled = !busy && newName.trim().length >= 2 && newPurchaseUnit.isNotBlank() && (newConversion.toDoubleOrNull() ?: 0.0) > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Tambah bahan") }
                    }
                }
            }
            Text("Riwayat pergerakan stok", style = MaterialTheme.typography.titleMedium)
            if (current.movements.isEmpty()) Text("Belum ada pergerakan stok.")
            current.movements.forEach { movement ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(movement.ingredient, style = MaterialTheme.typography.titleSmall)
                        Text("${movement.type} • ${movement.quantity} • ${movement.created}")
                        if (movement.reason.isNotBlank() && movement.reason != "null") Text(movement.reason, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
