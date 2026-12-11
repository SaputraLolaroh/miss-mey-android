package id.missmey.android

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.missmey.android.printer.BluetoothPrinter
import id.missmey.android.auth.AuthApi
import id.missmey.android.auth.AuthResult
import id.missmey.android.auth.AuthStore
import id.missmey.android.auth.LoginScreen
import id.missmey.android.auth.StaffProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                MissMeyRoot()
            }
        }
    }
}

@Composable
private fun MissMeyRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { AuthStore(context) }
    var staff by remember { mutableStateOf<StaffProfile?>(null) }
    var checkingSession by remember { mutableStateOf(true) }
    var loginLoading by remember { mutableStateOf(false) }
    var loginMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val token = store.readToken()
        if (token != null) {
            staff = withContext(Dispatchers.IO) { runCatching { AuthApi.currentStaff(token) }.getOrNull() }
            if (staff == null) store.clear()
        }
        checkingSession = false
    }

    when {
        checkingSession -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            androidx.compose.material3.CircularProgressIndicator()
            Text("Memeriksa sesi staf…")
        }
        staff == null -> LoginScreen(
            loading = loginLoading,
            message = loginMessage,
            onLogin = { username, password ->
                scope.launch {
                    loginLoading = true
                    loginMessage = null
                    val result = withContext(Dispatchers.IO) {
                        runCatching { AuthApi.login(username, password) }
                            .getOrElse { AuthResult.Failure("Koneksi gagal: " + (it.message ?: "coba lagi")) }
                    }
                    when (result) {
                        is AuthResult.Success -> {
                            store.saveToken(result.token)
                            staff = result.staff
                        }
                        is AuthResult.Failure -> loginMessage = result.message
                        is AuthResult.PasswordChangeRequired -> {
                            loginMessage = result.message
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.url)))
                            }
                        }
                    }
                    loginLoading = false
                }
            }
        )
        else -> MissMeyApp(
            staff = staff!!,
            onLogout = {
                scope.launch {
                    val token = store.readToken()
                    if (token != null) withContext(Dispatchers.IO) { AuthApi.logout(token) }
                    store.clear()
                    staff = null
                    loginMessage = null
                }
            }
        )
    }
}

private enum class AppSection(val label: String) {
    DASHBOARD("Ringkasan"),
    ORDERS("Pesanan"),
    POS("Kasir"),
    MORE("Lainnya")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MissMeyApp(staff: StaffProfile, onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(AppSection.DASHBOARD) }
    var printerStatus by remember { mutableStateOf("Printer belum dihubungkan") }
    var pairedPrinters by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var hasBluetoothPermission by remember { mutableStateOf(hasBluetoothConnectPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBluetoothPermission = granted
        if (granted) pairedPrinters = loadPairedPrinters(context)
        else printerStatus = "Izin Bluetooth diperlukan untuk memilih printer."
    }

    LaunchedEffect(hasBluetoothPermission) {
        if (hasBluetoothPermission) pairedPrinters = loadPairedPrinters(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Miss Mey")
                        Text("Sistem Manajemen Bakehouse", style = MaterialTheme.typography.labelSmall)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                AppSection.entries.forEach { section ->
                    val icon = when (section) {
                        AppSection.DASHBOARD -> Icons.Default.Dashboard
                        AppSection.ORDERS -> Icons.Default.ReceiptLong
                        AppSection.POS -> Icons.Default.PointOfSale
                        AppSection.MORE -> Icons.Default.Bluetooth
                    }
                    NavigationBarItem(
                        selected = selected == section,
                        onClick = { selected = section },
                        icon = { androidx.compose.material3.Icon(icon, contentDescription = null) },
                        label = { Text(section.label) }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(sectionTitle(selected), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Aplikasi Android resmi pendamping website Miss Mey BMS.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(staff.displayName, style = MaterialTheme.typography.titleSmall)
                            Text("${staff.role} • @${staff.username}", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = onLogout) { Text("Keluar") }
                    }
                }
            }

            if (selected == AppSection.MORE) {
                item {
                    Text("Printer Bluetooth", style = MaterialTheme.typography.titleMedium)
                    Text(printerStatus, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothPermission) {
                            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            pairedPrinters = loadPairedPrinters(context)
                        }
                    }) {
                        Text("Muat perangkat yang sudah dipasangkan")
                    }
                }
                items(pairedPrinters) { device ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(device.first, style = MaterialTheme.typography.titleSmall)
                                Text(device.second, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(onClick = {
                                scope.launch {
                                    printerStatus = "Menghubungkan ke ${device.first}..."
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            BluetoothPrinter.printTest(context, device.second)
                                        }
                                    }
                                    printerStatus = result.fold(
                                        onSuccess = { "Tes cetak terkirim ke ${device.first}." },
                                        onFailure = { "Gagal: ${it.message ?: "koneksi printer"}" }
                                    )
                                }
                            }) {
                                Text("Tes")
                            }
                        }
                    }
                }
                item {
                    Text(
                        "Pasangkan printer terlebih dahulu melalui Pengaturan Bluetooth Android. " +
                            "Versi awal menggunakan Bluetooth Classic SPP dan printer ESC/POS.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                item {
                    Text(
                        when (selected) {
                            AppSection.DASHBOARD -> "Ringkasan usaha akan menampilkan penjualan, pesanan, produksi, dan stok setelah API website terintegrasi."
                            AppSection.ORDERS -> "Daftar pesanan, antrean, pembayaran, dan status pengambilan akan terhubung ke backend website."
                            AppSection.POS -> "Kasir, transaksi, pembayaran, sesi kas, dan cetak struk akan dibangun pada modul POS."
                            AppSection.MORE -> ""
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                item {
                    Text(
                        "Status integrasi: fondasi aplikasi. Fitur operasional belum diaktifkan sebelum API yang aman tersedia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

private fun sectionTitle(section: AppSection): String = when (section) {
    AppSection.DASHBOARD -> "Ringkasan"
    AppSection.ORDERS -> "Pesanan dan Antrean"
    AppSection.POS -> "Kasir POS"
    AppSection.MORE -> "Pengaturan dan Printer"
}

private fun hasBluetoothConnectPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

@Suppress("MissingPermission")
private fun loadPairedPrinters(context: Context): List<Pair<String, String>> {
    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    val adapter: BluetoothAdapter = manager.adapter ?: return emptyList()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothConnectPermission(context)) {
        return emptyList()
    }
    return adapter.bondedDevices
        .map { device -> (device.name ?: "Perangkat Bluetooth") to device.address }
        .sortedBy { it.first.lowercase() }
}
