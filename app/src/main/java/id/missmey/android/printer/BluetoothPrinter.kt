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
}
