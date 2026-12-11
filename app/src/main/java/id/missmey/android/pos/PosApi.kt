package id.missmey.android.pos

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class PosMenuItem(
    val id: String,
    val name: String,
    val price: Long,
    val available: Int,
    val stockGroup: String
)

data class CashSessionInfo(
    val openingBalance: Long,
    val openedTime: String
)

data class PosData(
    val menu: List<PosMenuItem>,
    val cashSession: CashSessionInfo?
)

data class SaleReceipt(
    val saleNumber: String,
    val total: Long,
    val message: String
)

object PosApi {
    private const val API_URL = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/pos"

    fun load(token: String): PosData {
        val json = request(API_URL, "GET", token)
        val array = json.optJSONArray("menu")
        val menu = (0 until (array?.length() ?: 0)).map { index ->
            val item = array!!.getJSONObject(index)
            PosMenuItem(
                id = item.optString("id"),
                name = item.optString("display_name"),
                price = item.optString("price").toDoubleOrNull()?.toLong() ?: 0L,
                available = item.optInt("available_quantity"),
                stockGroup = item.optString("stock_group_key")
            )
        }
        val session = json.optJSONObject("cashSession")
        return PosData(
            menu = menu,
            cashSession = session?.let {
                CashSessionInfo(
                    openingBalance = it.optString("opening_balance").toDoubleOrNull()?.toLong() ?: 0L,
                    openedTime = it.optString("opened_time")
                )
            }
        )
    }

    fun createSale(
        token: String,
        cart: Map<String, Int>,
        paymentMethod: String?,
        paymentAmount: Long,
        paymentReference: String
    ): SaleReceipt {
        val items = JSONArray()
        cart.forEach { (id, quantity) ->
            items.put(JSONObject().put("menuItemId", id).put("quantity", quantity))
        }
        val body = JSONObject()
            .put("items", items)
            .put("paymentAmount", paymentAmount)
            .put("paymentReference", paymentReference)
        if (paymentMethod != null) body.put("paymentMethod", paymentMethod)
        val json = request(API_URL, "POST", token, body)
        val sale = json.optJSONObject("sale")
        return SaleReceipt(
            saleNumber = sale?.optString("sale_number") ?: "Penjualan tercatat",
            total = (sale?.optString("sale_total") ?: sale?.optString("total"))?.toDoubleOrNull()?.toLong() ?: 0L,
            message = json.optString("message", "Penjualan berhasil dicatat.")
        )
    }

    fun openCashSession(token: String, openingBalance: Long): String =
        request("https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/cash/session", "POST", token,
            JSONObject().put("action", "OPEN").put("openingBalance", openingBalance))
            .optString("message", "Sesi kas dibuka.")

    fun closeCashSession(token: String, actualCash: Long): String =
        request("https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/cash/session", "POST", token,
            JSONObject().put("action", "CLOSE").put("actualCash", actualCash))
            .optString("message", "Sesi kas ditutup.")

    fun recordCashMovement(token: String, type: String, amount: Long, reason: String): String =
        request("https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/cash/movement", "POST", token,
            JSONObject().put("movementType", type).put("amount", amount).put("reason", reason))
            .optString("message", "Mutasi kas dicatat.")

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
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Kasir belum dapat diproses.")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    fun formatRupiah(value: Long): String =
        NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }.format(value)
}
