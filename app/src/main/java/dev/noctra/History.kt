package dev.noctra

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.withTransaction
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.*

fun Night.calendarDate()=Instant.ofEpochMilli(end()).atZone(ZoneId.of(zone)).toLocalDate()
fun Night.parts(at:Long):List<Night>{
 require(finish!=null&&at-begin()>=MIN&&end()-at>=MIN)
 return listOf(copy(correctedStart=begin(),correctedEnd=at,confirmed=true),
  Night(start=at,finish=end(),source=source,slot=null,zone=zone,confirmed=true))
}
fun Night.merged(next:Night):Night{
 require(finish!=null&&next.finish!=null&&end()<=next.begin()&&next.begin()-end()<=6*60*MIN)
 require((source=="Nap")== (next.source=="Nap"))
 return copy(correctedStart=begin(),correctedEnd=next.end(),confirmed=true)
}
@Composable fun Main.Tools(n:Night,history:List<Night>,route:(String)->Unit){
 val scope=rememberCoroutineScope()
 val next=history.filter{it.finish!=null&&it.begin()>=n.end()&&it.id!=n.id}.minByOrNull{it.begin()}
 var action by remember(n){mutableStateOf("")}
 var fraction by remember(n){mutableFloatStateOf(.5f)}
 val split=n.begin()+((n.end()-n.begin())*fraction.toDouble()).toLong()
 var error by remember{mutableStateOf("")}
 CardBox{
  Title("Session tools")
  if(n.end()-n.begin()>=2*MIN){
   Text("Split at ${stamp(split,"MMM d, HH:mm")}")
   Slider(fraction,{fraction=it},valueRange=.01f.. .99f)
   if(split-n.begin()>=MIN&&n.end()-split>=MIN)Go("Split window"){action="Split"}
  }
  if(next!=null&&runCatching{n.merged(next)}.isSuccess)
   Go("Merge with ${stamp(next.begin(),"MMM d, HH:mm")}"){action="Merge"}
  TextButton({action="Delete"}){Text("Delete session")}
  if(error.isNotBlank())Text(error)
 }
 if(action.isNotEmpty())AlertDialog(onDismissRequest={action=""},title={Text("$action session?")},
  text={Text(when(action){
   "Delete"->"Removes this session. Journal entries and raw observations remain. Automatic review may detect the same window again."
   "Merge"->"The gap between the windows will count toward the combined duration. Both journal entries remain."
   else->"Create two confirmed windows. Your journal stays with the first."
  })},dismissButton={TextButton({action=""}){Text("Cancel")}},
  confirmButton={TextButton({
   val op=action
   action=""
   scope.launch{
    try{
     app.db.withTransaction{
      val current=app.q.nights().first()
      check(n in current)
      when(op){
       "Delete"->app.q.delete(n)
       "Merge"->{
        val other=requireNotNull(next)
        check(other in current)
        app.q.save(n.merged(other))
        app.q.save(other.copy(rejected=true))
       }
       else->{
        val (left,right)=n.parts(split)
        app.q.save(left)
        check(app.q.add(right)!=-1L)
       }
      }
     }
     route("Insights")
    }catch(e:Exception){error="Could not update the session. Reopen the report and try again."}
   }
  }){Text(action)}})
}
@Composable fun Main.Calendar(rows:List<Night>,goal:Int,open:(String)->Unit){
 var month by remember{mutableStateOf(YearMonth.now())}
 var date by remember{mutableStateOf(LocalDate.now())}
 var metric by remember{mutableIntStateOf(0)}
 val entries by remember{app.q.journal()}.collectAsStateWithLifecycle(emptyList())
 val zone=ZoneId.systemDefault()
 val events by remember(month){app.q.events(month.atDay(1).minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli(),month.plusMonths(1).atDay(2).atStartOfDay(zone).toInstant().toEpochMilli())}.collectAsStateWithLifecycle(emptyList())
 val grouped=remember(rows){rows.groupBy{it.calendarDate()}}
 CardBox{
  Row(verticalAlignment=Alignment.CenterVertically){
   TextButton({month=month.minusMonths(1);date=month.atDay(1)}){Text("‹",fontSize=24.sp)}
   Text(month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy")),Modifier.weight(1f))
   TextButton({month=month.plusMonths(1);date=month.atDay(1)},enabled=month<YearMonth.now()){Text("›",fontSize=24.sp)}
  }
  val metrics=listOf("Duration · hours","Goal achieved · %","Mood · 1–5","Notifications","Bedtime")
  var picking by remember{mutableStateOf(false)}
  Box{
   OutlinedButton({picking=true},Modifier.fillMaxWidth()){
    Text(metrics[metric],Modifier.weight(1f))
    Glyph("down",accent,18)
   }
   DropdownMenu(expanded=picking,onDismissRequest={picking=false}){
    metrics.forEachIndexed{i,label->DropdownMenuItem(text={Text(label)},onClick={metric=i;picking=false})}
   }
  }
  Column(Modifier.fillMaxWidth()){
   Row(Modifier.fillMaxWidth()){listOf("M","T","W","T","F","S","S").forEach{Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it)}}}
   val first=month.atDay(1).dayOfWeek.value-1
   repeat((first+month.lengthOfMonth()+6)/7){week->
    Row{
     repeat(7){col->
      val d=week*7+col-first+1
      if(d !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f).height(54.dp))
      else{
       val day=month.atDay(d)
       val n=grouped[day]?.maxByOrNull{it.end()-it.begin()}
       val label=n?.let{
        when(metric){
         0->"%.1f".format((it.end()-it.begin())/(60.0*MIN))
         1->((it.end()-it.begin())*100/(goal*MIN)).toString()
         2->entries.find{e->e.id==it.id}?.mood?.toString()
         3->events.count{e->e.at in it.begin()..it.end()&&e.kind=="notification"}.toString()
         else->stamp(it.begin())
        }
       }
       Column(Modifier.weight(1f).heightIn(min=54.dp).background(lilac.copy(if(date==day).4f else if(n!=null).12f else 0f),panel).clickable{date=day},horizontalAlignment=Alignment.CenterHorizontally){
        Text("$d")
        Text(label?:"·",fontSize=11.sp)
       }
      }
     }
    }
   }
  }
  Small(date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM"))+" · Wake date")
  grouped[date]?.forEach{n->History(n){open(n.id)}}?:Text("No recorded windows.")
 }
}
