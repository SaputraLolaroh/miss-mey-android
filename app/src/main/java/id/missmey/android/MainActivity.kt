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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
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
import id.missmey.android.dashboard.DashboardApi
import id.missmey.android.dashboard.DashboardSummary
import id.missmey.android.orders.OrderCard
import id.missmey.android.orders.OrdersApi
import id.missmey.android.pos.PosScreen
import id.missmey.android.production.ProductionScreen
import id.missmey.android.inventory.InventoryScreen
import id.missmey.android.recipes.RecipeScreen
import id.missmey.android.finance.FinanceScreen
import id.missmey.android.marketing.MarketingScreen
import id.missmey.android.notifications.NotificationsScreen
import id.missmey.android.menu.MenuScreen
import id.missmey.android.integrations.PosIntegrationScreen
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
    var accessToken by remember { mutableStateOf<String?>(null) }
    var checkingSession by remember { mutableStateOf(true) }
    var loginLoading by remember { mutableStateOf(false) }
    var loginMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val token = store.readToken()
        if (token != null) {
            accessToken = token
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
                            accessToken = result.token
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
            sessionToken = accessToken ?: "",
            onLogout = {
                scope.launch {
                    val token = store.readToken()
                    if (token != null) withContext(Dispatchers.IO) { AuthApi.logout(token) }
                    store.clear()
                    accessToken = null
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
    PRODUCTION("Produksi"),
    INVENTORY("Stok"),
    RECIPES("Resep"),
    FINANCE("Keuangan"),
    MARKETING("Pemasaran"),
    NOTIFICATIONS("Notifikasi"),
    MENU("Menu"),
    POS_INTEGRATIONS("Integrasi POS"),
    MORE("Lainnya")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MissMeyApp(staff: StaffProfile, sessionToken: String, onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(AppSection.DASHBOARD) }
    var printerStatus by remember { mutableStateOf("Printer belum dihubungkan") }
    var pairedPrinters by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var hasBluetoothPermission by remember { mutableStateOf(hasBluetoothConnectPermission(context)) }
    var dashboard by remember { mutableStateOf<DashboardSummary?>(null) }
    var dashboardLoading by remember { mutableStateOf(false) }
    var dashboardError by remember { mutableStateOf<String?>(null) }
    var orders by remember { mutableStateOf<List<OrderCard>>(emptyList()) }
    var orderHistory by remember { mutableStateOf<List<OrderCard>>(emptyList()) }
    var showOrderHistory by remember { mutableStateOf(false) }
    var orderHistoryLoading by remember { mutableStateOf(false) }
    var orderHistoryError by remember { mutableStateOf<String?>(null) }
    var ordersLoading by remember { mutableStateOf(false) }
    var ordersError by remember { mutableStateOf<String?>(null) }
    var orderToConfirm by remember { mutableStateOf<OrderCard?>(null) }
    var orderToReject by remember { mutableStateOf<OrderCard?>(null) }
    var orderToPay by remember { mutableStateOf<OrderCard?>(null) }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var paymentAmount by remember { mutableStateOf("") }
    var paymentReferenceInput by remember { mutableStateOf("") }
    var transferVerified by remember { mutableStateOf(false) }
    var paymentReference by remember { mutableStateOf("") }
    var rejectReason by remember { mutableStateOf("") }
    var orderActionLoading by remember { mutableStateOf(false) }
    var orderActionMessage by remember { mutableStateOf<String?>(null) }

    fun refreshDashboard() {
        scope.launch {
            dashboardLoading = true
            dashboardError = null
            val result = withContext(Dispatchers.IO) { runCatching { DashboardApi.load(sessionToken) } }
            result.onSuccess { dashboard = it }.onFailure { dashboardError = it.message ?: "Ringkasan belum dapat dimuat." }
            dashboardLoading = false
        }
    }

    fun refreshOrders() {
        if (staff.role == "BAKER") return
        scope.launch {
            ordersLoading = true
            ordersError = null
            val result = withContext(Dispatchers.IO) { runCatching { OrdersApi.load(sessionToken) } }
            result.onSuccess { orders = it }.onFailure { ordersError = it.message ?: "Daftar pesanan belum dapat dimuat." }
            ordersLoading = false
        }
    }

    fun refreshOrderHistory() {
        if (staff.role == "BAKER") return
        scope.launch {
            orderHistoryLoading = true
            orderHistoryError = null
            val result = withContext(Dispatchers.IO) { runCatching { OrdersApi.load(sessionToken, history = true) } }
            result.onSuccess { orderHistory = it }.onFailure { orderHistoryError = it.message ?: "Riwayat pesanan belum dapat dimuat." }
            orderHistoryLoading = false
        }
    }

    fun executeOrderAction(action: () -> String) {
        scope.launch {
            orderActionLoading = true
            orderActionMessage = null
            val result = withContext(Dispatchers.IO) { runCatching(action) }
            orderActionMessage = result.fold({ it }, { it.message ?: "Aksi pesanan gagal." })
            orderActionLoading = false
            if (result.isSuccess) refreshOrders()
        }
    }

    LaunchedEffect(sessionToken, staff.role) {
        refreshDashboard()
        refreshOrders()
    }

    val moreSections = AppSection.entries.filter { section ->
        when (section) {
            AppSection.PRODUCTION -> staff.role in listOf("OWNER", "BAKER", "OPERATIONS")
            AppSection.INVENTORY -> staff.role in listOf("OWNER", "OPERATIONS", "BAKER")
            AppSection.RECIPES -> staff.role in listOf("OWNER", "BAKER")
            AppSection.FINANCE -> staff.role == "OWNER"
            AppSection.MARKETING, AppSection.MENU, AppSection.POS_INTEGRATIONS -> staff.role in listOf("OWNER", "OPERATIONS")
            AppSection.NOTIFICATIONS -> true
            else -> false
        }
    }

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
                AppSection.entries.filter { section ->
                    section in listOf(AppSection.DASHBOARD, AppSection.ORDERS, AppSection.POS, AppSection.MORE) &&
                        (section !in listOf(AppSection.ORDERS, AppSection.POS) || staff.role in listOf("OWNER", "OPERATIONS"))
                }.forEach { section ->
                    val icon = when (section) {
                        AppSection.DASHBOARD -> Icons.Default.Dashboard
                        AppSection.ORDERS -> Icons.Default.ReceiptLong
                        AppSection.POS -> Icons.Default.PointOfSale
                        AppSection.PRODUCTION -> Icons.Default.Build
                        AppSection.INVENTORY -> Icons.Default.Inventory
                        AppSection.RECIPES -> Icons.Default.MenuBook
                        AppSection.FINANCE -> Icons.Default.AttachMoney
                        AppSection.MARKETING -> Icons.Default.Share
                        AppSection.NOTIFICATIONS -> Icons.Default.Notifications
                        AppSection.MENU -> Icons.Default.Menu
                        AppSection.POS_INTEGRATIONS -> Icons.Default.Sync
                        AppSection.MORE -> Icons.Default.Bluetooth
                    }
                    NavigationBarItem(
                        selected = selected == section || (section == AppSection.MORE && selected in moreSections),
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

            if (selected == AppSection.DASHBOARD) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("Ringkasan hari ini", style = MaterialTheme.typography.titleMedium)
                                    Text(dashboard?.businessDate ?: "Memuat tanggal usaha…", style = MaterialTheme.typography.bodySmall)
                                }
                                Button(onClick = { refreshDashboard() }, enabled = !dashboardLoading) {
                                    Text(if (dashboardLoading) "Memuat…" else "Perbarui")
                                }
                            }
                            if (dashboardError != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(dashboardError!!, color = MaterialTheme.colorScheme.error)
                            }
                            if (dashboard == null && dashboardLoading) {
                                Spacer(Modifier.height(12.dp))
                                androidx.compose.material3.CircularProgressIndicator()
                            }
                        }
                    }
                }
                dashboard?.let { data ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            DashboardMetric("Pesanan baru", data.pendingOrders.toString(), Modifier.weight(1f))
                            DashboardMetric("Dikonfirmasi", data.confirmedOrders.toString(), Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            DashboardMetric("Siap diambil", data.readyOrders.toString(), Modifier.weight(1f))
                            DashboardMetric("Produksi aktif", data.activeProduction.toString(), Modifier.weight(1f))
                        }
                    }
                    if (data.transactions != null && data.revenue != null) {
                        item { DashboardMetric("Transaksi hari ini", data.transactions.toString(), Modifier.fillMaxWidth()) }
                        item { DashboardMetric("Omzet tercatat", DashboardApi.formatRupiah(data.revenue), Modifier.fillMaxWidth()) }
                    }
                    item { Text("Stok menu hari ini", style = MaterialTheme.typography.titleMedium) }
                    if (data.menuItems.isEmpty()) {
                        item { Text("Menu hari ini belum dipublikasikan.") }
                    } else {
                        items(data.menuItems) { stock ->
                            Card(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stock.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${stock.available} tersedia / ${stock.planned} rencana")
                                }
                            }
                        }
                    }
                    item { Text("Produksi per kloter", style = MaterialTheme.typography.titleMedium) }
                    if (data.kloters.isEmpty()) {
                        item { Text("Data kloter belum tersedia.") }
                    } else {
                        items(data.kloters) { kloter ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("${kloter.groupName} • Kloter ${kloter.number}", style = MaterialTheme.typography.titleSmall)
                                    Text("Target ${kloter.target} • Diproduksi ${kloter.produced} • Tersedia ${kloter.available}")
                                    Text("Dipesan ${kloter.reserved} • Terjual ${kloter.sold}" + if (kloter.final) " • Kloter terakhir" else "")
                                    Text("Status: ${kloter.status}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            if (selected == AppSection.ORDERS) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(if (showOrderHistory) "Riwayat pesanan" else "Pesanan aktif", style = MaterialTheme.typography.titleMedium)
                                Text(if (showOrderHistory) "${orderHistory.size} pesanan selesai / ditolak" else "${orders.size} pesanan dalam daftar", style = MaterialTheme.typography.bodySmall)
                            }
                            Column {
                                Button(onClick = { if (showOrderHistory) refreshOrderHistory() else refreshOrders() }, enabled = if (showOrderHistory) !orderHistoryLoading else !ordersLoading) {
                                    Text(if (showOrderHistory && orderHistoryLoading || !showOrderHistory && ordersLoading) "Memuat…" else "Perbarui")
                                }
                                TextButton(onClick = { showOrderHistory = !showOrderHistory; if (showOrderHistory) refreshOrderHistory() else refreshOrders() }) {
                                    Text(if (showOrderHistory) "Lihat pesanan aktif" else "Lihat riwayat")
                                }
                            }
                        }
                    }
                }
                if (showOrderHistory && orderHistoryError != null) item { Text(orderHistoryError!!, color = MaterialTheme.colorScheme.error) }
                if (!showOrderHistory && ordersError != null) item { Text(ordersError!!, color = MaterialTheme.colorScheme.error) }
                if (orderActionMessage != null) item { Text(orderActionMessage!!, color = MaterialTheme.colorScheme.primary) }
                val visibleOrders = if (showOrderHistory) orderHistory else orders
                if (visibleOrders.isEmpty() && !(if (showOrderHistory) orderHistoryLoading else ordersLoading) && (if (showOrderHistory) orderHistoryError else ordersError) == null) {
                    item { Text(if (showOrderHistory) "Belum ada riwayat pesanan dalam 30 hari terakhir." else "Belum ada pesanan aktif untuk tanggal usaha ini.") }
                }
                items(visibleOrders, key = { it.id }) { order ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(order.orderNumber, style = MaterialTheme.typography.titleMedium)
                                Text(order.status.toOrderLabel(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(order.customerName, style = MaterialTheme.typography.titleSmall)
                            if (order.customerPhone.isNotBlank()) Text(order.customerPhone, style = MaterialTheme.typography.bodySmall)
                            Text("Masuk ${order.submittedTime} • Ambil ${order.pickupTime}", style = MaterialTheme.typography.bodySmall)
                            order.items.forEach { line ->
                                Text("• ${line.name} × ${line.quantity} (dikonfirmasi ${line.confirmedQuantity})", style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("Total permintaan: ${OrdersApi.formatRupiah(order.requestedTotal)}", style = MaterialTheme.typography.titleSmall)
                            if (order.saleId != null) {
                                Text("Pembayaran: ${OrdersApi.formatRupiah(order.paidTotal)} / ${OrdersApi.formatRupiah(order.saleTotal)}", style = MaterialTheme.typography.bodySmall)
                                if (!showOrderHistory && order.paidTotal < order.saleTotal) {
                                    TextButton(onClick = {
                                        paymentMethod = "CASH"
                                        paymentAmount = (order.saleTotal - order.paidTotal).toString()
                                        paymentReferenceInput = ""
                                        orderToPay = order
                                    }) { Text("Catat pembayaran") }
                                }
                            }
                            if (!showOrderHistory) {
                                if (order.status in listOf("SUBMITTED", "QUEUED", "REVIEWING")) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            transferVerified = false
                                            paymentReference = ""
                                            orderToConfirm = order
                                        }) { Text("Konfirmasi") }
                                        TextButton(onClick = {
                                            rejectReason = ""
                                            orderToReject = order
                                        }) { Text("Tolak") }
                                    }
                                } else if (order.status == "CONFIRMED" || order.status == "PARTIALLY_CONFIRMED") {
                                    Button(
                                        onClick = { executeOrderAction { OrdersApi.updateStatus(sessionToken, order.id, "READY") } },
                                        enabled = !orderActionLoading
                                    ) { Text("Siap diambil") }
                                } else if (order.status == "READY") {
                                    Button(
                                        onClick = { executeOrderAction { OrdersApi.updateStatus(sessionToken, order.id, "COMPLETED") } },
                                        enabled = !orderActionLoading
                                    ) { Text("Selesaikan pesanan") }
                                }
                            }
                        }
                    }
                }
            }

            if (selected == AppSection.MORE) {
                item { Text("Modul lainnya", style = MaterialTheme.typography.titleMedium) }
                items(moreSections, key = { it.name }) { section ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(section.label, style = MaterialTheme.typography.titleSmall)
                            Button(onClick = { selected = section }) { Text("Buka") }
                        }
                    }
                }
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
            } else if (selected == AppSection.POS) {
                item {
                    PosScreen(
                        token = sessionToken,
                        pairedPrinters = pairedPrinters,
                        hasBluetoothPermission = hasBluetoothPermission,
                        onRequestBluetoothPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothPermission) {
                                permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                pairedPrinters = loadPairedPrinters(context)
                            }
                        }
                    )
                }
            } else if (selected == AppSection.PRODUCTION) {
                item { ProductionScreen(sessionToken) }
            } else if (selected == AppSection.INVENTORY) {
                item { InventoryScreen(sessionToken) }
            } else if (selected == AppSection.RECIPES) {
                item { RecipeScreen(sessionToken) }
            } else if (selected == AppSection.FINANCE) {
                item { FinanceScreen(sessionToken) }
            } else if (selected == AppSection.MARKETING) {
                item { MarketingScreen(sessionToken) }
            } else if (selected == AppSection.NOTIFICATIONS) {
                item { NotificationsScreen(sessionToken) }
            } else if (selected == AppSection.MENU) {
                item { MenuScreen(sessionToken) }
            } else if (selected == AppSection.POS_INTEGRATIONS) {
                item { PosIntegrationScreen(sessionToken) }
            }
        }
    }

    if (orderToConfirm != null) {
        val order = orderToConfirm!!
        AlertDialog(
            onDismissRequest = { if (!orderActionLoading) orderToConfirm = null },
            title = { Text("Konfirmasi ${order.orderNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Konfirmasi seluruh jumlah pesanan setelah memastikan stok produksi tersedia.")
                    if (order.requiresTransferVerification) {
                        Row {
                            Checkbox(checked = transferVerified, onCheckedChange = { transferVerified = it })
                            Text("Saya sudah memeriksa mutasi rekening dan dana transfer benar-benar diterima.")
                        }
                        OutlinedTextField(
                            value = paymentReference,
                            onValueChange = { paymentReference = it },
                            label = { Text("Referensi transfer (opsional)") },
                            singleLine = true
                        )
                    } else {
                        Text("Pembayaran dilakukan saat pengambilan.")
                    }
                    Text("Total: ${OrdersApi.formatRupiah(order.requestedTotal)}")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !orderActionLoading && (!order.requiresTransferVerification || transferVerified),
                    onClick = {
                        executeOrderAction { OrdersApi.confirm(sessionToken, order.id, order.items, transferVerified, paymentReference) }
                        orderToConfirm = null
                    }
                ) { Text(if (orderActionLoading) "Memproses…" else "Konfirmasi penuh") }
            },
            dismissButton = {
                TextButton(onClick = { orderToConfirm = null }, enabled = !orderActionLoading) { Text("Batal") }
            }
        )
    }

    if (orderToPay != null) {
        val order = orderToPay!!
        AlertDialog(
            onDismissRequest = { if (!orderActionLoading) orderToPay = null },
            title = { Text("Catat pembayaran ${order.orderNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sisa pembayaran: ${OrdersApi.formatRupiah((order.saleTotal - order.paidTotal).coerceAtLeast(0L))}")
                    listOf("CASH" to "Tunai", "BANK_TRANSFER" to "Transfer bank", "QRIS" to "QRIS", "OTHER" to "Lainnya").forEach { (value, label) ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = paymentMethod == value, onClick = { paymentMethod = value })
                            Text(label)
                        }
                    }
                    OutlinedTextField(
                        value = paymentAmount,
                        onValueChange = { paymentAmount = it.filter(Char::isDigit) },
                        label = { Text("Jumlah pembayaran (Rp)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = paymentReferenceInput,
                        onValueChange = { paymentReferenceInput = it },
                        label = { Text("Referensi pembayaran (opsional)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !orderActionLoading && (paymentAmount.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        val amount = paymentAmount.toLongOrNull() ?: 0L
                        executeOrderAction { OrdersApi.recordPayment(sessionToken, order.id, paymentMethod, amount, paymentReferenceInput) }
                        orderToPay = null
                    }
                ) { Text(if (orderActionLoading) "Menyimpan…" else "Simpan pembayaran") }
            },
            dismissButton = {
                TextButton(onClick = { orderToPay = null }, enabled = !orderActionLoading) { Text("Batal") }
            }
        )
    }

    if (orderToReject != null) {
        val order = orderToReject!!
        AlertDialog(
            onDismissRequest = { if (!orderActionLoading) orderToReject = null },
            title = { Text("Tolak ${order.orderNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tuliskan alasan penolakan. Alasan akan dicatat pada pesanan.")
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Alasan penolakan") },
                        minLines = 2,
                        maxLines = 4
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !orderActionLoading && rejectReason.trim().length >= 3,
                    onClick = {
                        executeOrderAction { OrdersApi.reject(sessionToken, order.id, rejectReason.trim()) }
                        orderToReject = null
                    }
                ) { Text(if (orderActionLoading) "Memproses…" else "Tolak pesanan") }
            },
            dismissButton = {
                TextButton(onClick = { orderToReject = null }, enabled = !orderActionLoading) { Text("Batal") }
            }
        )
    }
}

private fun sectionTitle(section: AppSection): String = when (section) {
    AppSection.DASHBOARD -> "Ringkasan"
    AppSection.ORDERS -> "Pesanan dan Antrean"
    AppSection.POS -> "Kasir POS"
    AppSection.PRODUCTION -> "Produksi"
    AppSection.INVENTORY -> "Persediaan bahan"
    AppSection.RECIPES -> "Resep dan HPP"
    AppSection.FINANCE -> "Keuangan usaha"
    AppSection.MARKETING -> "Pemasaran"
    AppSection.NOTIFICATIONS -> "Notifikasi"
    AppSection.MENU -> "Menu harian"
    AppSection.POS_INTEGRATIONS -> "Integrasi POS"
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


@Composable
private fun DashboardMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}


private fun String.toOrderLabel(): String = when (this) {
    "SUBMITTED", "QUEUED" -> "Menunggu diproses"
    "REVIEWING" -> "Sedang diperiksa"
    "CONFIRMED" -> "Dikonfirmasi"
    "PARTIALLY_CONFIRMED" -> "Dikonfirmasi sebagian"
    "READY" -> "Siap diambil"
    else -> this
}
