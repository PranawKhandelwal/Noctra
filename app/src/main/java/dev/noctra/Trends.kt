package dev.noctra

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import kotlin.math.*

fun meanSpan(rows:List<Night>)=rows.map{it.end()-it.begin()}.takeIf{it.isNotEmpty()}?.average()?.toLong()
fun midpointMinutes(t:List<Int>):Int?{
 if(t.isEmpty())return null
 val means=t.map{Math.floorMod(it+720,1440)}
 return Math.floorMod(means.sorted()[means.size/2]+720,1440)
}
data class Trend(val posts:Map<String,Int>,val hours:Map<Int,Int>,val used:Long,val checks:Int,val observed:Long)
fun analyze(nights:List<Night>,events:List<Event>):Trend{
 val apps=mutableMapOf<String,Int>()
 val hours=mutableMapOf<Int,Int>()
 var used=0L
 var checks=0
 var observed=0L
 for(n in nights){
  val begin=n.begin()
  val finish=n.end()
  var i=events.binarySearch{if(it.at<begin)-1 else 1}.inv()
  val offset=i
  while(i<events.size&&events[i].at<finish){
   val e=events[i++]
   if(e.kind=="notification"){
    apps[e.detail]=(apps[e.detail]?:0)+1
    val hour=Instant.ofEpochMilli(e.at).atZone(ZoneId.of(n.zone)).hour
    hours[hour]=(hours[hour]?:0)+1
   }
  }
  val stats=activity(events.subList(offset,i),begin,finish)
  used+=stats.used
  checks+=stats.intervals.size
  observed+=stats.observed
 }
 return Trend(apps,hours,used,checks,observed)
}
@Composable fun Main.Patterns(rows:List<Night>,days:Int,goal:Int){
 val cutoff=remember(days,rows){now()-days*1440*MIN}
 val recent=rows.filter{it.end()>=cutoff&&it.source!="Nap"}
 if(recent.isEmpty())return
 val old=rows.filter{it.end() in (cutoff-days*1440*MIN) until cutoff&&it.source!="Nap"}
 val events by remember(cutoff){app.q.events(recent.minOf{it.begin()},recent.maxOf{it.end()})}.collectAsStateWithLifecycle(emptyList())
 val journal by remember{app.q.journal()}.collectAsStateWithLifecycle(emptyList())
 val trend=remember(events,recent){analyze(recent,events)}
 val usual=midpointMinutes(recent.map{localMinute(it.begin(),it.zone)})!!
 val waking=midpointMinutes(recent.map{localMinute(it.end(),it.zone)})!!
 val spread=recent.map{distance(usual,localMinute(it.begin(),it.zone))}.average().roundToInt()
 val split=recent.partition{it.calendarDate().dayOfWeek.value<6}
 val moods=journal.filter{it.at>=cutoff}
 val evidence=recent.mapNotNull{it.evidence}
 CardBox{
  Big("Compare periods")
  Row{
   listOf("Current" to recent,"Previous" to old).forEach{(label,list)->
    Column(Modifier.weight(1f)){
     Text(label)
     Text(meanSpan(list)?.let{duration(it)}?:"No records")
     Text("${list.size} nights")
    }
   }
  }
  Text("Typical timing · ${clock(usual)} to ${clock(waking)}")
  Text("Average bedtime deviation · $spread min")
  Text("Weekdays · ${meanSpan(split.first)?.let{duration(it)}?:"—"}")
  Text("Weekends · ${meanSpan(split.second)?.let{duration(it)}?:"—"}")
  val naps=rows.filter{it.end()>=cutoff&&it.source=="Nap"}
  if(naps.isNotEmpty())Text("${naps.size} naps · ${duration(naps.sumOf{it.end()-it.begin()})} total")
  if(moods.isNotEmpty())Text("${moods.size} entries · Mood %.1f/5".format(moods.map{it.mood}.average()))
  if(evidence.isNotEmpty())Text("Average heuristic evidence · ${evidence.average().roundToInt()}/100")
  val atGoal=recent.count{it.end()-it.begin()>=goal*MIN}
  if(atGoal>0)Text("Reached your target on $atGoal recorded nights.")
 }
 CardBox{
  Big("Overnight activity")
  if(trend.observed>0){
   Text("${duration(trend.used)} possible activity · ${trend.checks} interaction intervals")
   Text("Inferred state spans ${100*trend.observed/recent.sumOf{it.end()-it.begin()}.coerceAtLeast(1)}% of recorded time. Missing events can distort this figure.")
  }else Text("No observed phone intervals for this period.")
  if(trend.posts.isEmpty())Text("No retained notification observations.")
  else{
   Text("Posts by local hour · tap an hour for totals")
   var selected by remember{mutableIntStateOf(0)}
   val peak=trend.hours.values.max()
   repeat(4){r->Row{
    repeat(6){c->
     val h=r*6+c
     val weight=(trend.hours[h]?:0).toFloat()/peak
     Box(Modifier.weight(1f).heightIn(min=48.dp).background(lilac.copy(.08f+.6f*weight),panel).clickable{selected=h},contentAlignment=Alignment.Center){Text("%02d".format(h))}
    }
   }}
   Text("${clock(selected*60)} · ${trend.hours[selected]?:0} notifications")
   trend.posts.entries.sortedByDescending{it.value}.take(8).forEach{Text("${it.key} · ${it.value}")}
  }
 }
}
