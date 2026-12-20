package dev.noctra

import android.accounts.Account
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.credentials.*
import com.google.android.libraries.identity.googleid.*
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.net.*
import java.security.MessageDigest

data class Remote(val id:String,val name:String)
class Drive(private val token:String){
 private val base="https://www.googleapis.com/drive/v3/files"
 private fun request(url:String,method:String="GET",body:ByteArray?=null,type:String="application/octet-stream"):ByteArray{
  val c=URL(url).openConnection() as HttpURLConnection
  try{
   c.connectTimeout=15000;c.readTimeout=45000;c.requestMethod=method
   c.setRequestProperty("Authorization","Bearer $token")
   if(body!=null){
    c.doOutput=true;c.setRequestProperty("Content-Type",type)
    c.outputStream.use{it.write(body)}
   }
   check(c.responseCode in 200..299){"Drive HTTP ${c.responseCode}. Reconnect for expired access."}
   return c.inputStream.use{it.bounded()}
  }finally{c.disconnect()}
 }
 fun list():List<Remote>{
  val files=JSONObject(request("$base?spaces=appDataFolder&orderBy=createdTime%20desc&pageSize=100&fields=files(id,name)").decodeToString()).getJSONArray("files")
  return (0 until files.length()).map{files.getJSONObject(it)}.map{Remote(it.getString("id"),it.getString("name"))}.filter{it.name.startsWith("Noctra-")}
 }
 fun save(bytes:ByteArray,prefix:String=""){
  val boundary=uid()
  val metadata="""{"name":"Noctra-$prefix${stamp(now(),"yyyyMMdd-HHmmss")}.bin","parents":["appDataFolder"]}"""
  val body="--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray()+bytes+"\r\n--$boundary--\r\n".toByteArray()
  val reply=JSONObject(request("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,sha256Checksum","POST",body,"multipart/related; boundary=$boundary").decodeToString())
  val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
  check(reply.getString("sha256Checksum")==hash){"Drive checksum mismatch"}
 }
 fun read(r:Remote)=request("$base/${r.id}?alt=media")
 fun delete(r:Remote){request("$base/${r.id}","DELETE")}
}
@Composable fun Main.Cloud(pass:String,journal:Boolean,logs:Boolean,snapshot:suspend ()->Archive,preview:(Archive)->Unit){
 val clientId=getString(R.string.web_client_id)
 Text("Google Drive · Private app data is hidden from your normal Drive folder. Uses the journal and event choices above.")
 if(clientId.isBlank()){Text("Google connection unavailable in this build. Configure the web client ID to enable it.");return}
 var drive by remember{mutableStateOf<Drive?>(null)}
 var status by remember{mutableStateOf("")}
 var rows by remember{mutableStateOf(emptyList<Remote>())}
 var account by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 fun task(block:suspend ()->String){scope.launch{
  status="Working…"
  status=try{block()}catch(e:androidx.credentials.exceptions.NoCredentialException){"No Google account available. Add one in device settings."}catch(e:Exception){e.message?:"Drive operation failed"}
 }}
 suspend fun connect(token:String?):String{
  val d=Drive(requireNotNull(token))
  rows=withContext(Dispatchers.IO){d.list()}
  drive=d
  return "Connected · $account"
 }
 val auth=remember{Identity.getAuthorizationClient(this)}
 val resolution=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()){result->
  task{connect(auth.getAuthorizationResultFromIntent(result.data).accessToken)}
 }
 val d=drive
 if(d==null)Go("Connect Google account"){task{
  val option=GetGoogleIdOption.Builder().setServerClientId(clientId).setFilterByAuthorizedAccounts(false).build()
  val response=CredentialManager.create(this@Cloud).getCredential(this@Cloud,GetCredentialRequest.Builder().addCredentialOption(option).build())
  account=GoogleIdTokenCredential.createFrom(response.credential.data).id
  val request=AuthorizationRequest.builder().setAccount(Account(account,"com.google")).setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata"))).build()
  val result=auth.authorize(request).await()
  if(result.hasResolution()){
   resolution.launch(IntentSenderRequest.Builder(requireNotNull(result.pendingIntent)).build())
   "Waiting for consent"
  }else connect(result.accessToken)
 }}else{
  Go("Disconnect $account"){task{
   withContext(Dispatchers.IO){disableDaily()}
   drive=null;rows=emptyList();account=""
   CredentialManager.create(this@Cloud).clearCredentialState(ClearCredentialStateRequest())
   "Disconnected"
  }}
  if(pass.length>=12)Go("Upload encrypted backup"){task{
   val archive=snapshot()
   withContext(Dispatchers.IO){d.save(Vault.pack(com.google.gson.Gson().toJson(archive).toByteArray(),pass))}
   prefs.edit().putLong("uploaded",now()).apply()
   rows=withContext(Dispatchers.IO){d.list()}
   "Upload verified"
  }}
  rows.forEach{r->
   Text(r.name)
   if(pass.length>=12)Go("Preview cloud restore"){task{
    val a=withContext(Dispatchers.IO){decodeArchive(Vault.unpack(d.read(r),pass))}
    a.validate()
    preview(a)
    "Verified ${a.nights.size} windows, ${a.entries.size} entries and ${a.events.size} events. Merge above."
   }}
   var confirm by remember(r){mutableStateOf(false)}
   TextButton({if(confirm)task{withContext(Dispatchers.IO){d.delete(r)};rows=rows-r;"Deleted"}else confirm=true}){Text(if(confirm)"Permanently delete this backup?" else "Delete")}
  }
 }
 key(account,d){Daily(if(d==null)null else account,pass,journal,logs)}
 Text(status)
}
