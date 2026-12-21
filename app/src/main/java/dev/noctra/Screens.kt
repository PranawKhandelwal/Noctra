package dev.noctra

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import kotlinx.coroutines.*
import androidx.activity.compose.BackHandler
@Composable fun Step(label:String,v:Int,range:IntRange,step:Int=1,set:(Int)->Unit){
 Row(verticalAlignment=Alignment.CenterVertically){
  Text(label,Modifier.weight(1f))
  TextButton({set(v-step)},Modifier.semantics{contentDescription="Decrease $label"},enabled=v-step>=range.first){Text("−")}
  TextButton({set(v+step)},Modifier.semantics{contentDescription="Increase $label"},enabled=v+step<=range.last){Text("+")}
 }
}
@Composable fun History(n:Night,open:()->Unit){
 val nap=n.source=="Nap"
 LinkRow(if(nap)"nap" else "moon",n.calendarDate().format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))+"  ·  "+duration(n.end()-n.begin()),
  "${stamp(n.begin())} – ${stamp(n.end())}  ·  ${if(nap)"Nap" else n.source}",if(nap)peach else accent,click=open)
}

@Composable fun Main.Report(n:Night,goal:Int,route:(String)->Unit){
 val events by remember(n){app.q.events(n.begin(),n.end())}.collectAsStateWithLifecycle(emptyList())
 val scope=rememberCoroutineScope()
 var start by remember(n){mutableLongStateOf(n.begin())}
 var end by remember(n){mutableLongStateOf(n.end())}
 val history by remember{app.q.nights()}.collectAsStateWithLifecycle(emptyList())
 val moods by remember{app.q.journal()}.collectAsStateWithLifecycle(emptyList())
 val nap=n.source=="Nap"
 Big(if(nap)"Nap report" else "Morning report")
 Small(n.calendarDate().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM"))+" · "+if(n.estimate!=null&&!n.confirmed)"Estimated" else if(n.confirmed)"Confirmed" else n.source)
 var editing by remember(n){mutableStateOf(false)}
 var failure by remember{mutableStateOf("")}
 CardBox{
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
   Column(Modifier.weight(1f)){
    Small("Recorded window")
    Big(duration(end-start))
    if(!nap)Small("Goal · "+duration(goal*MIN))
   }
   if(!nap)Ring((end-start).toFloat()/(goal*MIN),"${((end-start)*100/(goal*MIN)).coerceIn(0,100)}%",96)
  }
  HorizontalDivider(color=secondary.copy(.15f))
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   Metric("moon","Start",stamp(start),lilac)
   Metric("sun","End",stamp(end),peach)
   IconButton({editing=!editing},Modifier.semantics{contentDescription="Edit times"}){Glyph("edit")}
  }
  if(editing){
   Small("Originally recorded · ${stamp(n.start)} – ${stamp(n.finish!!)}")
   Step("Start · ${stamp(start,"MMM d, HH:mm")}",0,-1..1){if(start+it*MIN<end)start+=it*MIN}
   Step("End · ${stamp(end,"MMM d, HH:mm")}",0,-1..1){if(end+it*MIN>start&&end+it*MIN<=now())end+=it*MIN}
   n.wake?.takeIf{it>start&&it<=now()}?.let{w->TextButton({end=w}){Text("Use suggested wake time ${stamp(w)}")}}
  }
  Small("This window can include time awake.")
  if(!n.confirmed||editing)Go(if(editing)"Save times" else "Confirm times"){
   scope.launch{
    try{
     app.q.save(n.copy(confirmed=true,correctedStart=start,correctedEnd=end))
     editing=false
    }catch(e:Exception){failure="Couldn’t save. Try again."}
   }
  }
  if(failure.isNotEmpty())Text(failure)
 }
 CardBox{LinkRow("Journal","Dream journal",if(moods.any{it.id==n.id})"Read or edit this entry" else "Add a dream or morning mood",peach){route("Journal")}}
 Fold("play","Night Replay","${events.count{it.kind=="notification"}} posts · ${events.count{it.kind=="unlock"}} unlocks"){
  Small("A notification doesn’t mean you woke up. Some events may be missing.")
  Replay(events)
 }
 if(!nap)Fold("Insights","Habit score","Goal, timing and phone activity"){
  Score(n,events,history,goal,moods.find{it.id==n.id}?.mood)
  n.evidence?.let{Small("Detection evidence · $it/100. This is a rule-based estimate.")}
 }
 Fold("tune","Manage session","Split, merge or remove"){
  Tools(n,history,route)
  if(n.confirmed&&!n.source.startsWith("Health"))Health(n)
  var reject by remember{mutableStateOf(false)}
  TextButton({if(reject)scope.launch{app.q.save(n.copy(rejected=true));route("Insights")}else reject=true}){Text(if(reject)"Confirm rejection" else "Reject this estimate")}
 }
}

