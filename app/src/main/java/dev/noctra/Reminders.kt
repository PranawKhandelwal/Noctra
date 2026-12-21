package dev.noctra

import android.app.*
import android.content.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit

data class ScheduleRules(val weekday:Int,val weekend:Int,val goal:Int,val wind:Int,
 val overrideDay:Long=Long.MIN_VALUE,val overrideWake:Int=0){
 fun wake(day:LocalDate,zone:ZoneId):ZonedDateTime{
  val minutes=when{
   day.toEpochDay()==overrideDay->overrideWake
   day.dayOfWeek.value>=6->weekend
   else->weekday
  }
  return day.atTime(minutes/60,minutes%60).atZone(zone)
 }
 fun upcoming(at:ZonedDateTime,early:Int=0):ZonedDateTime=
  (0L..3L).map{wake(at.toLocalDate().plusDays(it),at.zone).minusMinutes(goal.toLong()+early)}
   .first{it.isAfter(at)}
}
fun Context.schedule()=ScheduleRules(prefs.getInt("weekday",420),prefs.getInt("weekend",420),
 prefs.getInt("goal",480),prefs.getInt("wind",30),prefs.getLong("overrideDay",-1),prefs.getInt("overrideWake",420))

fun Context.enqueueReminder(kind:String,at:Long,id:String=""){
 val request=OneTimeWorkRequestBuilder<ReminderWorker>()
  .setInputData(workDataOf("kind" to kind,"at" to at,"id" to id))
  .setInitialDelay((at-now()).coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
 WorkManager.getInstance(this).enqueueUniqueWork(kind,ExistingWorkPolicy.REPLACE,request)
}
fun Context.planReminders(){
 val rules=schedule()
 val instant=ZonedDateTime.now()
 for(k in listOf("bed","windDown")){
  if(!prefs.getBoolean(k,false)||prefs.getBoolean("vacation",false)){
   WorkManager.getInstance(this).cancelUniqueWork(k)
  }else enqueueReminder(k,rules.upcoming(instant,if(k=="bed")0 else rules.wind).toInstant().toEpochMilli())
 }
}
class ClockChange:BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){
  if(intent.action==Intent.ACTION_TIME_CHANGED||intent.action==Intent.ACTION_TIMEZONE_CHANGED)context.planReminders()
 }
}
fun Context.alert(id:Int,title:String,body:String){
 val nm=getSystemService(NotificationManager::class.java)
 if(!nm.areNotificationsEnabled())return
 nm.createNotificationChannel(NotificationChannel("reminders","Schedule and morning reports",NotificationManager.IMPORTANCE_DEFAULT))
 val n=Notification.Builder(this,"reminders").setSmallIcon(R.drawable.moon).setContentTitle(title)
  .setContentText(body).setContentIntent(openApp()).setAutoCancel(true)
  .setVisibility(Notification.VISIBILITY_PRIVATE).build()
 nm.notify(id,n)
}
class ReminderWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
 override suspend fun doWork():Result{
  val c=applicationContext
  val k=inputData.getString("kind")?:return Result.failure()
  val late=now()-inputData.getLong("at",0)
  val active=c.app.q.running()
  if(k=="nap"){
   if(late in 0..30*MIN&&active!=null&&active.id==inputData.getString("id")&&c.prefs.getBoolean("napReminder",false))
    c.alert(8,"Nap timer","Open Noctra to finish your nap.")
  }else if(c.prefs.getBoolean(k,false)&&!c.prefs.getBoolean("vacation",false)){
   if(late in 0..20*MIN&&active==null)c.alert(if(k=="bed")9 else 10,
    if(k=="bed")"Your bedtime" else "Time to wind down","Open your evening routine.")
   val s=c.schedule()
   val next=s.upcoming(ZonedDateTime.now().plusSeconds(2),if(k=="bed")0 else s.wind)
   val request=OneTimeWorkRequestBuilder<ReminderWorker>()
    .setInitialDelay(Duration.between(Instant.now(),next.toInstant()))
    .setInputData(workDataOf("kind" to k,"at" to next.toInstant().toEpochMilli())).build()
   WorkManager.getInstance(c).enqueueUniqueWork(k,ExistingWorkPolicy.APPEND_OR_REPLACE,request)
  }
  return Result.success()
 }
}
@Composable fun Main.Option(key:String,title:String,initial:Boolean=false,changed:(Boolean)->Unit={}){
 var enabled by remember(key){mutableStateOf(prefs.getBoolean(key,initial))}
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
  Text(title,Modifier.weight(1f))
  Switch(enabled,{enabled=it;prefs.edit().putBoolean(key,it).apply();changed(it)})
 }
}
@Composable fun Main.Reminders(){
 CardBox{
  Title("Notifications")
  Small("Android may delay reminders. Set a separate alarm if you need to wake at a specific time.")
  Option("bed","Bedtime"){planReminders()}
  Option("windDown","Wind down"){planReminders()}
  Option("vacation","Vacation · pause evening reminders"){planReminders()}
  Option("summary","Morning summary")
 }
 CardBox{
  Title("Naps")
  Option("napReminder","Nap timer")
  var nap by remember{mutableIntStateOf(prefs.getInt("nap",20))}
  Step("Nap · $nap min",nap,5..180,5){nap=it;prefs.edit().putInt("nap",it).apply()}
 }
 Fold("calendar","Change tomorrow’s wake time","One day only"){
  val tomorrow=LocalDate.now().plusDays(1).toEpochDay()
  var override by remember{mutableStateOf(schedule().overrideDay==tomorrow)}
  var wake by remember{mutableIntStateOf(schedule().overrideWake)}
  Step("Tomorrow only · ${clock(wake)}",wake,0..1439,15){
   wake=it
   if(override){prefs.edit().putInt("overrideWake",wake).apply();planReminders()}
  }
  Go(if(override)"Remove one-day override" else "Use tomorrow’s wake time"){
   override=!override
   prefs.edit().putLong("overrideDay",if(override)tomorrow else -1L).putInt("overrideWake",wake).apply()
   planReminders()
  }
 }
}
