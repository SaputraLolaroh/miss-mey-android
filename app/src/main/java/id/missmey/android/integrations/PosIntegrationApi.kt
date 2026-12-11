package id.missmey.android.integrations

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class PosIntegration(val id:String,val name:String,val method:String,val active:Boolean)
data class PosProduct(val id:String,val name:String)
data class PosMapping(val id:String,val integrationId:String,val externalKey:String,val productName:String,val variant:String)
data class PosSyncLog(val provider:String,val status:String,val imported:Int,val skipped:Int,val error:String,val started:String)
data class PosIntegrationData(val integrations:List<PosIntegration>,val products:List<PosProduct>,val mappings:List<PosMapping>,val logs:List<PosSyncLog>)
data class ExternalPosItem(val productKey:String,val quantity:Int,val unitPrice:Long)
data class ExternalPosTransaction(val externalId:String,val occurredAt:String?,val paymentMethod:String?,val paymentAmount:Long,val paymentReference:String,val items:List<ExternalPosItem>)

object PosIntegrationApi {
    private const val API="https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/pos-integrations"
    fun load(token:String):PosIntegrationData {
        val root=request(token,null)
        fun array(name:String)=root.optJSONArray(name)?:JSONArray()
        val integrations=(0 until array("integrations").length()).map{i->val o=array("integrations").getJSONObject(i);PosIntegration(o.optString("id"),o.optString("provider_name"),o.optString("integration_method"),o.optBoolean("is_active"))}
        val products=(0 until array("products").length()).map{i->val o=array("products").getJSONObject(i);PosProduct(o.optString("id"),o.optString("name"))}
        val mappings=(0 until array("mappings").length()).map{i->val o=array("mappings").getJSONObject(i);PosMapping(o.optString("id"),o.optString("integration_id"),o.optString("external_product_key"),o.optString("product_name"),o.optJSONObject("variant_match")?.toString()?: "{}")}
        val logs=(0 until array("logs").length()).map{i->val o=array("logs").getJSONObject(i);PosSyncLog(o.optString("provider_name"),o.optString("status"),o.optInt("imported_count"),o.optInt("skipped_count"),o.optString("error_summary"),o.optString("started_at"))}
        return PosIntegrationData(integrations,products,mappings,logs)
    }
    fun create(token:String,name:String,method:String,location:String):JSONObject =
        request(token,JSONObject().put("action","CREATE").put("providerName",name).put("integrationMethod",method).put("externalLocationId",location))
    fun map(token:String,integrationId:String,externalKey:String,productId:String,variantJson:String):String {
        val variant=JSONObject(variantJson.ifBlank{"{}"})
        return request(token,JSONObject().put("action","MAP").put("integrationId",integrationId)
            .put("externalProductKey",externalKey).put("productId",productId).put("variantMatch",variant)).optString("message")
    }
    fun import(token:String,integrationId:String,transactions:List<ExternalPosTransaction>):JSONObject {
        val tx=JSONArray()
        transactions.forEach{t->
            val items=JSONArray()
            t.items.forEach{i->items.put(JSONObject().put("productKey",i.productKey).put("quantity",i.quantity).put("unitPrice",i.unitPrice))}
            val row=JSONObject().put("externalTransactionId",t.externalId).put("paymentAmount",t.paymentAmount)
                .put("paymentReference",t.paymentReference).put("items",items)
            t.occurredAt?.let{row.put("occurredAt",it)}
            t.paymentMethod?.let{row.put("paymentMethod",it)}
            tx.put(row)
        }
        return request(token,JSONObject().put("action","IMPORT").put("integrationId",integrationId).put("transactions",tx))
    }
    private fun request(token:String,body:JSONObject?):JSONObject {
        val c=URL(API).openConnection() as HttpURLConnection
        try{
            c.requestMethod=if(body==null)"GET" else "POST";c.connectTimeout=20000;c.readTimeout=30000
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer $token")
            if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
            val status=c.responseCode;val stream=if(status in 200..299)c.inputStream else c.errorStream
            val json=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?.let{JSONObject(it)}
            if(status !in 200..299||json?.optBoolean("ok")!=true)throw IllegalStateException(json?.optString("message")?.takeIf{it.isNotBlank()}?:"Integrasi POS gagal.")
            return json
        }finally{c.disconnect()}
    }
}
