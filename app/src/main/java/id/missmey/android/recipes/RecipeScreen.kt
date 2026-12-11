package id.missmey.android.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
fun RecipeScreen(token: String) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<RecipeData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var productId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var yieldQty by remember { mutableStateOf("1") }
    var yieldUnit by remember { mutableStateOf("pcs") }
    var notes by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var publish by remember { mutableStateOf(false) }
    var quantities by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) { runCatching { RecipeApi.load(token) } }
            result.onSuccess { data = it }.onFailure { error = it.message ?: "Buku resep belum dapat dimuat." }
            loading = false
        }
    }
    fun save() {
        val current = data ?: return
        val amounts = quantities.mapNotNull { (id, value) -> value.toDoubleOrNull()?.takeIf { it > 0 }?.let { id to it } }.toMap()
        scope.launch {
            busy = true
            message = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    RecipeApi.save(token, productId.ifBlank { null }, name.trim(), notes, yieldQty.toDoubleOrNull() ?: 0.0,
                        yieldUnit, instructions, publish, amounts)
                }
            }
            result.onSuccess { message = it; name = ""; notes = ""; instructions = ""; quantities = emptyMap(); publish = false; refresh() }
                .onFailure { error = it.message ?: "Resep belum dapat disimpan." }
            busy = false
        }
    }
    LaunchedEffect(token) { refresh() }
    val current = data
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Buku resep & HPP", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { refresh() }, enabled = !loading) { Text(if (loading) "Memuat…" else "Perbarui") }
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        if (current == null) Text("Memuat data resep…") else {
            if (current.ingredients.isEmpty()) {
                Text("Daftarkan bahan baku terlebih dahulu pada menu Stok.")
            } else {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Buat versi resep", style = MaterialTheme.typography.titleMedium)
                        Text("Produk katalog (opsional)")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = productId.isBlank(), onClick = { productId = "" })
                            Text("Resep khusus / belum ditautkan")
                        }
                        current.products.forEach { product ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = productId == product.id, onClick = { productId = product.id })
                                Text(product.name)
                            }
                        }
                        OutlinedTextField(name, { name = it }, label = { Text("Nama resep") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(yieldQty, { yieldQty = it }, label = { Text("Jumlah hasil resep") }, modifier = Modifier.fillMaxWidth())
                        Text("Satuan hasil")
                        listOf("pcs", "g", "ml", "batch").forEach { unit ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = yieldUnit == unit, onClick = { yieldUnit = unit })
                                Text(unit)
                            }
                        }
                        Text("Komposisi bahan dalam satuan dasar", style = MaterialTheme.typography.titleSmall)
                        current.ingredients.forEach { ingredient ->
                            OutlinedTextField(
                                value = quantities[ingredient.id].orEmpty(),
                                onValueChange = { quantities = quantities + (ingredient.id to it) },
                                label = { Text("${ingredient.name} (${ingredient.unit})") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(notes, { notes = it }, label = { Text("Catatan resep") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(instructions, { instructions = it }, label = { Text("Langkah pembuatan") },
                            minLines = 3, modifier = Modifier.fillMaxWidth())
                        if (current.canPublish) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = publish, onCheckedChange = { publish = it })
                                Text("Terbitkan versi resep")
                            }
                        } else {
                            Text("Resep BAKER disimpan sebagai draf dan menunggu persetujuan OWNER.", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("HPP aktual tetap dihitung dari pemakaian bahan pada batch produksi. Estimasi resep tidak menggantikan HPP aktual.", style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = { save() },
                            enabled = !busy && name.trim().length >= 2 && (yieldQty.toDoubleOrNull() ?: 0.0) > 0 &&
                                quantities.values.any { (it.toDoubleOrNull() ?: 0.0) > 0 },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Menyimpan…" else "Simpan versi resep") }
                    }
                }
            }
            Text("Riwayat resep dan versi", style = MaterialTheme.typography.titleMedium)
            if (current.recipes.isEmpty()) Text("Belum ada resep yang didokumentasikan.")
            current.recipes.forEach { recipe ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("${recipe.name} • v${recipe.version}", style = MaterialTheme.typography.titleSmall)
                        Text("${recipe.product ?: "Belum ditautkan"} • ${if (recipe.draft) "Draf" else "Diterbitkan"} • hasil ${recipe.yield} ${recipe.yieldUnit}")
                        if (current.showCosts) {
                            Text("Estimasi bahan Rp ${recipe.materialCost ?: 0} • Estimasi HPP/hasil Rp ${recipe.hpp ?: 0}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (!current.showCosts) Text("Estimasi biaya dan HPP hanya dapat dilihat OWNER.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
