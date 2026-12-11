package id.missmey.android.orders

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class OrderLine(
    val id: String,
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
    val customerNote: String,
    val requestedTotal: Long,
    val saleId: String?,
    val saleTotal: Long,
    val paidTotal: Long,
    val requiresTransferVerification: Boolean,
    val items: List<OrderLine>
)

object OrdersApi {
    private const val API_URL = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/orders"

    fun load(token: String, history: Boolean = false): List<OrderCard> {
        val url = if (history) "$API_URL?history=true" else API_URL
        val json = request(url, "GET", token)
        val array = json.getJSONArray("orders")
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val lines = item.optJSONArray("items")
            val parsedLines = (0 until (lines?.length() ?: 0)).map { lineIndex ->
                val line = lines!!.getJSONObject(lineIndex)
                OrderLine(
                    id = line.optString("id"),
                    name = line.optString("name"),
                    quantity = line.optInt("quantity"),
                    confirmedQuantity = line.optInt("confirmedQuantity"),
                    unitPrice = line.optString("unitPrice").toDoubleOrNull()?.toLong() ?: line.optDouble("unitPrice").toLong(),
                    lineTotal = line.optString("lineTotal").toDoubleOrNull()?.toLong() ?: line.optDouble("lineTotal").toLong()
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
                customerNote = item.optString("customer_note"),
                requestedTotal = item.optString("requested_total").toDoubleOrNull()?.toLong() ?: item.optDouble("requested_total").toLong(),
                saleId = item.optString("sale_id").takeIf { it.isNotBlank() && it != "null" },
                saleTotal = item.optString("sale_total").toDoubleOrNull()?.toLong() ?: 0L,
                paidTotal = item.optString("paid_total").toDoubleOrNull()?.toLong() ?: 0L,
                requiresTransferVerification = item.optBoolean("requires_transfer_verification"),
                items = parsedLines
            )
        }
    }

    fun confirm(
        token: String,
        orderId: String,
        lines: List<OrderLine>,
        paymentVerified: Boolean,
        paymentReference: String
    ): String {
        val items = JSONArray()
        lines.forEach { line ->
            items.put(JSONObject()
                .put("orderItemId", line.id)
                .put("confirmedQuantity", line.quantity))
        }
        val body = JSONObject()
            .put("items", items)
            .put("paymentVerified", paymentVerified)
            .put("paymentReference", paymentReference)
        return request("$API_URL/$orderId/confirm", "POST", token, body).optString("message", "Pesanan dikonfirmasi.")
    }

    fun reject(token: String, orderId: String, reason: String): String =
        request("$API_URL/$orderId/reject", "POST", token, JSONObject().put("reason", reason))
            .optString("message", "Pesanan ditolak.")

    fun updateStatus(token: String, orderId: String, action: String): String =
        request("$API_URL/$orderId/status", "POST", token, JSONObject().put("action", action))
            .optString("message", "Status pesanan diperbarui.")

    fun recordPayment(token: String, orderId: String, method: String, amount: Long, reference: String): String =
        request("$API_URL/$orderId/payment", "POST", token,
            JSONObject().put("method", method).put("amount", amount).put("reference", reference))
            .optString("message", "Pembayaran dicatat.")

    private fun request(url: String, method: String, token: String, body: JSONObject? = null): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            val json = text?.let { JSONObject(it) }
            if (status !in 200..299 || json?.optBoolean("ok") != true) {
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Permintaan belum dapat diproses.")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    fun formatRupiah(value: Long): String =
        NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }.format(value)
}
