package id.missmey.android.orders

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class OrderLine(
    val name: String,
    val quantity: Int,
    val confirmedQuantity: Int,
    val unitPrice: Long,
    val lineTotal: Long
)

data class OrderCard(
    val id: String,
    val orderNumber: String,
    val status: String,
    val customerName: String,
    val customerPhone: String,
    val submittedTime: String,
    val pickupTime: String,
    val pickupDate: String,
    val requestedTotal: Long,
    val items: List<OrderLine>
)

object OrdersApi {
    private const val API_URL = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/orders"

    fun load(token: String): List<OrderCard> {
        val connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            val json = body?.let { JSONObject(it) }
            if (status !in 200..299 || json?.optBoolean("ok") != true) {
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Daftar pesanan tidak dapat dimuat.")
            }
            val array = json.getJSONArray("orders")
            return (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val lines = item.optJSONArray("items")
                val parsedLines = (0 until (lines?.length() ?: 0)).map { lineIndex ->
                    val line = lines!!.getJSONObject(lineIndex)
                    OrderLine(
                        line.optString("name"),
                        line.optInt("quantity"),
                        line.optInt("confirmedQuantity"),
                        line.optString("unitPrice").toDoubleOrNull()?.toLong() ?: line.optDouble("unitPrice").toLong(),
                        line.optString("lineTotal").toDoubleOrNull()?.toLong() ?: line.optDouble("lineTotal").toLong()
                    )
                }
                OrderCard(
                    id = item.optString("id"),
                    orderNumber = item.optString("order_number"),
                    status = item.optString("status"),
                    customerName = item.optString("customer_name"),
                    customerPhone = item.optString("customer_phone"),
                    submittedTime = item.optString("submitted_time"),
                    pickupTime = item.optString("pickup_time"),
                    pickupDate = item.optString("pickup_date"),
                    requestedTotal = item.optString("requested_total").toDoubleOrNull()?.toLong() ?: item.optDouble("requested_total").toLong(),
                    items = parsedLines
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    fun formatRupiah(value: Long): String =
        NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }.format(value)
}
