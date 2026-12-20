package dev.noctra

import android.app.*
import androidx.glance.appwidget.updateAll
import android.content.*
import android.service.notification.*
import android.service.quicksettings.TileService
import androidx.room.withTransaction
import kotlinx.coroutines.*

fun Context.openApp()=PendingIntent.getActivity(this,0,Intent(this,Main::class.java),PendingIntent.FLAG_IMMUTABLE)
fun Context.notice(label:String):Notification.Builder{
 getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("night","Night controls",NotificationManager.IMPORTANCE_LOW))
 return Notification.Builder(this,"night").setSmallIcon(R.drawable.moon).setContentTitle(label).setContentIntent(openApp()).setOnlyAlertOnce(true)
}
suspend fun Noctra.track(command:String,expected:String?=null){
 var finished:Night?=null
 var began:Night?=null
 val actionTime=now()
 if(command=="end")runCatching{reconcile()}
 db.withTransaction{
  val n=q.running()
  if(expected!=null&&n?.id!=expected)return@withTransaction
  val t=actionTime
  when(command){
   "Manual","Nap"->if(n==null){
    val row=Night(start=t,source=command)
    q.add(row)
    began=row
    q.log(Event(at=t,kind=command))
   }
   "end"->if(n!=null&&t>=n.start){
    val row=n.copy(finish=t,slot=null)
    q.save(row)
    finished=row
    q.log(Event(at=t,kind="end"))
   }
   "pause","resume"->if(n!=null)q.log(Event(at=t,kind=command))
  }
 }
 began?.takeIf{it.source=="Nap"&&prefs.getBoolean("napReminder",false)}?.let{
  enqueueReminder("nap",it.start+prefs.getInt("nap",20)*MIN,it.id)
 }
 finished?.let{
  if(it.source=="Nap")androidx.work.WorkManager.getInstance(this).cancelUniqueWork("nap")
  else if(prefs.getBoolean("summary",false))alert(11,"Morning report",duration(it.end()-it.begin())+" recorded · Review your night")
 }
 refresh()
 NightWidget().updateAll(this)

}
suspend fun Noctra.refresh(){
 val n=q.running()
 val manager=getSystemService(NotificationManager::class.java)
 if(n==null||!manager.areNotificationsEnabled()){manager.cancel(5);return}
 val paused=q.since(n.start).lastOrNull{it.kind in listOf("pause","resume")}?.kind=="pause"
 fun button(key:String,title:String)=Notification.Action.Builder(null,title,PendingIntent.getBroadcast(this,key.hashCode(),
  Intent(this,Action::class.java).setAction(key).putExtra("id",n.id),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
 manager.notify(5,notice(if(paused)"Temporarily awake" else "Noctra · ${n.source}")
  .setOngoing(true).setWhen(n.start).setUsesChronometer(true)
  .addAction(button("end","I'm awake")).addAction(if(paused)button("resume","Resume sleep")else button("pause","Temporarily awake")).build())
}
class Action:BroadcastReceiver(){
 override fun onReceive(c:Context,i:Intent){
  val pending=goAsync()
  c.app.scope.launch{try{c.app.track(i.action.orEmpty(),i.getStringExtra("id"))}finally{pending.finish()}}
 }
}
class Tile:TileService(){
 override fun onStartListening(){update(false)}
 override fun onClick(){unlockAndRun{update(true)}}
 fun update(toggle:Boolean){app.scope.launch{
  val n=app.q.running()
  if(toggle)app.track(if(n==null)"Manual" else "end",n?.id)
  val active=app.q.running()!=null
  withContext(Dispatchers.Main){qsTile?.apply{state=if(active)2 else 1;label=if(active)"End sleep" else "Noctra";updateTile()}}
 }}
}
class Listener:NotificationListenerService(){
 override fun onListenerDisconnected(){app.scope.launch{app.q.log(Event(kind="gap",detail="Notification access disconnected"))}}
 override fun onNotificationPosted(s:StatusBarNotification){
  if(s.packageName==packageName||s.isOngoing||s.packageName in prefs.getString("exclude","").orEmpty().split(","))return
  val key=s.key
  val row=Event("post/${java.util.UUID.nameUUIDFromBytes(key.toByteArray())}/${s.postTime}",s.postTime,"notification",s.packageName,"listener")
  if(!seen.add(key))return
  app.scope.launch{
   if(app.q.running()==null&&!prefs.getBoolean("auto",false))return@launch
   app.q.log(row)
  }
 }
 private val seen=java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
 override fun onNotificationRemoved(s:StatusBarNotification){seen.remove(s.key)}
}


