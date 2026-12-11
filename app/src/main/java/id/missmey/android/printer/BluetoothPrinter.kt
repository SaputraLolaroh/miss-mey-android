package id.missmey.android.printer

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import java.util.UUID

/**
 * Minimal Bluetooth Classic SPP ESC/POS transport.
 * The printer must already be paired in Android system settings.
 */
object BluetoothPrinter {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @Suppress("MissingPermission")
    fun printTest(context: Context, macAddress: String) {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter
            ?: error("Perangkat ini tidak memiliki Bluetooth.")

        val device = adapter.getRemoteDevice(macAddress)
        adapter.cancelDiscovery()

        device.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
            socket.connect()
            socket.outputStream.use { output ->
                output.write(byteArrayOf(0x1B, 0x40)) // ESC @: initialize
                output.write("MISS MEY BMS\n".toByteArray(Charsets.UTF_8))
                output.write("TES PRINTER 58 MM\n".toByteArray(Charsets.UTF_8))
                output.write("\nKoneksi Bluetooth SPP berhasil.\n\n\n".toByteArray(Charsets.UTF_8))
                output.write(byteArrayOf(0x1D, 0x56, 0x00)) // GS V: full cut (if supported)
                output.flush()
            }
        }
    }
    data class ReceiptItem(val name: String, val quantity: Int, val unitPrice: Long)

    @Suppress("MissingPermission")
    fun printReceipt(
        context: Context,
        macAddress: String,
        saleNumber: String,
        items: List<ReceiptItem>,
        total: Long,
        paidAmount: Long,
        paymentMethod: String
    ) {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter ?: error("Perangkat ini tidak memiliki Bluetooth.")
        val device = adapter.getRemoteDevice(macAddress)
        adapter.cancelDiscovery()
        device.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
            socket.connect()
            socket.outputStream.use { output ->
                fun send(text: String) {
                    val safe = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                        .replace("\\p{M}+".toRegex(), "")
                        .map { if (it.code in 32..126 || it == '\n' || it == '\r') it else '?' }
                        .joinToString("")
                    output.write(safe.toByteArray(Charsets.US_ASCII))
                }
                fun line(value: String = "") { send(value + "\n") }
                val width = 32
                fun separator() = line("-".repeat(width))
                fun money(value: Long) = "Rp " + java.text.DecimalFormat("#,##0", java.text.DecimalFormatSymbols(java.util.Locale("id", "ID"))).format(value)
                output.write(byteArrayOf(0x1B, 0x40))
                output.write(byteArrayOf(0x1B, 0x61, 0x01))
                output.write(byteArrayOf(0x1B, 0x45, 0x01))
                line("MISS MEY BMS")
                output.write(byteArrayOf(0x1B, 0x45, 0x00))
                line("BUKTI PENJUALAN")
                output.write(byteArrayOf(0x1B, 0x61, 0x00))
                separator()
                line("No: $saleNumber")
                line(java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale("id", "ID")).format(java.util.Date()) + " WITA")
                separator()
                items.forEach { item ->
                    val name = item.name.uppercase(java.util.Locale("id", "ID"))
                    name.chunked(width).forEach { line(it) }
                    val lineTotal = item.unitPrice * item.quantity
                    val left = "${item.quantity} x ${money(item.unitPrice)}"
                    val right = money(lineTotal)
                    line(left.take(width - right.length) + right)
                }
                separator()
                output.write(byteArrayOf(0x1B, 0x45, 0x01))
                val totalLabel = "TOTAL"
                val totalValue = money(total)
                line(totalLabel + " ".repeat((width - totalLabel.length - totalValue.length).coerceAtLeast(1)) + totalValue)
                output.write(byteArrayOf(0x1B, 0x45, 0x00))
                line("Metode: $paymentMethod")
                line("Dibayar: " + money(paidAmount))
                line("Sisa: " + money((total - paidAmount).coerceAtLeast(0)))
                separator()
                output.write(byteArrayOf(0x1B, 0x61, 0x01))
                line("Terima kasih")
                line("Miss Mey Bakehouse")
                line()
                line()
                line()
                output.write(byteArrayOf(0x1D, 0x56, 0x00))
                output.flush()
            }
        }
    }

}
