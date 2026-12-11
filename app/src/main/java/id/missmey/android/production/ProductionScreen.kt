package id.missmey.android.production

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
fun ProductionScreen(token: String) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<ProductionData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedMenu by remember { mutableStateOf("") }
    var selectedKloter by remember { mutableStateOf("") }
    var batchTarget by remember { mutableStateOf("24") }
    var kloterTarget by remember { mutableStateOf("24") }
    var kloterReady by remember { mutableStateOf("13:00") }
    var finalKloter by remember { mutableStateOf(false) }
    var stopped by remember { mutableStateOf(false) }
    var ordersClosed by remember { mutableStateOf(false) }
    var nextDay by remember { mutableStateOf(true) }
    var closureMessage by remember { mutableStateOf("") }
    var outputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var wastes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var ingredientUses by remember { mutableStateOf<Map<String, Map<String, String>>>(emptyMap()) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) { runCatching { ProductionApi.load(token) } }
            result.onSuccess {
                data = it
                if (selectedMenu.isBlank()) selectedMenu = it.menus.firstOrNull()?.id.orEmpty()
                stopped = it.productionStopped
                ordersClosed = it.ordersClosed
                nextDay = it.acceptNextDay
                closureMessage = it.closureMessage.orEmpty()
                if (selectedKloter.isBlank()) selectedKloter = it.kloters.firstOrNull { k -> k.open }?.id.orEmpty()
            }.onFailure { error = it.message ?: "Data produksi belum dapat dimuat." }
            loading = false
        }
    }

    fun act(action: () -> String) {
        scope.launch {
            busy = true
            message = null
            val result = withContext(Dispatchers.IO) { runCatching(action) }
            result.onSuccess { message = it; refresh() }
                .onFailure { error = it.message ?: "Tindakan belum berhasil." }
            busy = false
        }
    }

    LaunchedEffect(token) { refresh() }
    val current = data
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Papan produksi", style = MaterialTheme.typography.titleLarge)
                Text(current?.date ?: "Memuat tanggal usaha…", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { refresh() }, enabled = !loading) { Text(if (loading) "Memuat…" else "Perbarui") }
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        if (current == null) {
            Text("Memuat data produksi…")
        } else {
            if (current.canManageOperations && current.menus.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kontrol operasional", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = stopped, onCheckedChange = { stopped = it })
                            Text("Hentikan batch produksi baru")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = ordersClosed, onCheckedChange = { ordersClosed = it })
                            Text("Tutup pesanan hari ini")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = nextDay, onCheckedChange = { nextDay = it })
                            Text("Terima pemesanan hari berikutnya")
                        }
                        OutlinedTextField(closureMessage, { closureMessage = it }, label = { Text("Pesan pelanggan (opsional)") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = { act { ProductionApi.saveOperations(token, selectedMenu, stopped, ordersClosed, nextDay, closureMessage) } },
                            enabled = !busy && selectedMenu.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan operasional") }
                    }
                }
            }

            if ((current.canManageKloter || current.canCreateKloter) && current.menus.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kloter 1 dan 2", style = MaterialTheme.typography.titleMedium)
                        current.menus.forEach { menu ->
                            Text(menu.name, style = MaterialTheme.typography.titleSmall)
                            current.kloters.filter { it.group == menu.name || it.group == menu.stockGroup }.forEach { kloter ->
                                Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Kloter ${kloter.number} • target ${kloter.target} • dibuat ${kloter.produced} • tersedia ${kloter.available}")
                                    Text("Dipesan ${kloter.reserved} • terjual ${kloter.sold} • ${kloter.status}")
                                    if (current.canManageKloter) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = { act { ProductionApi.updateKloter(token, kloter.id, isOpen = !kloter.open) } }, enabled = !busy) {
                                                Text(if (kloter.open) "Tutup" else "Buka")
                                            }
                                            TextButton(onClick = { act { ProductionApi.updateKloter(token, kloter.id, isFinal = !kloter.final) } }, enabled = !busy) {
                                                Text(if (kloter.final) "Batal terakhir" else "Jadikan terakhir")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val selected = current.menus.firstOrNull { it.id == selectedMenu } ?: current.menus.first()
                        val groupRounds = current.kloters.filter { it.group == selected.name || it.group == selected.stockGroup }
                        val nextNumber = (groupRounds.maxOfOrNull { it.number } ?: 0) + 1
                        if (current.canCreateKloter && nextNumber <= 2) {
                            Text("Tambah Kloter $nextNumber", style = MaterialTheme.typography.titleSmall)
                            current.menus.forEach { menu ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = selectedMenu == menu.id, onClick = { selectedMenu = menu.id; selectedKloter = current.kloters.firstOrNull { (it.group == menu.name || it.group == menu.stockGroup) && it.open }?.id.orEmpty() })
                                    Text(menu.name)
                                }
                            }
                            OutlinedTextField(kloterTarget, { kloterTarget = it.filter(Char::isDigit) }, label = { Text("Target roti (default 24)") })
                            OutlinedTextField(kloterReady, { kloterReady = it }, label = { Text("Perkiraan siap (WITA, HH:mm)") })
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = finalKloter, onCheckedChange = { finalKloter = it })
                                Text("Kloter terakhir hari ini")
                            }
                            Button(
                                onClick = { act { ProductionApi.createKloter(token, selectedMenu, nextNumber, kloterTarget.toIntOrNull() ?: 24, kloterReady, finalKloter) } },
                                enabled = !busy && (kloterTarget.toIntOrNull() ?: 0) > 0,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Buat kloter $nextNumber") }
                        } else {
                            Text("Kedua kloter sudah tersedia. Tambah kapasitas dengan memperbarui target kloter.")
                        }
                    }
                }
            }

            if (current.canManageProduction && current.menus.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Buat jadwal produksi", style = MaterialTheme.typography.titleMedium)
                        current.menus.forEach { menu ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selectedMenu == menu.id, onClick = { selectedMenu = menu.id })
                                Text(menu.name)
                            }
                        }
                        val menu = current.menus.firstOrNull { it.id == selectedMenu }
                        val kloterOptions = current.kloters.filter { (it.group == menu?.name || it.group == menu?.stockGroup) && it.open }
                        Text("Pilih kloter", style = MaterialTheme.typography.labelMedium)
                        kloterOptions.forEach { kloter ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selectedKloter == kloter.id, onClick = { selectedKloter = kloter.id })
                                Text("Kloter ${kloter.number} • sisa target ${(kloter.target - kloter.produced - kloter.reserved - kloter.sold).coerceAtLeast(0)}")
                            }
                        }
                        OutlinedTextField(batchTarget, { batchTarget = it.filter(Char::isDigit) }, label = { Text("Target produksi (roti)") })
                        Button(
                            onClick = { act { ProductionApi.createBatch(token, selectedMenu, selectedKloter.takeIf { id -> kloterOptions.any { it.id == id } }, batchTarget.toIntOrNull() ?: 24) } },
                            enabled = !busy && selectedMenu.isNotBlank() && (batchTarget.toIntOrNull() ?: 0) > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Buat jadwal batch") }
                    }
                }
            }

            Text("Batch produksi", style = MaterialTheme.typography.titleMedium)
            if (current.batches.isEmpty()) Text("Belum ada batch produksi untuk tanggal ini.")
            current.batches.forEach { batch ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${batch.number} • ${batch.group}", style = MaterialTheme.typography.titleSmall)
                        Text("Target ${batch.target} • status ${batch.status}")
                        if (batch.status == "PLANNED" && current.canManageProduction) {
                            Button(onClick = { act { ProductionApi.startBatch(token, batch.id) } }, enabled = !busy) {
                                Text("Mulai produksi")
                            }
                        }
                        if (batch.status == "IN_PROGRESS" && current.canManageProduction) {
                            OutlinedTextField(
                                value = outputs[batch.id].orEmpty(),
                                onValueChange = { outputs = outputs + (batch.id to it.filter(Char::isDigit)) },
                                label = { Text("Total hasil roti") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = wastes[batch.id] ?: "0",
                                onValueChange = { wastes = wastes + (batch.id to it.filter(Char::isDigit)) },
                                label = { Text("Roti gagal") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Pemakaian bahan aktual", style = MaterialTheme.typography.labelMedium)
                            current.ingredients.forEach { ingredient ->
                                OutlinedTextField(
                                    value = ingredientUses[batch.id]?.get(ingredient.id).orEmpty(),
                                    onValueChange = { old ->
                                        val map = ingredientUses[batch.id].orEmpty() + (ingredient.id to old)
                                        ingredientUses = ingredientUses + (batch.id to map)
                                    },
                                    label = { Text("${ingredient.name} (${ingredient.unit}; stok ${ingredient.stock})") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Button(
                                onClick = {
                                    val out = outputs[batch.id]?.toIntOrNull() ?: 0
                                    val waste = wastes[batch.id]?.toIntOrNull() ?: 0
                                    val uses = ingredientUses[batch.id].orEmpty().mapNotNull { (id, value) ->
                                        value.toDoubleOrNull()?.takeIf { it > 0 }?.let { id to it }
                                    }.toMap()
                                    act { ProductionApi.completeBatch(token, batch.id, out, waste, uses) }
                                },
                                enabled = !busy && (outputs[batch.id]?.toIntOrNull() ?: 0) > 0 &&
                                    (wastes[batch.id]?.toIntOrNull() ?: 0) <= (outputs[batch.id]?.toIntOrNull() ?: 0) &&
                                    ingredientUses[batch.id].orEmpty().values.any { (it.toDoubleOrNull() ?: 0.0) > 0 },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Selesaikan produksi & tambah stok roti") }
                        }
                        if (batch.status == "COMPLETED") {
                            Text("Hasil layak jual ${batch.output - batch.waste} • gagal ${batch.waste}")
                            if (current.showCosts) {
                                Text("Biaya bahan: Rp ${batch.materialCost ?: 0} • HPP/roti: Rp ${batch.hpp ?: 0}")
                            }
                        }
                    }
                }
            }
            Text("Stok bahan baku", style = MaterialTheme.typography.titleMedium)
            current.ingredients.forEach { ingredient ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ingredient.name)
                    Text("${ingredient.stock} ${ingredient.unit}")
                }
            }
            if (!current.showCosts) Text("Rincian biaya dan HPP hanya ditampilkan kepada OWNER.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
