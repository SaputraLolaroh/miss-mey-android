package id.missmey.android.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NotificationsScreen(token:String) {
    val scope= rememberCoroutineScope()
    var data by remember{mutableStateOf<NotificationData?>(null)}
    var loading by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var message by remember{mutableStateOf<String?>(null)}
    fun refresh(){
        scope.launch{loading=true;error=null
            val result=withContext(Dispatchers.IO){runCatching{NotificationsApi.load(token)}}
            result.onSuccess{data=it}.onFailure{error=it.message?:"Notifikasi belum dapat dimuat."}
            loading=false
        }
    }
    fun markAll(){
        val ids=data?.items?.filter{!it.read}?.map{it.id}.orEmpty()
        if(ids.isEmpty())return
        scope.launch{busy=true
            val result=withContext(Dispatchers.IO){runCatching{NotificationsApi.markRead(token,ids)}}
            result.onSuccess{message=it;refresh()}.onFailure{error=it.message?:"Notifikasi belum dapat diperbarui."}
            busy=false
        }
    }
    LaunchedEffect(token){refresh()}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text("Notifikasi",style=MaterialTheme.typography.titleLarge)
                Text("Belum dibaca: ${data?.unread?:0}",style=MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick={refresh()},enabled=!loading){Text(if(loading)"Memuat…" else "Perbarui")}
        }
        if(error!=null)Text(error!!,color=MaterialTheme.colorScheme.error)
        if(message!=null)Text(message!!,color=MaterialTheme.colorScheme.primary)
        if((data?.unread?:0)>0)Button(onClick={ markAll() },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Memproses…" else "Tandai semua sudah dibaca")}
        if(data?.items.isNullOrEmpty())Text("Belum ada notifikasi.")
        data?.items?.forEach{item->
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        Text(item.title,style=MaterialTheme.typography.titleSmall)
                        if(!item.read)Text("BARU",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                    }
                    Text(item.body,style=MaterialTheme.typography.bodyMedium)
                    Text(item.created,style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        if(data?.pushEnabled==true)Text("Layanan notifikasi web tersedia. Notifikasi push native akan dihubungkan pada tahap integrasi perangkat.",style=MaterialTheme.typography.bodySmall)
    }
}
