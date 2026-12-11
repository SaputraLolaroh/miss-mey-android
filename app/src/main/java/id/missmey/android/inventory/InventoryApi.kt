package id.missmey.android.inventory

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class IngredientStock(
    val id: String, val name: String, val baseUnit: String, val purchaseUnit: String,
    val conversion: Double, val reorderLevel: Double, val stock: Double, val averageCost: Double?
)
data class StockMovement(
    val id: String, val ingredient: String, val type: String, val quantity: Double,
    val reason: String, val created: String
)
data class InventoryData(val ingredients: List<IngredientStock>, val movements: List<StockMovement>, val canManage: Boolean, val showCosts: Boolean)

object InventoryApi {
    private const val URL_API = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/inventory"

    fun load(token: String): InventoryData {
        val root = request(token, null)
        val ingredientsJson = root.optJSONArray("ingredients") ?: JSONArray()
        val ingredients = (0 until ingredientsJson.length()).map { i ->
            val o = ingredientsJson.getJSONObject(i)
            IngredientStock(o.optString("id"), o.optString("name"), o.optString("base_unit"),
                o.optString("purchase_unit"), o.optString("conversion_to_base").toDoubleOrNull() ?: 1.0,
                o.optString("reorder_level").toDoubleOrNull() ?: 0.0,
                o.optString("stock_base").toDoubleOrNull() ?: 0.0,
                o.optString("average_unit_cost").toDoubleOrNull())
        }
        val movementsJson = root.optJSONArray("movements") ?: JSONArray()
        val movements = (0 until movementsJson.length()).map { i ->
            val o = movementsJson.getJSONObject(i)
            StockMovement(o.optString("id"), o.optString("ingredient_name"), o.optString("movement_type"),
                o.optString("quantity_base").toDoubleOrNull() ?: 0.0,
                o.optString("reason"), o.optString("created_time"))
        }
        return InventoryData(ingredients, movements, root.optBoolean("canManage"), root.optBoolean("showCosts"))
    }

    fun createIngredient(token: String, name: String, baseUnit: String, purchaseUnit: String, conversion: Double, reorder: Double): String =
        post(token, JSONObject().put("action", "CREATE_INGREDIENT").put("name", name).put("baseUnit", baseUnit)
            .put("purchaseUnit", purchaseUnit).put("conversionToBase", conversion).put("reorderLevel", reorder)).optString("message")

    fun purchase(token: String, ingredientId: String, quantity: Double, unitCost: Long, supplier: String, invoice: String, notes: String): String {
        val items = JSONArray().put(JSONObject().put("ingredientId", ingredientId)
            .put("quantityPurchase", quantity).put("unitCostPurchase", unitCost))
        return post(token, JSONObject().put("action", "PURCHASE").put("supplierName", supplier)
            .put("invoiceNumber", invoice).put("notes", notes).put("paymentMethod", "CASH").put("items", items)).optString("message")
    }

    fun adjust(token: String, ingredientId: String, delta: Double, reason: String): String =
        post(token, JSONObject().put("action", "ADJUST").put("ingredientId", ingredientId)
            .put("deltaBase", delta).put("reason", reason)).optString("message")

    private fun post(token: String, body: JSONObject) = request(token, body)

    private fun request(token: String, body: JSONObject?): JSONObject {
        val connection = URL(URL_API).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            val json = text?.let { JSONObject(it) }
            if (status !in 200..299 || json?.optBoolean("ok") != true) {
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Permintaan persediaan gagal.")
            }
            return json
        } finally { connection.disconnect() }
    }
}
