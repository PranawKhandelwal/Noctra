package dev.noctra

import android.accounts.Account
import android.content.Context
import android.security.keystore.*
import android.util.Base64
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.room.withTransaction
import androidx.work.*
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

private const val DAILY="daily-drive"
data class Plan(val account:String,val password:String,val journal:Boolean,val logs:Boolean,val wifi:Boolean,val keep:Int,val group:String=uid())
class DeviceKey(private val alias:String=DAILY){
 private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
 fun clear(){store().deleteEntry(alias)}
 fun wrap(plan:Plan):String{
  val key=KeyGenerator.getInstance("AES","AndroidKeyStore").apply{
   init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setKeySize(256).build())
  }.generateKey()
  val cipher=Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.ENCRYPT_MODE,key)
  return Base64.encodeToString(cipher.iv+cipher.doFinal(Gson().toJson(plan).toByteArray()),Base64.NO_WRAP)
 }
 fun unwrap(encoded:String):Plan{
  val bytes=Base64.decode(encoded,Base64.NO_WRAP)
  val cipher=Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.DECRYPT_MODE,store().getKey(alias,null),GCMParameterSpec(128,bytes.copyOf(12)))
  return Gson().fromJson(cipher.doFinal(bytes,12,bytes.size-12).decodeToString(),Plan::class.java)
 }
}
fun Context.disableDaily(){
 prefs.edit().remove(DAILY).remove("dailyStatus").apply()
 WorkManager.getInstance(this).cancelUniqueWork(DAILY)
 DeviceKey().clear()
}
suspend fun Context.enableDaily(plan:Plan){
 require(plan.password.length>=12&&plan.keep in 2..30&&plan.account.isNotBlank())
 val encoded=DeviceKey().wrap(plan)
 check(prefs.edit().putString(DAILY,encoded).putString("dailyStatus","Scheduled").commit())
 val request=PeriodicWorkRequestBuilder<DailyWorker>(1,TimeUnit.DAYS)
  .setInitialDelay(1,TimeUnit.DAYS)
  .setConstraints(Constraints.Builder().setRequiredNetworkType(if(plan.wifi)NetworkType.UNMETERED else NetworkType.CONNECTED).build())
  .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,15,TimeUnit.MINUTES).build()
 WorkManager.getInstance(this).enqueueUniquePeriodicWork(DAILY,ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,request).await()
}
fun automaticCopies(rows:List<Remote>,group:String,keep:Int):List<Remote>{
 require(group.isNotBlank()&&keep in 2..30)
 return rows.filter{it.name.startsWith("Noctra-auto-$group-")}.drop(keep)
}
class DailyWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
 override suspend fun doWork():Result=withContext(Dispatchers.IO){
  val c=applicationContext
  val config=c.prefs.getString(DAILY,null)?:return@withContext Result.success()
  fun enabled()=!isStopped&&c.prefs.getString(DAILY,null)==config
  fun report(s:String){if(enabled())c.prefs.edit().putString("dailyStatus",s).apply()}
  try{
   val plan=DeviceKey().unwrap(config)
   val auth=Identity.getAuthorizationClient(c).authorize(AuthorizationRequest.builder()
    .setAccount(Account(plan.account,"com.google"))
    .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata"))).build()).await()
   if(auth.hasResolution()||auth.accessToken==null){
    report("Google authorization expired. Reconnect and reschedule.")
    return@withContext Result.success()
   }
   val drive=Drive(requireNotNull(auth.accessToken))
   val q=c.app.q
   val data=c.app.db.withTransaction{
    Archive(2,q.nights().first().filter{it.finish!=null},if(plan.journal)q.journal().first() else emptyList(),
     if(plan.logs)q.since(0) else emptyList())
   }
   val payload=Vault.pack(Gson().toJson(data).toByteArray(),plan.password)
   if(!enabled())return@withContext Result.success()
   drive.save(payload,"auto-${plan.group}-")
   if(!enabled())return@withContext Result.success()
   c.prefs.edit().putLong("uploaded",now()).apply()
   report("Last daily upload verified")
   try{
    for(row in automaticCopies(drive.list(),plan.group,plan.keep)){
     if(enabled())drive.delete(row)
    }
   }catch(e:Exception){report("Upload verified. Old files could not be pruned.")}
   Result.success()
  }catch(e:CancellationException){throw e}
  catch(e:Exception){
   report("Daily upload failed. Check network, storage, account authorization and passphrase setup.")
   if(runAttemptCount<4)Result.retry() else Result.failure()
  }
 }
}
@Composable fun Main.Daily(account:String?,password:String,journal:Boolean,logs:Boolean){
 val scope=rememberCoroutineScope()
 var enabled by remember{mutableStateOf(prefs.contains(DAILY))}
 var wifi by remember{mutableStateOf(true)}
 var keep by remember{mutableIntStateOf(7)}
 var status by remember{mutableStateOf("")}
 val last=prefs.getLong("uploaded",0)
 if(last>0)Text("Last verified Drive upload on this device · ${stamp(last,"MMM d, HH:mm")}")
 if(enabled){
  Text(prefs.getString("dailyStatus","Scheduled").orEmpty())
  Go("Disable daily backups"){scope.launch{
   runCatching{withContext(Dispatchers.IO){disableDaily()}}.onFailure{status="Unable to remove the device key."}
   enabled=prefs.contains(DAILY)
  }}
 }else if(account!=null&&password.length>=12){
  Text("Daily encrypted copies for $account. The passphrase is protected by Android Keystore here. Keep it separately to recover on another phone.")
  Text("Include journal · $journal   Include activity · $logs")
  Go(if(wifi)"Network · unmetered only" else "Network · any connection"){wifi=!wifi}
  Step("Keep $keep scheduled copies",keep,2..30){keep=it}
  Text("Older copies from this schedule are deleted after verified uploads. Manual backups are kept.")
  Go("Enable daily encrypted backup"){scope.launch{
   val plan=Plan(account,password,journal,logs,wifi,keep)
   try{
    withContext(Dispatchers.IO){enableDaily(plan)}
    enabled=true
   }catch(e:Exception){status="Unable to schedule backup. Check device security."}
  }}
 }
 if(status.isNotBlank())Text(status)
}