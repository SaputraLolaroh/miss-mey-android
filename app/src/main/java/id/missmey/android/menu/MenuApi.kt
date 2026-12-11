package id.missmey.android.menu

import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class DailyMenuItem(val name:String,val group:String,val price:Long,val planned:Int,val available:Int,val availableNow:Boolean)
data class DailyMenuData(val date:String,val status:String?,val items:List<DailyMenuItem>,val canPublish:Boolean)

object MenuApi {
    private const val API="https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/menu"
    fun load(token:String,date:String):DailyMenuData {
        val root=request(token,null,date)
        val arr=root.optJSONArray("items")?:JSONArray()
        val items=(0 until arr.length()).map{i->
            val o=arr.getJSONObject(i)
            DailyMenuItem(o.optString("display_name"),o.optString("stock_group_key"),
                o.optString("price").toDoubleOrNull()?.toLong()?:0L,o.optInt("planned_quantity"),
                o.optInt("available_quantity"),o.optBoolean("is_available"))
        }
        return DailyMenuData(root.optString("date"),root.optJSONObject("menu")?.optString("status"),
            items,root.optBoolean("canPublish"))
    }
    fun save(token:String,date:String,salt:Int,taro:Int,publish:Boolean):String {
        val body=JSONObject().put("menuDate",date).put("publish",publish)
            .put("stockQuantities",JSONObject().put("salt",salt).put("tarobun",taro))
        return request(token,body,null).optString("message","Menu harian disimpan.")
    }
    private fun request(token:String,body:JSONObject?,date:String?):JSONObject {
        val url=API+(if(body==null)"?date="+(date?:"") else "")
        val c=URL(url).openConnection() as HttpURLConnection
        try{
            c.requestMethod=if(body==null)"GET" else "POST";c.connectTimeout=15000;c.readTimeout=20000
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer $token")
            if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
            val status=c.responseCode;val stream=if(status in 200..299)c.inputStream else c.errorStream
            val json=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?.let{JSONObject(it)}
            if(status !in 200..299||json?.optBoolean("ok")!=true)throw IllegalStateException(json?.optString("message")?.takeIf{it.isNotBlank()}?:"Menu belum dapat dimuat.")
            return json
        }finally{c.disconnect()}
    }
}
