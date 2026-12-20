package dev.noctra

import java.io.*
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
object Vault{
 private fun cipher(mode:Int,password:String,salt:ByteArray,iv:ByteArray):Cipher{
  val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
  val key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
  spec.clearPassword()
  return Cipher.getInstance("AES/GCM/NoPadding").apply{init(mode,SecretKeySpec(key.encoded,"AES"),GCMParameterSpec(128,iv))}
 }
 fun pack(data:ByteArray,password:String):ByteArray{
  val salt=SecureRandom().generateSeed(16)
  val iv=SecureRandom().generateSeed(12)
  val buffer=ByteArrayOutputStream()
  GZIPOutputStream(buffer).use{it.write(data)}
  return salt+iv+cipher(Cipher.ENCRYPT_MODE,password,salt,iv).doFinal(buffer.toByteArray())
 }
 fun unpack(data:ByteArray,password:String):ByteArray{
  require(data.size>=44)
  val raw=cipher(Cipher.DECRYPT_MODE,password,data.copyOf(16),data.copyOfRange(16,28)).doFinal(data,28,data.size-28)
  return GZIPInputStream(raw.inputStream()).use{it.readBytes()}
 }
}
@Composable fun Main.Backup(){
 val scope=rememberCoroutineScope()
 var pass by remember{mutableStateOf("")}
 var journal by remember{mutableStateOf(false)}
 var logs by remember{mutableStateOf(false)}
 var status by remember{mutableStateOf("")}
 var preview by remember{mutableStateOf<Archive?>(null)}
 var format by remember{mutableStateOf("")}
 fun task(job:suspend ()->String){scope.launch{
  status="Working…"
  status=try{withContext(Dispatchers.IO){job()}}catch(e:Exception){"Unable to complete. Check file, space and passphrase."}
 }}
 suspend fun snapshot(all:Boolean=false)=app.db.withTransaction{Archive(1,app.q.nights().first().filter{it.finish!=null},
  if(journal||all)app.q.journal().first() else emptyList(),if(logs||all)app.q.since(0) else emptyList())}
 val create=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){uri->if(uri!=null)task{
  val a=snapshot()
  val bytes=when(format){
   "csv"->("start_ms,end_ms\n"+a.nights.joinToString("\n"){"${it.begin()},${it.end()}"}).toByteArray()
   "json"->Gson().toJson(a).toByteArray()
   else->Vault.pack(Gson().toJson(a).toByteArray(),pass)
  }
  requireNotNull(contentResolver.openOutputStream(uri,"wt")).use{it.write(bytes)}
  "Saved ${a.nights.size} completed sessions"
 }}
 val read=rememberLauncherForActivityResult(OpenDocument()){uri->if(uri!=null)task{
  val bytes=requireNotNull(contentResolver.openInputStream(uri)).use{it.readBytes()}
  val a=Gson().fromJson(Vault.unpack(bytes,pass).decodeToString(),Archive::class.java)
  require(a.version==1&&a.nights.all{it.slot==null&&it.finish!=null&&it.finish>=it.start})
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
   Go("Preview restore"){read.launch(arrayOf("*/*"))}
  }
  Go("Export JSON"){format="json";create.launch("night.json")}
  Go("Export summary CSV"){format="csv";create.launch("night.csv")}
  Text(status)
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
  Cloud(pass,{snapshot()}){preview=it}
 }
}

