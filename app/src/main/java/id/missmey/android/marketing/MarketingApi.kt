package id.missmey.android.marketing

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class MarketingLink(val id:String,val code:String,val source:String,val campaign:String,val target:String,val created:String,val url:String)
data class MarketingData(val links:List<MarketingLink>)

object MarketingApi {
    private const val API="https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/marketing"
    fun load(token:String):MarketingData {
        val root=request(token,null)
        val arr=root.optJSONArray("links")?:JSONArray()
        val links=(0 until arr.length()).map { i ->
            val o=arr.getJSONObject(i)
            val code=o.optString("code")
            val source=o.optString("source")
            val target=o.optString("target_path","/menu")
            MarketingLink(o.optString("id"),code,source,o.optString("campaign"),target,o.optString("created_at"),
                "https://miss-mey-bms-saputra-lolaroh.vercel.app$target?src=$source&ref=$code")
        }
        return MarketingData(links)
    }
    fun create(token:String,source:String,campaign:String):MarketingLink {
        val root=request(token,JSONObject().put("source",source).put("campaign",campaign).put("targetPath","/menu"))
        val o=root.optJSONObject("link")?:JSONObject()
        val code=o.optString("code")
        return MarketingLink(o.optString("id"),code,o.optString("source"),o.optString("campaign"),
            o.optString("target_path"),o.optString("created_at"),root.optString("url"))
    }
    private fun request(token:String,body:JSONObject?):JSONObject {
        val c=URL(API).openConnection() as HttpURLConnection
        try {
            c.requestMethod=if(body==null)"GET" else "POST";c.connectTimeout=15000;c.readTimeout=20000
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer $token")
            if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
            val status=c.responseCode;val stream=if(status in 200..299)c.inputStream else c.errorStream
            val json=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?.let{JSONObject(it)}
            if(status !in 200..299||json?.optBoolean("ok")!=true)throw IllegalStateException(json?.optString("message")?.takeIf{it.isNotBlank()}?:"Tautan promosi gagal.")
            return json
        } finally { c.disconnect() }
    }
}
