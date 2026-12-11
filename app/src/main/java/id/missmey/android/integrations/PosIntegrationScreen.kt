package id.missmey.android.integrations

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

private fun parseCsvRows(source:String):List<List<String>> {
    val rows=mutableListOf<List<String>>()
    var row=mutableListOf<String>()
    val value=StringBuilder()
    var quoted=false
    var i=0
    while(i<source.length){
        val ch=source[i]
        if(quoted){
            if(ch=='"' && i+1<source.length && source[i+1]=='"'){value.append('"');i++}
            else if(ch=='"')quoted=false else value.append(ch)
        }else when(ch){
            '"'->quoted=true
            ','->{row.add(value.toString());value.setLength(0)}
            '\n'->{row.add(value.toString().trimEnd('\r'));rows.add(row);row=mutableListOf();value.setLength(0)}
            else->value.append(ch)
        }
        i++
    }
    if(value.isNotEmpty()||row.isNotEmpty()){row.add(value.toString().trimEnd('\r'));rows.add(row)}
    return rows
}

private fun paymentMethod(value:String):String?=when(value.trim().lowercase()){
    "cash","tunai"->"CASH"
    "transfer","bank transfer","bank_transfer","transfer bank"->"BANK_TRANSFER"
    "qris","qr"->"QRIS"
    ""->null
    else->"OTHER"
}

