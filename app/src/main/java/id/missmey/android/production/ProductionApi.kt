package id.missmey.android.production

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ProductionMenuItem(val id: String, val name: String, val productId: String, val stockGroup: String)
data class ProductionIngredient(val id: String, val name: String, val unit: String, val stock: Double)
data class ProductionKloter(
    val id: String, val group: String, val number: Int, val target: Int,
    val produced: Int, val available: Int, val reserved: Int, val sold: Int,
    val final: Boolean, val open: Boolean, val status: String, val readyTime: String?
)
data class ProductionBatch(
    val id: String, val number: String, val group: String, val target: Int,
    val output: Int, val waste: Int, val status: String, val kloter: Int?,
    val materialCost: Long?, val hpp: Long?
)
data class ProductionData(
    val date: String,
    val menus: List<ProductionMenuItem>,
    val ingredients: List<ProductionIngredient>,
    val kloters: List<ProductionKloter>,
    val batches: List<ProductionBatch>,
    val productionStopped: Boolean,
    val ordersClosed: Boolean,
    val acceptNextDay: Boolean,
    val closureMessage: String?,
    val canManageProduction: Boolean,
    val canManageKloter: Boolean,
    val canCreateKloter: Boolean,
    val canManageOperations: Boolean,
    val showCosts: Boolean
)

object ProductionApi {
    private const val BASE = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/production"

    fun load(token: String): ProductionData {
        val root = request("$BASE", "GET", token)
        fun arr(name: String) = root.optJSONArray(name) ?: JSONArray()
        val menus = (0 until arr("menuItems").length()).map { i ->
            val o = arr("menuItems").getJSONObject(i)
            ProductionMenuItem(o.optString("id"), o.optString("display_name"), o.optString("product_id"), o.optString("stock_group_key"))
        }
        val ingredients = (0 until arr("ingredients").length()).map { i ->
            val o = arr("ingredients").getJSONObject(i)
            ProductionIngredient(o.optString("id"), o.optString("name"), o.optString("base_unit"),
                o.optString("stock_base").toDoubleOrNull() ?: 0.0)
        }
        val kloters = (0 until arr("kloters").length()).map { i ->
            val o = arr("kloters").getJSONObject(i)
            ProductionKloter(o.optString("id"), o.optString("display_name"), o.optInt("kloter_number"),
                o.optInt("target_quantity"), o.optInt("produced_quantity"), o.optInt("available_quantity"),
                o.optInt("reserved_quantity"), o.optInt("sold_quantity"), o.optBoolean("is_final"),
                o.optBoolean("is_open"), o.optString("status"), o.optString("estimated_ready_time").takeIf { it.isNotBlank() && it != "null" })
        }
        val batches = (0 until arr("batches").length()).map { i ->
            val o = arr("batches").getJSONObject(i)
            ProductionBatch(o.optString("id"), o.optString("batch_number"), o.optString("display_name"),
                o.optString("planned_quantity").toDoubleOrNull()?.toInt() ?: 0,
                o.optString("actual_output").toDoubleOrNull()?.toInt() ?: 0,
                o.optString("waste_quantity").toDoubleOrNull()?.toInt() ?: 0,
                o.optString("status"), if (o.isNull("kloter_number")) null else o.optInt("kloter_number"),
                o.optString("total_material_cost").toDoubleOrNull()?.toLong(),
                o.optString("hpp_per_unit").toDoubleOrNull()?.toLong())
        }
        val ops = root.optJSONObject("operations")
        return ProductionData(root.optString("date"), menus, ingredients, kloters, batches,
            ops?.optBoolean("production_stopped") ?: false,
            ops?.optBoolean("orders_closed") ?: false,
            ops?.optBoolean("accept_next_day_bookings") ?: true,
            ops?.optString("closure_message")?.takeIf { it.isNotBlank() && it != "null" },
            root.optBoolean("canManageProduction"), root.optBoolean("canManageKloter"),
            root.optBoolean("canCreateKloter"), root.optBoolean("canManageOperations"), root.optBoolean("showCosts"))
    }

    fun createBatch(token: String, itemId: String, kloterId: String?, quantity: Int): String {
        val body = JSONObject().put("action", "CREATE_BATCH").put("dailyMenuItemId", itemId)
            .put("plannedQuantity", quantity).put("recipeVersionId", JSONObject.NULL)
            .put("kloterId", kloterId ?: JSONObject.NULL)
        return request(BASE, "POST", token, body).optString("message")
    }

    fun createKloter(token: String, itemId: String, number: Int, target: Int, ready: String, final: Boolean): String {
        val body = JSONObject().put("action", "CREATE_KLOTER").put("dailyMenuItemId", itemId)
            .put("kloterNumber", number).put("targetQuantity", target).put("isFinal", final)
            .put("estimatedReadyTime", ready.ifBlank { JSONObject.NULL })
        return request(BASE, "POST", token, body).optString("message")
    }

    fun updateKloter(token: String, id: String, isOpen: Boolean? = null, isFinal: Boolean? = null, target: Int? = null): String {
        val body = JSONObject().put("action", "UPDATE_KLOTER").put("kloterId", id)
        isOpen?.let { body.put("isOpen", it) }
        isFinal?.let { body.put("isFinal", it) }
        target?.let { body.put("targetQuantity", it) }
        return request(BASE, "POST", token, body).optString("message")
    }

    fun saveOperations(token: String, itemId: String, stopped: Boolean, closed: Boolean, nextDay: Boolean, message: String): String {
        val body = JSONObject().put("action", "OPERATIONS").put("dailyMenuItemId", itemId)
            .put("productionStopped", stopped).put("ordersClosed", closed)
            .put("acceptNextDayBookings", nextDay).put("closureMessage", message)
        return request(BASE, "POST", token, body).optString("message")
    }

    fun startBatch(token: String, id: String): String =
        request(BASE, "POST", token, JSONObject().put("action", "START_BATCH").put("batchId", id)).optString("message")

    fun completeBatch(token: String, id: String, output: Int, waste: Int, ingredients: Map<String, Double>): String {
        val lines = JSONArray()
        ingredients.filterValues { it > 0 }.forEach { (ingredientId, qty) ->
            lines.put(JSONObject().put("ingredientId", ingredientId).put("actualQuantityBase", qty))
        }
        val body = JSONObject().put("action", "COMPLETE_BATCH").put("batchId", id)
            .put("actualOutput", output).put("wasteQuantity", waste)
            .put("laborCost", 0).put("overheadCost", 0).put("ingredients", lines)
        return request(BASE, "POST", token, body).optString("message")
    }

    private fun request(url: String, method: String, token: String, body: JSONObject? = null): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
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
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Permintaan produksi gagal.")
            }
            return json
        } finally { connection.disconnect() }
    }
}
