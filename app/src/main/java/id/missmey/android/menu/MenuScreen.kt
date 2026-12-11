package id.missmey.android.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MenuScreen(token:String) {
    val scope=rememberCoroutineScope()
    var date by remember{mutableStateOf(LocalDate.now(ZoneId.of("Asia/Makassar")).toString())}
    var salt by remember{mutableStateOf("24")}
    var taro by remember{mutableStateOf("24")}
    var data by remember{mutableStateOf<DailyMenuData?>(null)}
    var loading by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var message by remember{mutableStateOf<String?>(null)}
    fun refresh(){
        scope.launch{loading=true;error=null
            val result=withContext(Dispatchers.IO){runCatching{MenuApi.load(token,date)}}
            result.onSuccess{data=it}.onFailure{error=it.message?:"Menu belum dapat dimuat."}
            loading=false
        }
    }
    fun save(publish:Boolean){
        scope.launch{busy=true;message=null
            val result=withContext(Dispatchers.IO){runCatching{MenuApi.save(token,date,salt.toIntOrNull()?:0,taro.toIntOrNull()?:0,publish)}}
            result.onSuccess{message=it;refresh()}.onFailure{error=it.message?:"Menu belum berhasil disimpan."}
            busy=false
        }
    }
    LaunchedEffect(token){refresh()}
    val current=data
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Text("Menu harian",style=MaterialTheme.typography.titleLarge)
            TextButton(onClick={refresh()},enabled=!loading){Text(if(loading)"Memuat…" else "Perbarui")}
        }
        if(error!=null)Text(error!!,color=MaterialTheme.colorScheme.error)
        if(message!=null)Text(message!!,color=MaterialTheme.colorScheme.primary)
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Terbitkan menu cepat",style=MaterialTheme.typography.titleMedium)
                Text("Sistem menggunakan seluruh varian katalog Salt Bread dan Taro Bun. Stok dihitung per kelompok, bukan per varian.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(date,{date=it},label={Text("Tanggal menu (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(salt,{salt=it.filter(Char::isDigit)},label={Text("Target Salt Bread (default 24)")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(taro,{taro=it.filter(Char::isDigit)},label={Text("Target Taro Bun (default 24)")},modifier=Modifier.fillMaxWidth())
                if(current?.canPublish==true){
                    Button(onClick={save(true)},enabled=!busy&&date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))&&salt.toIntOrNull()!=null&&taro.toIntOrNull()!=null,modifier=Modifier.fillMaxWidth()){
                        Text(if(busy)"Menyimpan…" else "Terbitkan menu")
                    }
                    TextButton(onClick={save(false)},enabled=!busy){Text("Simpan sebagai draf")}
                }else{
                    Button(onClick={save(false)},enabled=!busy&&date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))&&salt.toIntOrNull()!=null&&taro.toIntOrNull()!=null,modifier=Modifier.fillMaxWidth()){
                        Text(if(busy)"Menyimpan…" else "Simpan draf menu")
                    }
                    Text("Penerbitan menu harus dilakukan oleh OWNER.",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Menu tanggal terpilih",style=MaterialTheme.typography.titleMedium)
                Text("Tanggal: "+(current?.date?:date))
                Text("Status: "+(current?.status?: "Belum ada menu"))
                if(current?.items.isNullOrEmpty())Text("Belum ada item menu pada tanggal ini.")
                current?.items?.forEach{item->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        Column(Modifier.weight(1f)){
                            Text(item.name,style=MaterialTheme.typography.titleSmall)
                            Text("Harga Rp "+item.price,style=MaterialTheme.typography.bodySmall)
                        }
                        Text("Rencana "+item.planned+" • tersedia "+item.available)
                    }
                }
            }
        }
    }
}
