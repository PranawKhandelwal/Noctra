package dev.noctra

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import androidx.health.connect.client.*
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

class Rationale:Activity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  setContentView(TextView(this).apply{
   setPadding(48,120,48,48)
   text="Noctra uses sleep access to copy sleep windows into local history on request. Only confirmed windows you choose are written, without stages. Delete app data in Android Settings. Health Connect manages its own copies and permissions."
  })
 }
}
@Composable fun Main.Health(n:Night?=null){
 if(HealthConnectClient.getSdkStatus(this)!=HealthConnectClient.SDK_AVAILABLE){
  Text("Health Connect unavailable")
  return
 }
 val scope=rememberCoroutineScope()
 var status by remember{mutableStateOf("")}
 val permission=if(n==null)HealthPermission.getReadPermission(SleepSessionRecord::class) else HealthPermission.getWritePermission(SleepSessionRecord::class)
 fun perform(){scope.launch{
  status=try{
   val client=HealthConnectClient.getOrCreate(this@Health)
   if(n==null){
    var count=0
    var token:String?=null
    val end=Instant.now()
    do{
     val page=client.readRecords(ReadRecordsRequest(SleepSessionRecord::class,TimeRangeFilter.between(end.minus(29,ChronoUnit.DAYS),end),pageToken=token))
     for(r in page.records){
      if(r.metadata.dataOrigin.packageName==packageName)continue
      val a=r.startTime.toEpochMilli()
      val b=r.endTime.toEpochMilli()
      if(app.q.matches(a,b).isEmpty()&&app.q.add(Night(id="health/"+r.metadata.id,start=a,finish=b,slot=null,source="Health · "+r.metadata.dataOrigin.packageName))!=-1L)count++
     }
     token=page.pageToken
    }while(token!=null)
    "Imported $count non-overlapping windows"
   }else{
    require(n.confirmed&&n.finish!=null)
    client.insertRecords(listOf(SleepSessionRecord(startTime=Instant.ofEpochMilli(n.begin()),endTime=Instant.ofEpochMilli(n.end()),startZoneOffset=null,endZoneOffset=null,
     metadata=Metadata.manualEntry(clientRecordId=n.id,clientRecordVersion=now()))))
    "Saved to Health Connect"
   }
  }catch(e:Exception){"Health Connect: "+e.message}
 }}
 val request=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()){if(permission in it)perform()else status="Access declined"}
 Go(if(n==null)"Import 29 days from Health Connect" else "Send confirmed window to Health Connect"){
  request.launch(setOf(permission))
 }
 Text(status)
}