@Composable fun Main.Journal(link:String,fromReport:Boolean=false){
 val entries by remember{app.q.journal()}.collectAsStateWithLifecycle(emptyList())
 var id by rememberSaveable(link){mutableStateOf(if(fromReport)link else "")}
 val entry=entries.find{it.id==id}
 val scope=rememberCoroutineScope()
 Big("Dream journal")
 if(id.isEmpty()){
  if(entries.isEmpty()){
   CardBox{
    Badge("Journal",peach)
    Title("What do you remember?")
    Small("A few words, a mood or a whole story. Your notes stay on this phone.")
    Go("Write an entry"){id=link.ifBlank{uid()}}
   }
  }else{
   Go("New entry"){id=if(link.isNotEmpty()&&entries.none{it.id==link})link else uid()}
   var query by rememberSaveable{mutableStateOf("")}
   OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Search dreams, tags or dates")},singleLine=true)
   val list=entries.filter{(it.title+it.body+it.tags+it.notes+stamp(it.at,"yyyy-MM-dd")).contains(query,true)}
   if(list.isEmpty())Small("No matching entries.")
   var limit by remember(query){mutableIntStateOf(12)}
   list.take(limit).forEach{e->
    CardBox{LinkRow("Journal",e.title.ifBlank{stamp(e.at,"EEE, d MMM")},"${stamp(e.at,"d MMM")} · Mood ${e.mood}/5",peach){id=e.id}}
   }
   if(list.size>limit)TextButton({limit+=12}){Text("Show more")}
  }
  return
 }
 BackHandler{id=""}
 key(id,entry){
  var title by remember{mutableStateOf(entry?.title.orEmpty())}
  var body by remember{mutableStateOf(entry?.body.orEmpty())}
  var tags by remember{mutableStateOf(entry?.tags.orEmpty())}
  var notes by remember{mutableStateOf(entry?.notes.orEmpty())}
  var vivid by remember{mutableIntStateOf(entry?.vividness?:0)}
  var mood by remember{mutableIntStateOf(entry?.mood?:3)}
  var error by remember{mutableStateOf("")}
  Small(if(id==link&&link.isNotBlank())"Linked to your sleep report" else stamp(entry?.at?:now(),"EEEE, d MMM"))
  CardBox{
   OutlinedTextField(title,{title=it},Modifier.fillMaxWidth(),label={Text("Title")})
   OutlinedTextField(body,{body=it},Modifier.fillMaxWidth(),label={Text("What happened in your dream?")},minLines=4)
   Dictate{body=(body+" "+it).trim()}
   Step("Morning mood · $mood/5",mood,1..5){mood=it}
  }
  Fold("edit","More details","Vividness, tags and personal notes"){
   Step("Vividness · "+if(vivid==0)"Unset" else "$vivid/5",vivid,0..5){vivid=it}
   OutlinedTextField(tags,{tags=it},Modifier.fillMaxWidth(),label={Text("Tags")})
   OutlinedTextField(notes,{notes=it},Modifier.fillMaxWidth(),label={Text("Personal notes")},minLines=2)
  }
  Go("Save entry"){scope.launch{
   try{app.q.write(Entry(id,title,body,mood,tags,entry?.at?:now(),vivid,notes));id=""}
   catch(e:Exception){error="Couldn’t save this entry."}
  }}
  if(error.isNotBlank())Text(error)
  if(entry!=null){
   var deleting by remember{mutableStateOf(false)}
   TextButton({if(deleting)scope.launch{app.q.remove(entry);id=""}else deleting=true}){Text(if(deleting)"Delete permanently?" else "Delete entry")}
  }
 }
}
