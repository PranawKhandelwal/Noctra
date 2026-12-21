package dev.noctra

import java.time.*
import kotlin.math.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*

fun localMinute(t:Long,zone:String=zone())=Instant.ofEpochMilli(t).atZone(ZoneId.of(zone)).toLocalTime().toSecondOfDay()/60
fun clock(minutes:Int)=LocalTime.ofSecondOfDay(Math.floorMod(minutes,1440)*60L).toString()
fun distance(a:Int,b:Int)=abs(Math.floorMod(a-b+720,1440)-720)
fun typical(rows:List<Night>,weekend:Boolean):Int?{
 val values=rows.filter{it.confirmed&&it.source!="Nap"&&!it.rejected&&it.end()-it.begin() in 120*MIN..840*MIN}
  .filter{(Instant.ofEpochMilli(it.begin()).atZone(ZoneId.of(it.zone)).dayOfWeek.value>=6)==weekend}
  .sortedByDescending{it.start}.take(28).map{localMinute(it.begin(),it.zone)}
 if(values.size<3)return null
 return values.minByOrNull{candidate->values.mapIndexed{i,v->min(180,distance(candidate,v))/(1.0+i*.12)}.sum()}
}
data class ActivityStats(val used:Long,val observed:Long,val intervals:List<LongRange>)
fun activity(events:List<Event>,start:Long,end:Long):ActivityStats{
 var state="unknown"
 var previous=start
 var observed=0L
 var used=0L
 val spans=mutableListOf<LongRange>()
 for(e in events.filter{it.at in start..end}+Event(at=end,kind="gap")){
  val next=when(e.kind){
   "off","resume"->"off"
   "unlock","interaction","pause"->"active"
   "gap"->"unknown"
   else->continue
  }
  if(next==state)continue
  if(state!="unknown")observed+=e.at-previous
  if(state=="active"){used+=e.at-previous;spans+=previous..e.at}
  previous=e.at;state=next
 }
 return ActivityStats(used,observed,spans)
}
@Composable fun Main.Schedule(){
 CardBox{
  Title("Wake-up times")
  for((key,label) in listOf("weekday" to "Weekday","weekend" to "Weekend")){
   var wake by remember{mutableIntStateOf(prefs.getInt(key,420))}
   LinkRow("sun",label,"Wake at ${clock(wake)} · Bed at ${clock(wake-prefs.getInt("goal",480))}",peach,"edit"){
    android.app.TimePickerDialog(this@Schedule,{_,h,m->
     wake=h*60+m
     prefs.edit().putInt(key,wake).apply()
     planReminders()
    },wake/60,wake%60,true).show()
   }
  }
  HorizontalDivider(color=secondary.copy(.16f))
  var wind by remember{mutableIntStateOf(prefs.getInt("wind",30))}
  Step("Wind down · $wind min",wind,0..180,5){wind=it;prefs.edit().putInt("wind",it).apply();planReminders()}
  var routine by remember{mutableStateOf(prefs.getString("routine","").orEmpty())}
  OutlinedTextField(routine,{routine=it;prefs.edit().putString("routine",it).apply()},label={Text("Routine · one step per line")})
 }
}
@Composable fun Main.Plan(goal:Int,time:Long){
 val date=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
 val next=schedule().upcoming(date)
 val at=next.toInstant().toEpochMilli()
 CardBox{
  Title("Tonight")
  Small("Wind down at ${stamp(at-prefs.getInt("wind",30)*MIN)}")
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   Metric("moon","Bedtime",stamp(at),lilac)
   Metric("sun","Wake-up",stamp(at+goal*MIN),peach)
  }
  prefs.getString("routine","").orEmpty().lines().filter{it.isNotBlank()}.forEach{item->
   val key="routine.$item"
   val day=next.toLocalDate().toEpochDay()
   var checked by remember(key,day){mutableStateOf(prefs.getLong(key,-1)==day)}
   Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked,{checked=it;prefs.edit().putLong(key,if(it)day else -1).apply()});Text(item)}
  }
 }
}
@Composable fun Score(n:Night,events:List<Event>,rows:List<Night>,goal:Int,mood:Int?){
 val stats=activity(events,n.begin(),n.end())
 val span=n.end()-n.begin()
 if(span<=0)return
 val goalPoints=(40*min(1.0,span.toDouble()/(goal*MIN))).roundToInt()
 val typical=typical(rows.filter{it.start<n.start},Instant.ofEpochMilli(n.begin()).atZone(ZoneId.of(n.zone)).dayOfWeek.value>=6)
 val consistency=typical?.let{(25*(1-distance(localMinute(n.begin(),n.zone),it)/120.0).coerceAtLeast(0.0)).roundToInt()}
 val free=if(stats.observed>=span*.8)(25*(1-stats.used.toDouble()/stats.observed)).roundToInt() else null
 val total=goalPoints+(consistency?:0)+(free?:0)+(mood?:0)*2
 val possible=40+(if(consistency!=null)25 else 0)+(if(free!=null)25 else 0)+(if(mood!=null)10 else 0)
 CardBox{
  Big("Noctra · ${(100.0*total/possible).roundToInt()}")
  Text("Habit score · available points scaled to 100. No medical meaning.")
  Text("Goal $goalPoints/40 · capped at target")
  if(consistency!=null)Text("Timing $consistency/25 · falls to zero at two hours from typical bedtime")
  if(free!=null)Text("Phone-free $free/25 · proportion of observed time")
  if(mood!=null)Text("Mood ${2*mood}/10 · rating × 2")
  Text("Inferred phone activity ${duration(stats.used)} · quiet ${duration(stats.observed-stats.used)}. Missing transitions can distort these estimates.")
  stats.intervals.take(12).forEach{Text("Possible check · ${stamp(it.first)} – ${stamp(it.last)}")}
 }
}
