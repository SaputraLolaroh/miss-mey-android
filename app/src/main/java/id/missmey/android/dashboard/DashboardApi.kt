package id.missmey.android.dashboard

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class DashboardSummary(
    val businessDate: String,
    val pendingOrders: Int,
    val confirmedOrders: Int,
    val readyOrders: Int,
    val plannedProduction: Int,
    val activeProduction: Int,
    val completedProduction: Int,
    val menuItems: List<MenuStock>,
    val kloters: List<KloterStock>,
    val transactions: Int?,
    val revenue: Long?
)

data class MenuStock(
    val name: String,
    val planned: Int,
    val available: Int
)

data class KloterStock(
    val groupName: String,
    val number: Int,
    val target: Int,
    val produced: Int,
    val available: Int,
    val reserved: Int,
    val sold: Int,
    val final: Boolean,
    val status: String
)

object DashboardApi {
    private const val API_URL = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/dashboard"

    fun load(token: String): DashboardSummary {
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
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Ringkasan tidak dapat dimuat.")
            }

            val orders = json.getJSONObject("orders")
            val production = json.getJSONObject("production")
            val menu = json.optJSONArray("menu")
            val menuItems = (0 until (menu?.length() ?: 0)).map { index ->
                val item = menu!!.getJSONObject(index)
                MenuStock(item.optString("display_name"), item.optInt("planned_quantity"), item.optInt("available_quantity"))
            }
            val kloterArray = json.optJSONArray("kloters")
            val kloters = (0 until (kloterArray?.length() ?: 0)).map { index ->
                val item = kloterArray!!.getJSONObject(index)
                KloterStock(
                    item.optString("display_name"),
                    item.optInt("kloter_number"),
                    item.optInt("target_quantity"),
                    item.optInt("produced_quantity"),
                    item.optInt("available_quantity"),
                    item.optInt("reserved_quantity"),
                    item.optInt("sold_quantity"),
                    item.optBoolean("is_final"),
                    item.optString("status")
                )
            }
            val sales = json.optJSONObject("sales")
            return DashboardSummary(
                businessDate = json.optString("businessDate"),
                pendingOrders = orders.optInt("pending"),
                confirmedOrders = orders.optInt("confirmed"),
                readyOrders = orders.optInt("ready"),
                plannedProduction = production.optInt("planned"),
                activeProduction = production.optInt("inProgress"),
                completedProduction = production.optInt("completed"),
                menuItems = menuItems,
                kloters = kloters,
                transactions = if (sales == null) null else sales.optInt("transactions"),
                revenue = if (sales == null) null else sales.optString("revenue").toLongOrNull()
            )
        } finally {
            connection.disconnect()
        }
    }

    fun formatRupiah(value: Long): String =
        NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }.format(value)
}
