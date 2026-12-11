package id.missmey.android.recipes

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RecipeProduct(val id: String, val name: String)
data class RecipeIngredient(val id: String, val name: String, val unit: String)
data class RecipeVersion(
    val id: String, val name: String, val product: String?, val version: Int,
    val draft: Boolean, val yield: String, val yieldUnit: String,
    val materialCost: Long?, val hpp: Long?
)
data class RecipeData(
    val products: List<RecipeProduct>, val ingredients: List<RecipeIngredient>,
    val recipes: List<RecipeVersion>, val showCosts: Boolean, val canPublish: Boolean
)

object RecipeApi {
    private const val API = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/recipes"

    fun load(token: String): RecipeData {
        val root = request(token, null)
        val productJson = root.optJSONArray("products") ?: JSONArray()
        val products = (0 until productJson.length()).map { i ->
            val o = productJson.getJSONObject(i); RecipeProduct(o.optString("id"), o.optString("name"))
        }
        val ingredientJson = root.optJSONArray("ingredients") ?: JSONArray()
        val ingredients = (0 until ingredientJson.length()).map { i ->
            val o = ingredientJson.getJSONObject(i); RecipeIngredient(o.optString("id"), o.optString("name"), o.optString("base_unit"))
        }
        val recipeJson = root.optJSONArray("recipes") ?: JSONArray()
        val recipes = (0 until recipeJson.length()).map { i ->
            val o = recipeJson.getJSONObject(i)
            RecipeVersion(o.optString("id"), o.optString("name"), o.optString("product_name").takeIf { it.isNotBlank() && it != "null" },
                o.optInt("version_no"), o.optBoolean("is_draft"), o.optString("yield_quantity"), o.optString("yield_unit"),
                o.optString("estimated_material_cost").toDoubleOrNull()?.toLong(),
                o.optString("estimated_hpp_per_unit").toDoubleOrNull()?.toLong())
        }
        return RecipeData(products, ingredients, recipes, root.optBoolean("showCosts"), root.optBoolean("canPublish"))
    }

    fun save(token: String, productId: String?, name: String, notes: String, yield: Double, unit: String,
             instructions: String, publish: Boolean, ingredientQuantities: Map<String, Double>): String {
        val lines = JSONArray()
        ingredientQuantities.filterValues { it > 0 }.forEach { (id, qty) ->
            lines.put(JSONObject().put("ingredientId", id).put("quantityBase", qty).put("notes", ""))
        }
        val body = JSONObject().put("productId", productId ?: JSONObject.NULL).put("name", name)
            .put("notes", notes).put("yieldQuantity", yield).put("yieldUnit", unit)
            .put("instructions", instructions).put("publish", publish).put("ingredients", lines)
        return request(token, body).optString("message", "Resep berhasil disimpan.")
    }

    private fun request(token: String, body: JSONObject?): JSONObject {
        val connection = URL(API).openConnection() as HttpURLConnection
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
                throw IllegalStateException(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Permintaan resep gagal.")
            }
            return json
        } finally { connection.disconnect() }
    }
}
