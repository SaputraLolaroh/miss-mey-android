package id.missmey.android.marketing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MarketingScreen(token:String) {
    val scope=rememberCoroutineScope()
    val clipboard=LocalClipboardManager.current
    var data by remember{mutableStateOf<MarketingData?>(null)}
    var source by remember{mutableStateOf("FACEBOOK")}
    var campaign by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf<String?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var latestUrl by remember{mutableStateOf("")}
    fun refresh(){
        scope.launch{loading=true;error=null
            val result=withContext(Dispatchers.IO){runCatching{MarketingApi.load(token)}}
            result.onSuccess{data=it}.onFailure{error=it.message?:"Data pemasaran belum dapat dimuat."}
            loading=false
        }
    }
    fun create(){
        scope.launch{busy=true;message=null
            val result=withContext(Dispatchers.IO){runCatching{MarketingApi.create(token,source,campaign.trim())}}
            result.onSuccess{latestUrl=it.url;message="Tautan promosi berhasil dibuat.";refresh()}
                .onFailure{error=it.message?:"Tautan belum dapat dibuat."}
            busy=false
        }
    }
    LaunchedEffect(token){refresh()}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Text("Pemasaran & sumber pesanan",style=MaterialTheme.typography.titleLarge)
            TextButton(onClick={refresh()},enabled=!loading){Text(if(loading)"Memuat…" else "Perbarui")}
        }
        if(error!=null)Text(error!!,color=MaterialTheme.colorScheme.error)
        if(message!=null)Text(message!!,color=MaterialTheme.colorScheme.primary)
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Buat tautan promosi",style=MaterialTheme.typography.titleMedium)
                listOf("FACEBOOK" to "Facebook","INSTAGRAM" to "Instagram","TIKTOK" to "TikTok","WHATSAPP" to "WhatsApp","DIRECT" to "Langsung","OTHER" to "Lainnya").forEach{(v,label)->
                    Row(verticalAlignment=Alignment.CenterVertically){RadioButton(source==v,onClick={source=v});Text(label)}
                }
                OutlinedTextField(campaign,{campaign=it},label={Text("Nama kampanye / posting")},modifier=Modifier.fillMaxWidth())
                Button(onClick={ create() },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Membuat…" else "Buat tautan")}
                if(latestUrl.isNotBlank()){
                    Text(latestUrl,style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={clipboard.setText(AnnotatedString(latestUrl))}){Text("Salin tautan terbaru")}
                }
            }
        }
        Text("Tautan promosi aktif",style=MaterialTheme.typography.titleMedium)
        if(data?.links.isNullOrEmpty())Text("Belum ada tautan promosi.")
        data?.links?.forEach{link->
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Text(link.campaign.ifBlank{"Kampanye tanpa nama"}+" • "+link.source,style=MaterialTheme.typography.titleSmall)
                    Text(link.url,style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={clipboard.setText(AnnotatedString(link.url))}){Text("Salin tautan")}
                }
            }
        }
    }
}
