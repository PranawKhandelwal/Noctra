package dev.noctra

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*

data class Marker(val event:Event,val count:Int=1,val until:Long?=null)
fun markers(events:List<Event>):List<Marker>{
 val rows=mutableListOf<Marker>()
 val grouped=mutableMapOf<String,Int>()
 val apps=mutableMapOf<String,Int>()
 for(e in events.sortedBy{it.at}){
  when(e.kind){
   "notification"->{
    val prev=grouped[e.detail]
    if(prev!=null&&e.at-rows[prev].event.at<5*MIN){
     rows[prev]=rows[prev].copy(count=rows[prev].count+1,until=e.at)
     continue
    }
    grouped[e.detail]=rows.size
   }
   "foreground"->apps[e.detail]=rows.size
   "background"->apps.remove(e.detail)?.let{rows[it]=rows[it].copy(until=e.at)}
   "gap"->apps.clear()
  }
  rows+=Marker(e)
 }
 return rows
}
@Composable fun Replay(events:List<Event>){
 var filter by remember{mutableStateOf("")}
 OutlinedTextField(filter,{filter=it},label={Text("Filter event or package")})
 val rows=remember(events,filter){markers(events).filter{(it.event.kind+" "+it.event.detail).contains(filter,true)}}
 if(rows.isEmpty()){Text("No matching observations.");return}
 var pos by remember(filter){mutableIntStateOf(0)}
 var zoom by remember{mutableIntStateOf(1)}
 var details by remember{mutableStateOf(false)}
 var playing by remember(filter){mutableStateOf(false)}
 val i=pos.coerceIn(rows.indices)
 val point=rows[i]
 val e=point.event
 val first=rows.first().event.at
 val last=rows.last().event.at
 val span=max(1L,(last-first)/zoom)
 val start=(e.at-span/2).coerceIn(first,max(first,last-span))
 val visible=remember(rows,start,span){rows.filter{it.event.at in start..start+span}}
 LaunchedEffect(playing,rows.size){
  while(playing&&pos<rows.lastIndex){delay(950);pos++}
  playing=false
 }
 Text("${stamp(e.at,"HH:mm:ss")} · ${e.kind}"+if(point.count>1)" × ${point.count}" else "")
 Text(e.detail)
 Canvas(Modifier.fillMaxWidth().height(86.dp).semantics{contentDescription="${visible.size} markers. Top row notifications, middle row interactions, bottom row device state."}){
  repeat(3){lane->
   val y=(lane+.5f)*size.height/3
   drawLine(lilac.copy(.28f),Offset(0f,y),Offset(size.width,y))
  }
  visible.forEach{m->
   val lane=when(m.event.kind){"notification"->0;"interaction","unlock","foreground","pause"->1;else->2}
   val x=(m.event.at-start).toFloat()/span*size.width
   val y=(lane+.5f)*size.height/3
   val color=if(m.event.kind=="gap")Color.Red else if(lane==1)peach else lilac
   m.until?.let{drawLine(color,Offset(x,y),Offset(min(1f,(it-start).toFloat()/span)*size.width,y),4.dp.toPx())}
   drawCircle(color,if(m==point)6.dp.toPx() else 3.dp.toPx(),Offset(x,y))
  }
  val x=(e.at-start).toFloat()/span*size.width
  drawLine(Color.Gray,Offset(x,0f),Offset(x,size.height),2.dp.toPx())
 }
 Text("${stamp(start)} — ${stamp(start+span)} · $zoom×")
 Slider(i.toFloat(),{playing=false;pos=it.roundToInt()},valueRange=0f..max(1,rows.lastIndex).toFloat(),enabled=rows.size>1)
 Row(Modifier.horizontalScroll(rememberScrollState())){
  TextButton({pos=i-1},enabled=i>0){Text("Back")}
  TextButton({if(i==rows.lastIndex)pos=0;playing=!playing}){Text(if(playing)"Pause" else "Play")}
  TextButton({pos=i+1},enabled=i<rows.lastIndex){Text("Next")}
  TextButton({zoom=if(zoom==8)1 else zoom*2}){Text("Zoom")}
  TextButton({details=!details}){Text("Details")}
 }
 if(details){
  Text("${i+1} of ${rows.size} · ${e.origin} · ${e.zone}")
  point.until?.let{Text("Through ${stamp(it,"HH:mm:ss")} · ${(it-e.at)/1000} seconds")}
  if(e.kind=="gap")Text("A monitoring break was recorded. Activity during this gap is unknown.")
 }
}
