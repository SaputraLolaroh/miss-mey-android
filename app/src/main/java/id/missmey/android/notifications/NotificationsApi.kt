package id.missmey.android.notifications

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class StaffNotification(val id:String,val type:String,val title:String,val body:String,val created:String,val read:Boolean)
data class NotificationData(val items:List<StaffNotification>,val unread:Int,val pushEnabled:Boolean,val vapidKey:String?)

object NotificationsApi {
    private const val API="https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1/notifications"
    fun load(token:String):NotificationData {
        val root=request(token,null)
        val arr=root.optJSONArray("notifications")?:JSONArray()
        val items=(0 until arr.length()).map{i->
            val o=arr.getJSONObject(i)
            StaffNotification(o.optString("id"),o.optString("event_type"),o.optString("title"),
                o.optString("body"),o.optString("created_at"),!o.isNull("read_at"))
        }
        return NotificationData(items,root.optInt("unread"),root.optBoolean("pushEnabled"),root.optString("vapidPublicKey").takeIf{it.isNotBlank()&&it!="null"})
    }
    fun markRead(token:String,ids:List<String>):String {
        val arr=JSONArray();ids.forEach{arr.put(it)}
        return request(token,JSONObject().put("ids",arr)).optString("message","Notifikasi ditandai dibaca.")
    }
    private fun request(token:String,body:JSONObject?):JSONObject {
        val c=URL(API).openConnection() as HttpURLConnection
        try{
            c.requestMethod=if(body==null)"GET" else "POST";c.connectTimeout=15000;c.readTimeout=20000
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer $token")
            if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
            val status=c.responseCode;val stream=if(status in 200..299)c.inputStream else c.errorStream
            val json=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?.let{JSONObject(it)}
            if(status !in 200..299||json?.optBoolean("ok")!=true)throw IllegalStateException(json?.optString("message")?.takeIf{it.isNotBlank()}?:"Notifikasi gagal dimuat.")
            return json
        }finally{c.disconnect()}
    }
}
