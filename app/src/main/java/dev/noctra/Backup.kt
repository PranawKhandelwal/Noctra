package dev.noctra

import java.io.*
import android.content.Context
import android.content.Intent
import java.util.zip.*
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*
import com.google.gson.Gson
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

data class Archive(val version:Int,val nights:List<Night>,val entries:List<Entry>,val events:List<Event>)
const val ARCHIVE_LIMIT=24*1024*1024
fun InputStream.bounded(limit:Int=ARCHIVE_LIMIT):ByteArray{
 val result=ByteArrayOutputStream()
 val block=ByteArray(8192)
 while(true){
  val size=read(block)
  if(size<0)break
  require(size<=limit-result.size()){"Archive too large"}
  result.write(block,0,size)
 }
 return result.toByteArray()
}
fun decodeArchive(raw:ByteArray):Archive{
 val json=com.google.gson.JsonParser.parseString(raw.decodeToString()).asJsonObject
 val schema=json.get("version").asInt
 require(schema in 1..2)
 if(schema==1){
  json.getAsJsonArray("entries").forEach{item->
   val row=item.asJsonObject
   row.addProperty("notes","")
   row.addProperty("vividness",0)
  }
  json.addProperty("version",2)
 }
 return Gson().fromJson(json,Archive::class.java).validate()
}
fun Archive.validate():Archive{
 require(version==2)
 require(nights.map{it.id}.distinct().size==nights.size)
 require(entries.map{it.id}.distinct().size==entries.size)
 require(events.map{it.id}.distinct().size==events.size)
 nights.forEach{
  require(it.id.isNotBlank()&&it.slot==null&&it.finish!=null&&it.finish>=it.start&&it.end()>=it.begin())
  require(it.start>=0&&it.begin()>=0&&it.end()<=253402300799999L)
  require(it.source.isNotBlank())
  java.time.ZoneId.of(it.zone)
 }
 entries.forEach{require(it.id.isNotBlank()&&it.mood in 1..5&&it.vividness in 0..5&&it.notes.length<=ARCHIVE_LIMIT)}
 events.forEach{require(it.id.isNotBlank()&&it.at>=0&&it.kind.isNotBlank())}
 return this
}
object Vault{
 private fun cipher(mode:Int,password:String,salt:ByteArray,iv:ByteArray):Cipher{
  val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
  val key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
  spec.clearPassword()
  return Cipher.getInstance("AES/GCM/NoPadding").apply{init(mode,SecretKeySpec(key.encoded,"AES"),GCMParameterSpec(128,iv))}
 }
 fun pack(data:ByteArray,password:String):ByteArray{
  require(data.size<=ARCHIVE_LIMIT)
  val salt=SecureRandom().generateSeed(16)
  val iv=SecureRandom().generateSeed(12)
  val buffer=ByteArrayOutputStream()
  GZIPOutputStream(buffer).use{it.write(data)}
  val encrypted=salt+iv+cipher(Cipher.ENCRYPT_MODE,password,salt,iv).doFinal(buffer.toByteArray())
  require(encrypted.size<=ARCHIVE_LIMIT)
  return encrypted
 }
 fun unpack(data:ByteArray,password:String):ByteArray{
  require(data.size in 44..ARCHIVE_LIMIT)
  val raw=cipher(Cipher.DECRYPT_MODE,password,data.copyOf(16),data.copyOfRange(16,28)).doFinal(data,28,data.size-28)
  return GZIPInputStream(raw.inputStream()).use{it.bounded()}
 }
}
class LocalCreate:CreateDocument("application/octet-stream"){
 override fun createIntent(context:Context,input:String)=super.createIntent(context,input).putExtra(Intent.EXTRA_LOCAL_ONLY,true)
}
class LocalOpen:OpenDocument(){
 override fun createIntent(context:Context,input:Array<String>)=super.createIntent(context,input).putExtra(Intent.EXTRA_LOCAL_ONLY,true)
}
@Composable fun Main.Backup(){
 val scope=rememberCoroutineScope()
 var pass by remember{mutableStateOf("")}
 var journal by remember{mutableStateOf(false)}
 var logs by remember{mutableStateOf(false)}
 var status by remember{mutableStateOf("")}
 var preview by remember{mutableStateOf<Archive?>(null)}
 var days by remember{mutableIntStateOf(0)}
 var format by remember{mutableStateOf("")}
 fun task(job:suspend ()->String){scope.launch{
  status="Working…"
  status=try{withContext(Dispatchers.IO){job()}}catch(e:Exception){"Unable to complete. Check file, space and passphrase."}
 }}
 suspend fun snapshot(all:Boolean=false)=app.db.withTransaction{Archive(2,app.q.nights().first().filter{it.finish!=null},
  if(journal||all)app.q.journal().first() else emptyList(),if(logs||all)app.q.since(0) else emptyList())}
 val create=rememberLauncherForActivityResult(LocalCreate()){uri->if(uri!=null)task{
  val full=snapshot()
  val since=if(days==0||format=="noctra")0L else now()-days*1440*MIN
  val a=full.copy(nights=full.nights.filter{it.end()>=since},entries=full.entries.filter{it.at>=since},events=full.events.filter{it.at>=since})
  val bytes=when(format){
   "csv"->("start_ms,end_ms\n"+a.nights.joinToString("\n"){"${it.begin()},${it.end()}"}).toByteArray()
   "json"->Gson().toJson(a).toByteArray()
   else->Vault.pack(Gson().toJson(a).toByteArray(),pass)
  }
  requireNotNull(contentResolver.openOutputStream(uri,"wt")).use{it.write(bytes)}
  if(format=="noctra"){
   val saved=requireNotNull(contentResolver.openInputStream(uri)).use{it.bounded()}
   check(bytes.contentEquals(saved))
   check(decodeArchive(Vault.unpack(saved,pass))==a)
  }
  if(format=="noctra")"Verified local backup · ${a.nights.size} completed sessions" else "Exported ${a.nights.size} completed sessions"
 }}
 val read=rememberLauncherForActivityResult(LocalOpen()){uri->if(uri!=null)task{
  val bytes=requireNotNull(contentResolver.openInputStream(uri)).use{it.bounded()}
  val a=decodeArchive(Vault.unpack(bytes,pass))
  a.validate()
  preview=a
  "Verified · ${a.nights.size} windows, ${a.entries.size} entries, ${a.events.size} events"
 }}
 CardBox{
  Big("Local files")
  Text("Completed sessions only. Keep your passphrase safe. JSON and CSV are unencrypted.")
  Go("Include journal · "+if(journal)"Yes" else "No"){journal=!journal}
  Go("Include event logs · "+if(logs)"Yes" else "No"){logs=!logs}
  OutlinedTextField(pass,{pass=it;preview=null},visualTransformation=PasswordVisualTransformation(),label={Text("Passphrase · 12+ characters")})
  if(pass.length>=12){
   Go("Encrypted backup"){format="noctra";create.launch("night.noctra")}
   Go("Preview restore"){preview=null;read.launch(arrayOf("*/*"))}
   val recovery=File(filesDir,"before-restore.noctra")
   if(recovery.exists())Go("Preview previous local snapshot"){
    preview=null
    task{
     val archive=decodeArchive(Vault.unpack(recovery.inputStream().use{it.bounded()},pass))
     preview=archive
     "Verified snapshot · ${archive.nights.size} windows, ${archive.entries.size} entries, ${archive.events.size} events"
    }
   }
  }
  Go("Export range · "+if(days==0)"All dates" else "Last $days days"){days=when(days){0->7;7->30;30->365;else->0}}
  Go("Export JSON"){format="json";create.launch("night.json")}
  Go("Export summary CSV"){format="csv";create.launch("night.csv")}
  Text(status)
  Text("Encrypted files support up to 24 MiB before and after compression.")
  preview?.let{a->Go("Merge · keep existing IDs"){task{
   File(filesDir,"before-restore.noctra").writeBytes(Vault.pack(Gson().toJson(snapshot(true)).toByteArray(),pass))
   app.db.withTransaction{
    a.nights.forEach{app.q.add(it)}
    a.entries.forEach{app.q.restore(it)}
    a.events.chunked(500).forEach{app.q.log(*it.toTypedArray())}
   }
   preview=null
   "Merged"
  }}}
 }
}

