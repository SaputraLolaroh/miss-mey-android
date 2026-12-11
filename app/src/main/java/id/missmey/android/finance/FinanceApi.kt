package id.missmey.android.finance

import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class FinanceSummary(val revenue: Long, val cogs: Long, val expenses: Long, val paid: Long, val capitalIn: Long, val capitalOut: Long)
data class FinanceLine(val title: String, val subtitle: String, val amount: Long)
data class FinanceData(val summary: FinanceSummary, val expenses: List<FinanceLine>, val capitals: List<FinanceLine>)

object FinanceApi {
    private const val API = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/finance"
    fun load(token: String): FinanceData {
        val root = request(token, null)
        val s = root.optJSONObject("summary") ?: JSONObject()
        fun money(key: String) = s.optString(key).toDoubleOrNull()?.toLong() ?: 0L
        fun lines(key: String, capital: Boolean): List<FinanceLine> {
            val array = root.optJSONArray(key) ?: JSONArray()
            return (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                if (capital) FinanceLine(
                    if (o.optString("transaction_type") == "INJECTION") "Modal masuk" else "Penarikan modal",
                    listOf(o.optString("date_label"), o.optString("payment_method"), o.optString("note")).filter { it.isNotBlank() && it != "null" }.joinToString(" • "),
                    o.optString("amount").toDoubleOrNull()?.toLong() ?: 0L
                ) else FinanceLine(
                    o.optString("category"),
                    listOf(o.optString("date_label"), o.optString("description"), o.optString("payment_method")).filter { it.isNotBlank() && it != "null" }.joinToString(" • "),
                    o.optString("amount").toDoubleOrNull()?.toLong() ?: 0L
                )
            }
        }
        return FinanceData(FinanceSummary(money("revenue"), money("cogs"), money("expenses"), money("paid"), money("capital_in"), money("capital_out")),
            lines("expenses", false), lines("capitals", true))
    }
    fun recordExpense(token: String, category: String, description: String, amount: Long, method: String): String =
        request(token, JSONObject().put("action","EXPENSE").put("category",category).put("description",description).put("amount",amount).put("paymentMethod",method)).optString("message")
    fun recordCapital(token: String, type: String, amount: Long, note: String, method: String): String =
        request(token, JSONObject().put("action","CAPITAL").put("transactionType",type).put("amount",amount).put("note",note).put("paymentMethod",method)).optString("message")

    private fun request(token: String, body: JSONObject?): JSONObject {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.requestMethod = if (body == null) "GET" else "POST"
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("Accept","application/json"); c.setRequestProperty("Authorization","Bearer $token")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type","application/json; charset=utf-8"); c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
            val status=c.responseCode; val stream=if(status in 200..299)c.inputStream else c.errorStream
            val json=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?.let{JSONObject(it)}
            if(status !in 200..299 || json?.optBoolean("ok")!=true) throw IllegalStateException(json?.optString("message")?.takeIf{it.isNotBlank()} ?: "Laporan keuangan gagal dimuat.")
            return json
        } finally { c.disconnect() }
    }
}
