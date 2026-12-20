package dev.noctra

import android.content.*
import android.provider.Settings
import android.app.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*

@Composable fun Step(label:String,v:Int,range:IntRange,step:Int=1,set:(Int)->Unit){
 Row(verticalAlignment=Alignment.CenterVertically){
  Text(label,Modifier.weight(1f))
  TextButton({set(v-step)},enabled=v-step>=range.first){Text("−")}
  TextButton({set(v+step)},enabled=v+step<=range.last){Text("+")}
 }
}
@Composable fun Main.Options(){
 CardBox{
  Big("Tracking health")
  val access=getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),packageName)==AppOpsManager.MODE_ALLOWED
  val nm=getSystemService(NotificationManager::class.java)
  var auto by remember{mutableStateOf(prefs.getBoolean("auto",false))}
  Text("Usage access reconstructs screen changes and app activity, including package names, over the previous 36 hours. Review runs periodically and when you return.")
  Go(if(access)"Manage usage access" else "Grant usage access"){startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}
  Go(if(auto)"Turn off automatic review" else "Enable automatic review"){auto=!auto;prefs.edit().putBoolean("auto",auto).apply();app.scope.launch{app.reconcile()}}
  Text("Allow notifications for elapsed time and sleep controls.")
  Go(if(nm.areNotificationsEnabled())"Manage controls" else "Allow sleep controls"){
   if(android.os.Build.VERSION.SDK_INT>=33&&!nm.areNotificationsEnabled())requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),1)
   else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
  }
  Text("Optional notification access records package and time, excluding ongoing posts. Message text is never saved.")
  Go(if(nm.isNotificationListenerAccessGranted(ComponentName(this@Options,Listener::class.java)))"Manage listener" else "Set up notification access"){startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}
  var exclude by remember{mutableStateOf(prefs.getString("exclude","").orEmpty())}
  OutlinedTextField(exclude,{exclude=it;prefs.edit().putString("exclude",it).apply()},label={Text("Exclude packages, comma separated")})
  Text("After force-stop, reopen Noctra. Battery restrictions on ${android.os.Build.MANUFACTURER} can delay collection. Missing events may affect estimates.")
  prefs.getString("error",null)?.let{Text(it)}
 }
 CardBox{
  Big("Detection")
  Option("v2","Version 2 · use recent patterns and unlocked apps",true)
  Option("learn","Learn from confirmed nights",true)
  Option("silent","Consider silent mode and DND",true)
  Option("charge","Consider charging",true)
  Option("autoNap","Suggest afternoon naps")
  Text("Nap review uses version 2 with automatic tracking, a recent interaction, a lock and a quiet ringer. Naps stay separate from nights.")
  var threshold by remember{mutableIntStateOf(prefs.getInt("threshold",70))}
  Step("Minimum evidence · $threshold",threshold,55..95,5){threshold=it;prefs.edit().putInt("threshold",it).apply()}
  var reset by remember{mutableStateOf(false)}
  TextButton({prefs.edit().putLong("learnSince",now()).apply();reset=true}){Text(if(reset)"Patterns reset" else "Reset learned patterns")}
  for((k,label,default) in listOf(Triple("idle","Quiet minutes",30),Triple("wake","Wake minutes",10),Triple("from","Start hour",22),Triple("until","End hour",8),Triple("days","Event retention days",30))){
   var v by remember{mutableIntStateOf(prefs.getInt(k,default))}
   Step("$label · $v",v,when(k){"days"->1..365;"idle","wake"->5..120;else->0..23},if(k=="idle"||k=="wake")5 else 1){v=it;prefs.edit().putInt(k,it).apply()}
  }
 }
 Privacy()
 Health()
 Backup()
}
@Composable fun History(n:Night,open:()->Unit){
 OutlinedButton(open,Modifier.fillMaxWidth()){Text("${stamp(n.start,"EEE d MMM")}   ·   ${n.source}   ·   ${duration(n.end()-n.begin())}")}
}
@Composable fun Main.Insights(done:List<Night>,goal:Int,open:(String)->Unit){
 Big("Your patterns")
 Calendar(done,goal,open)
 var days by remember{mutableIntStateOf(7)}
 Row{listOf(1,7,30,365).forEach{TextButton({days=it}){Text(if(it==days)"[$it d]" else "$it d")}}}
 val period=done.filter{it.end()>now()-days*1440*MIN}
 val nights=period.filter{it.source!="Nap"}
 Text("${nights.size} nights · ${period.size-nights.size} naps")
 if(nights.isNotEmpty()){
  val spans=nights.map{it.end()-it.begin()}
  CardBox{
   Big(duration(spans.average().toLong())+" average")
   Text("${spans.count{it>=goal*MIN}} at goal · ${duration(spans.sumOf{max(0L,goal*MIN-it)})} cumulative shortfall")
   nights.take(14).forEach{n->
    Column(Modifier.clickable{open(n.id)}){
     Text(stamp(n.start,"MMM d")+"   "+duration(n.end()-n.begin()))
     LinearProgressIndicator({((n.end()-n.begin()).toFloat()/(goal*MIN)).coerceIn(0f,1f)},Modifier.fillMaxWidth())
    }
   }
  }
 }else Text("No completed nights in this period.")
 var search by remember{mutableStateOf("")}
 OutlinedTextField(search,{search=it},label={Text("History · date or source")})
 done.filter{(stamp(it.start,"yyyy-MM-dd")+" "+it.source).contains(search,true)}.forEach{n->History(n){open(n.id)}}
}
@Composable fun Main.Report(n:Night,goal:Int,route:(String)->Unit){
 val events by remember(n){app.q.events(n.begin(),n.end())}.collectAsStateWithLifecycle(emptyList())
 val scope=rememberCoroutineScope()
 var start by remember(n){mutableLongStateOf(n.begin())}
 var end by remember(n){mutableLongStateOf(n.end())}
 val history by remember{app.q.nights()}.collectAsStateWithLifecycle(emptyList())
 val moods by remember{app.q.journal()}.collectAsStateWithLifecycle(emptyList())
 Big("Morning report")
 CardBox{
  Big(duration(end-start))
  Text("${stamp(start,"MMM d · HH:mm")} — ${stamp(end,"MMM d · HH:mm")}  ·  ${n.source}")
  Text("${(end-start)*100/(goal*MIN)}% of goal · Session window, not measured sleep")
  if(n.estimate!=null&&n.source=="Nap")Text("Automatically estimated nap")
  Text("Recorded start ${stamp(n.start)} · End ${stamp(n.finish!!)}")
  n.evidence?.let{Text("Evidence $it/100 · Heuristic only")}
  n.wake?.let{w->TextButton({end=w}){Text("Use suggested wake time ${stamp(w)}")}}
  Text("${events.count{it.kind=="notification"}} posts · ${events.count{it.kind=="unlock"}} unlock events · Coverage incomplete or unknown")
  Step("Start ${stamp(start)}",0,-1..1){if(start+it*MIN<end)start+=it*MIN}
  Step("End ${stamp(end)}",0,-1..1){if(end+it*MIN>start&&end+it*MIN<=now())end+=it*MIN}
  Go(if(n.confirmed)"Save corrections" else "Confirm window"){scope.launch{app.q.save(n.copy(confirmed=true,correctedStart=start,correctedEnd=end));route("Home")}}
  if(n.confirmed&&!n.source.startsWith("Health"))Health(n)
  Go("Dream journal"){route("Journal")}
  var reject by remember{mutableStateOf(false)}
  TextButton({if(reject)scope.launch{app.q.save(n.copy(rejected=true));route("Home")}else reject=true}){Text(if(reject)"Confirm removal from history" else "Reject session")}
 }
 Tools(n,history,route)
 Score(n,events,history,goal,moods.find{it.id==n.id}?.mood)
 CardBox{
  Big("Night Replay")
  Text("Notifications are arrivals, not evidence of waking.")
  var filter by remember{mutableStateOf("")}
  OutlinedTextField(filter,{filter=it},label={Text("Filter event or package")})
  val rows=events.filter{(it.kind+" "+it.detail).contains(filter,true)}
  var pos by remember(filter){mutableIntStateOf(0)}
  var playing by remember(filter){mutableStateOf(false)}
  LaunchedEffect(playing,rows.size){while(playing&&pos<rows.lastIndex){delay(850);pos++};playing=false}
  if(rows.isEmpty())Text("No matching observations.")
  else{
   val i=pos.coerceIn(rows.indices)
   val e=rows[i]
   Text("${stamp(e.at,"HH:mm:ss")}   ${e.kind}   ${e.detail}")
   Slider(i.toFloat(),{pos=it.roundToInt()},valueRange=0f..max(1,rows.lastIndex).toFloat())
   Row{
    TextButton({pos=i-1},enabled=i>0){Text("Back")}
    TextButton({if(i==rows.lastIndex)pos=0;playing=!playing}){Text(if(playing)"Pause" else "Play")}
    TextButton({pos=i+1},enabled=i<rows.lastIndex){Text("Next")}
   }
   Text("${i+1} of ${rows.size} · ${e.origin}")
  }
 }
}
@Composable fun Main.Journal(link:String){
 val entries by remember{app.q.journal()}.collectAsStateWithLifecycle(emptyList())
 var id by remember{mutableStateOf(link.ifBlank{uid()})}
 val entry=entries.find{it.id==id}
 val scope=rememberCoroutineScope()
 Big("Dream journal")
 key(id,entry){
  var title by remember{mutableStateOf(entry?.title.orEmpty())}
  var body by remember{mutableStateOf(entry?.body.orEmpty())}
  var tags by remember{mutableStateOf(entry?.tags.orEmpty())}
  var notes by remember{mutableStateOf(entry?.notes.orEmpty())}
  var vivid by remember{mutableIntStateOf(entry?.vividness?:0)}
  var mood by remember{mutableIntStateOf(entry?.mood?:3)}
  OutlinedTextField(title,{title=it},label={Text("Dream title")})
  OutlinedTextField(body,{body=it},label={Text("Dreams and notes")},minLines=4)
  Dictate{body=(body+" "+it).trim()}
  OutlinedTextField(notes,{notes=it},label={Text("Personal notes")},minLines=2)
  Step("Vividness · "+if(vivid==0)"Unset" else "$vivid/5",vivid,0..5){vivid=it}
  OutlinedTextField(tags,{tags=it},label={Text("Tags")})
  Step("Morning mood · $mood/5",mood,1..5){mood=it}
  Go("Save entry"){scope.launch{app.q.write(Entry(id,title,body,mood,tags,entry?.at?:now(),vivid,notes))}}
  if(entry!=null){
   var deleting by remember{mutableStateOf(false)}
   TextButton({if(deleting)scope.launch{app.q.remove(entry);id=uid()}else deleting=true}){Text(if(deleting)"Delete permanently?" else "Delete")}
  }
 }
 Go("New entry"){id=uid()}
 var query by remember{mutableStateOf("")}
 OutlinedTextField(query,{query=it},label={Text("Search journal")})
 entries.filter{(it.title+it.body+it.tags+it.notes+stamp(it.at,"yyyy-MM-dd")).contains(query,true)}.forEach{e->TextButton({id=e.id}){Text(stamp(e.at,"MMM d")+" · "+e.title)}}
}


