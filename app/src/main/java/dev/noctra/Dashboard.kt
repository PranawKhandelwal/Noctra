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

@Composable fun Ring(fraction:Float,label:String,size:Int=100){
 val progress by animateFloatAsState(fraction.coerceIn(0f,1f),tween(700),label="Goal progress")
 val ink=accent
 val end=if(darkUi)mint else Color(0xff157e94)
 Box(Modifier.size(size.dp),contentAlignment=Alignment.Center){
  Canvas(Modifier.fillMaxSize().padding(6.dp)){
   val stroke=Stroke(9.dp.toPx(),cap=StrokeCap.Round)
   drawCircle(ink.copy(.16f),style=stroke)
   if(progress>0f)rotate(-90f){
    drawArc(Brush.sweepGradient(listOf(ink,skyBlue,end,ink)),0f,360f*progress,false,style=stroke)
   }
  }
  Column(horizontalAlignment=Alignment.CenterHorizontally){
   if(label.isBlank())Glyph("moon",ink,30) else {
    Text(label,fontSize=20.sp,fontWeight=FontWeight.Bold)
    Text("of goal",color=secondary,fontSize=12.sp)
   }
  }
 }
}
@Composable fun Metric(icon:String,title:String,value:String,color:Color){
 Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Glyph(icon,if(darkUi)color else accent,21)
  Column{
   Small(title)
   Text(value,fontSize=20.sp,fontWeight=FontWeight.Medium,lineHeight=26.sp)
  }
 }
}
@Composable fun WindowCard(n:Night?,goal:Int,open:(String)->Unit){
 val span=n?.let{(it.end()-it.begin()).coerceAtLeast(0)}?:0
 val fraction=span.toFloat()/(goal*MIN)
 val track=if(n==null)"Sleep goal" else when(n.calendarDate()){
  LocalDate.now()->"Last night"
  else->"Latest sleep · "+stamp(n.end(),"d MMM")
 }
 val shape=RoundedCornerShape(28.dp)
 val color=if(darkUi)Color(0xff2b3459) else Color(0xfff5f5ff)
 Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(color,plate)))
  .border(1.dp,accent.copy(.16f),shape).then(if(n!=null)Modifier.clickable{open(n.id)} else Modifier).padding(20.dp),
  verticalArrangement=Arrangement.spacedBy(16.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text(track,color=accent,fontSize=15.sp,fontWeight=FontWeight.Medium)
    Text(if(n==null)duration(goal*MIN) else duration(span),fontSize=36.sp,lineHeight=42.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.SemiBold)
    Small(when{
     n==null->"Track a night to see your progress"
     n.source=="Estimated"&&!n.confirmed->"Estimated · Review times"
     else->"Goal · "+duration(goal*MIN)
    })
   }
   Ring(fraction,when{n==null->"";fraction>1f->"100%";fraction in .00000001f.. .00999f->"<1%";else->"${(fraction*100).toInt()}%"},106)
  }
  if(n!=null){
   HorizontalDivider(color=secondary.copy(.14f))
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
    Metric("moon","Bedtime",stamp(n.begin()),lilac)
    Metric("sun","Wake-up",stamp(n.end()),peach)
    Glyph("next",secondary,17)
   }
  }
 }
}
@Composable fun Main.Hub(page:String,time:Long,goal:Int,done:List<Night>,active:Night?,track:(String)->Unit,go:(String)->Unit,open:(String)->Unit){
 val today=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
 val hello=when(today.hour){in 5..11->"Good morning";in 12..16->"Good afternoon";else->"Good evening"}
 if(active!=null){
  val events by remember(active.id){app.q.events(active.start,Long.MAX_VALUE)}.collectAsStateWithLifecycle(emptyList())
  val paused=events.lastOrNull{it.kind=="pause"||it.kind=="resume"}?.kind=="pause"
  val target=active.start+(if(active.source=="Nap")prefs.getInt("nap",20) else goal)*MIN
  Big(if(paused)"Taking a break" else if(active.source=="Nap")"Nap in progress" else "Rest easy")
  Bedside(time)
  Column(Modifier.fillMaxWidth().padding(vertical=18.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
   Ring((time-active.start).toFloat()/(target-active.start),"",126)
   val seconds=(time-active.start).coerceAtLeast(0)/1000
   Text("%02d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60),fontSize=45.sp,lineHeight=54.sp,fontWeight=FontWeight.Light)
   Small("Time since start")
  }
  CardBox{
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround){
    Metric("moon","Started",stamp(active.start),lilac)
    Metric("sun","Target",stamp(target),peach)
   }
   HorizontalDivider(color=secondary.copy(.15f))
   LinkRow("sound",if(Sounds.playing)"Soundscape playing" else "Relaxing sounds",
    if(Sounds.playing)"${((Sounds.until-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0)/MIN)+1} min remaining" else "Play a sleep mix"){go("Relax")}
   val posts=events.count{it.kind=="notification"}
   if(posts>0)Small("$posts notifications recorded")
   active.wake?.let{Small("Possible wake time · ${stamp(it)}")}
  }
  Go("I'm awake"){track("end")}
  TextButton({track(if(paused)"resume" else "pause")},Modifier.fillMaxWidth()){Text(if(paused)"Resume sleep" else "Temporarily awake")}
  return
 }
 val auto=prefs.getBoolean("auto",false)
 val permitted=canReviewUsage()
 val mode=if(auto&&permitted)"Automatic review on" else "Manual tracking"
 if(page=="Home"){
  Column(Modifier.fillMaxWidth(.78f),verticalArrangement=Arrangement.spacedBy(4.dp)){
   Big(hello+prefs.getString("name","").orEmpty().takeIf{it.isNotBlank()}?.let{", $it"}.orEmpty())
   Small(stamp(time,"EEEE, d MMMM"))
  }
  WindowCard(done.firstOrNull{it.source!="Nap"},goal,open)
 }else{
  Big("Sleep")
  Small("Start a session when you’re ready to rest.")
  CardBox{
   LinkRow("moon","Nightly goal",duration(goal*MIN)){go("Profile")}
   LinkRow("clock","Nap timer","${prefs.getInt("nap",20)} minutes",peach){go("Reminders")}
  }
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Button({track("Manual")},Modifier.weight(1.55f).heightIn(min=56.dp),shape=RoundedCornerShape(18.dp),contentPadding=PaddingValues(10.dp)){
   Glyph("Sleep",LocalContentColor.current,22);Spacer(Modifier.width(9.dp));Text("Start sleep",fontSize=16.sp,fontWeight=FontWeight.SemiBold)
  }
  Button({track("Nap")},Modifier.weight(1f).heightIn(min=56.dp),shape=RoundedCornerShape(18.dp),colors=ButtonDefaults.buttonColors(containerColor=plate,contentColor=accent),contentPadding=PaddingValues(8.dp)){
   Glyph("nap",accent,19);Spacer(Modifier.width(7.dp));Text("Nap",fontSize=16.sp)
  }
 }
 val next=schedule().upcoming(today)
 val at=next.toInstant().toEpochMilli()
 if(page=="Home"){
  CardBox{
   Row(Modifier.fillMaxWidth().clip(panel).clickable{go("Schedule")}.heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically){
    Title("Tonight")
    Spacer(Modifier.weight(1f))
    Text("Edit schedule",color=accent,fontSize=14.sp)
   }
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
    Metric("moon","Bedtime",stamp(at),lilac)
    HorizontalDivider(Modifier.weight(1f).padding(horizontal=18.dp),color=secondary.copy(.22f))
    Metric("sun","Wake-up",stamp(at+goal*MIN),peach)
   }
   Small("Wind down at ${stamp(at-prefs.getInt("wind",30)*MIN)} · Bed in ${duration(at-time)}")
  }
  CardBox{
   LinkRow("Insights","Sleep trends",if(done.isEmpty())"See your progress over time" else "Weekly summary and history",mint){go("Insights")}
   LinkRow("pulse",mode,if(auto&&!permitted)"Usage access needed" else "Tracking settings",skyBlue){go("Tracking settings")}
  }
 }else{
  Plan(goal,time)
  CardBox{
   LinkRow("Relax","Wind down","Sounds and breathing",mint){go("Relax")}
   LinkRow("bell","Reminders","Bedtime and naps",peach){go("Reminders")}
   LinkRow("pulse",mode,"Tracking settings",skyBlue){go("Tracking settings")}
  }
 }
}