@Composable
fun PosIntegrationScreen(token:String) {
    val scope=rememberCoroutineScope()
    val context= LocalContext.current
    val clipboard= LocalClipboardManager.current
    var data by remember{mutableStateOf<PosIntegrationData?>(null)}
    var selected by remember{mutableStateOf("")}
    var provider by remember{mutableStateOf("")}
    var method by remember{mutableStateOf("CSV")}
    var location by remember{mutableStateOf("")}
    var externalKey by remember{mutableStateOf("")}
    var productId by remember{mutableStateOf("")}
    var variantJson by remember{mutableStateOf("{}")}
    var secret by remember{mutableStateOf("")}
    var webhookUrl by remember{mutableStateOf("")}
    var transactions by remember{mutableStateOf<List<ExternalPosTransaction>>(emptyList())}
    var fileName by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var message by remember{mutableStateOf<String?>(null)}

    fun refresh(){
        scope.launch{loading=true;error=null
            val result=withContext(Dispatchers.IO){runCatching{PosIntegrationApi.load(token)}}
            result.onSuccess{
                data=it
                if(selected.isBlank())selected=it.integrations.firstOrNull()?.id.orEmpty()
                if(productId.isBlank())productId=it.products.firstOrNull()?.id.orEmpty()
            }.onFailure{error=it.message?:"Data integrasi POS belum dapat dimuat."}
            loading=false
        }
    }
    fun act(action:()->String){
        scope.launch{busy=true;message=null
            val result=withContext(Dispatchers.IO){runCatching(action)}
            result.onSuccess{message=it;refresh()}.onFailure{error=it.message?:"Tindakan integrasi gagal."}
            busy=false
        }
    }
    fun parseFile(uri:android.net.Uri){
        scope.launch{
            error=null;message=null
            val result=withContext(Dispatchers.IO){runCatching{
                val source=context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}
                    ?:throw IllegalArgumentException("File CSV tidak dapat dibuka.")
                val rows=parseCsvRows(source)
                if(rows.size<2)throw IllegalArgumentException("File CSV belum berisi transaksi.")
                val headers=rows.first().map{it.trim().lowercase()}
                val required=listOf("transaction_id","product_key","quantity","unit_price")
                val missing=required.filter{it !in headers}
                if(missing.isNotEmpty())throw IllegalArgumentException("Kolom wajib belum ada: "+missing.joinToString(", "))
                fun col(row:List<String>,name:String):String{val index=headers.indexOf(name);return if(index>=0)row.getOrNull(index).orEmpty().trim() else ""}
                val grouped=linkedMapOf<String,MutableList<ExternalPosItem>>()
                val meta=mutableMapOf<String,Triple<String?,String?,Pair<Long,String>>>()
                rows.drop(1).forEach{row->
                    if(row.all{it.isBlank()})return@forEach
                    val id=col(row,"transaction_id")
                    if(id.isBlank())return@forEach
                    val key=col(row,"product_key")
                    val qty=col(row,"quantity").toIntOrNull()
                    val price=col(row,"unit_price").toLongOrNull()
                    if(key.isBlank()||qty==null||qty<1||price==null||price<0)throw IllegalArgumentException("Ada baris CSV dengan produk, jumlah, atau harga tidak valid.")
                    grouped.getOrPut(id){mutableListOf()}.add(ExternalPosItem(key,qty,price))
                    if(!meta.containsKey(id)){
                        val rawDate=col(row,"occurred_at")
                        val validDate=if(rawDate.isBlank())null else runCatching{OffsetDateTime.parse(rawDate).toString()}.getOrNull()
                        val amount=col(row,"payment_amount").toLongOrNull()?:0L
                        meta[id]=Triple(validDate,paymentMethod(col(row,"payment_method")),amount to col(row,"payment_reference"))
                    }
                }
                if(grouped.isEmpty())throw IllegalArgumentException("Tidak ada transaksi yang dapat dibaca.")
                if(grouped.size>500)throw IllegalArgumentException("Maksimal 500 transaksi per impor.")
                grouped.map{(id,items)->
                    val m=meta[id]!!
                    ExternalPosTransaction(id,m.first,m.second,m.third.first,m.third.second,items)
                }
            }}
            result.onSuccess{transactions=it;fileName=uri.lastPathSegment?: "File CSV";message=it.size.toString()+" transaksi siap diimpor. Periksa pemetaan produk."}
                .onFailure{transactions=emptyList();error=it.message?:"File CSV tidak dapat dibaca."}
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)parseFile(uri)}
    LaunchedEffect(token){refresh()}

    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Text("Integrasi POS eksternal",style=MaterialTheme.typography.titleLarge)
            TextButton(onClick={refresh()},enabled=!loading){Text(if(loading)"Memuat…" else "Perbarui")}
        }
        if(error!=null)Text(error!!,color=MaterialTheme.colorScheme.error)
        if(message!=null)Text(message!!,color=MaterialTheme.colorScheme.primary)

        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Daftarkan aplikasi POS",style=MaterialTheme.typography.titleMedium)
                OutlinedTextField(provider,{provider=it},label={Text("Nama aplikasi POS")},modifier=Modifier.fillMaxWidth())
                listOf("CSV" to "Impor CSV","API" to "API","WEBHOOK" to "Webhook","MANUAL" to "Manual").forEach{(v,label)->
                    Row(verticalAlignment=Alignment.CenterVertically){RadioButton(method==v,onClick={method=v});Text(label)}
                }
                OutlinedTextField(location,{location=it},label={Text("ID lokasi (opsional)")},modifier=Modifier.fillMaxWidth())
                Button(onClick={
                    scope.launch{busy=true;error=null
                        val result=withContext(Dispatchers.IO){runCatching{PosIntegrationApi.create(token,provider.trim(),method,location)}}
                        result.onSuccess{
                            selected=it.optJSONObject("integration")?.optString("id").orEmpty()
                            secret=it.optString("webhookSecret").takeIf{value->value.isNotBlank()&&value!="null"}.orEmpty()
                            webhookUrl=it.optString("webhookUrl").takeIf{value->value.isNotBlank()&&value!="null"}.orEmpty()
                            message=it.optString("message")
                            refresh()
                        }
                            .onFailure{error=it.message?:"Integrasi gagal dibuat."}
                        busy=false
                    }
                },enabled=!busy&&provider.trim().length>=2,modifier=Modifier.fillMaxWidth()){Text("Simpan integrasi")}
                if(secret.isNotBlank()){
                    Text("Token rahasia — simpan sekarang. Token tidak akan ditampilkan lagi.",color=MaterialTheme.colorScheme.error)
                    Text(secret,style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={clipboard.setText(AnnotatedString(secret))}){Text("Salin token rahasia")}
                    Text(webhookUrl,style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={clipboard.setText(AnnotatedString(webhookUrl))}){Text("Salin URL webhook")}
                }
            }
        }

        data?.let{current->
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text("Integrasi terdaftar",style=MaterialTheme.typography.titleMedium)
                    if(current.integrations.isEmpty())Text("Belum ada integrasi.")
                    current.integrations.forEach{item->
                        Row(verticalAlignment=Alignment.CenterVertically){
                            RadioButton(selected==item.id,onClick={selected=item.id})
                            Column{Text(item.name,style=MaterialTheme.typography.titleSmall);Text(item.method+" • "+if(item.active)"Aktif" else "Nonaktif",style=MaterialTheme.typography.bodySmall)}
                        }
                    }
                }
            }
            if(selected.isNotBlank()){
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("Pemetaan produk",style=MaterialTheme.typography.titleMedium)
                        OutlinedTextField(externalKey,{externalKey=it},label={Text("Kode produk dari POS")},modifier=Modifier.fillMaxWidth())
                        current.products.forEach{product->
                            Row(verticalAlignment=Alignment.CenterVertically){RadioButton(productId==product.id,onClick={productId=product.id});Text(product.name)}
                        }
                        OutlinedTextField(variantJson,{variantJson=it},label={Text("Varian cocok (JSON)")},modifier=Modifier.fillMaxWidth())
                        Button(onClick={act{PosIntegrationApi.map(token,selected,externalKey.trim(),productId,variantJson)}},
                            enabled=!busy&&externalKey.isNotBlank()&&productId.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Simpan pemetaan")}
                        current.mappings.filter{it.integrationId==selected}.forEach{Text(it.externalKey+" → "+it.productName+" • "+it.variant,style=MaterialTheme.typography.bodySmall)}
                    }
                }
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("Impor transaksi CSV",style=MaterialTheme.typography.titleMedium)
                        Text("Kolom wajib: transaction_id, product_key, quantity, unit_price. Kolom opsional: occurred_at, payment_method, payment_amount, payment_reference.",style=MaterialTheme.typography.bodySmall)
                        Button(onClick={picker.launch("text/*")},modifier=Modifier.fillMaxWidth()){Text("Pilih file CSV")}
                        if(fileName.isNotBlank())Text(fileName+" • "+transactions.size+" transaksi")
                        if(transactions.isNotEmpty())Button(onClick={
                            scope.launch{busy=true;error=null
                                val result=withContext(Dispatchers.IO){runCatching{PosIntegrationApi.import(token,selected,transactions)}}
                                result.onSuccess{
                                    val summary=it.optJSONObject("result")
                                    message="Impor selesai. "+(summary?.optInt("imported_count")?:0)+" diimpor; "+(summary?.optInt("skipped_count")?:0)+" duplikat dilewati."
                                    transactions=emptyList();refresh()
                                }.onFailure{error=it.message?:"Impor gagal."}
                                busy=false
                            }
                        },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Mengimpor…" else "Impor "+transactions.size+" transaksi")}
                    }
                }
            }
            Text("Riwayat sinkronisasi",style=MaterialTheme.typography.titleMedium)
            current.logs.forEach{log->
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(12.dp)){
                        Text(log.provider+" • "+log.status,style=MaterialTheme.typography.titleSmall)
                        Text(log.started+" • "+log.imported+" diimpor • "+log.skipped+" duplikat",style=MaterialTheme.typography.bodySmall)
                        if(log.error.isNotBlank()&&log.error!="null")Text(log.error,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
