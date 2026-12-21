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

import kotlin.math.*

@Composable fun Main.Insights(done:List<Night>,goal:Int,open:(String)->Unit){
 Big("Insights")
 var view by rememberSaveable{mutableIntStateOf(0)}
 Segments(listOf("Trends","Calendar","History"),view){view=it}
 when(view){
  1->Calendar(done,goal,open)
  2->{
   var search by rememberSaveable{mutableStateOf("")}
   OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),label={Text("Find a date, nap or tracking mode")},singleLine=true)
   val result=done.filter{(stamp(it.begin(),"EEE, d MMM yyyy")+" "+it.calendarDate()+" "+it.source).contains(search,true)}
   if(result.isEmpty())Small(if(done.isEmpty())"Completed sessions will appear here." else "No matching sessions.")
   var limit by remember(search){mutableIntStateOf(20)}
   if(result.isNotEmpty())CardBox{result.take(limit).forEach{n->History(n){open(n.id)}}}
   if(result.size>limit)TextButton({limit+=20}){Text("Show more")}
  }
  else->{
   var range by rememberSaveable{mutableIntStateOf(1)}
   val days=listOf(1,7,30,365)[range]
   val today=LocalDate.now()
   val earliest=today.minusDays(days-1L)
   val period=remember(days,done,today){done.filter{it.calendarDate() in earliest..today}}
   val nights=period.filter{it.source!="Nap"}
   val spans=nights.map{it.end()-it.begin()}
   val average=meanSpan(nights)
   Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
    listOf("Day","Week","Month","Year").forEachIndexed{i,label->
     TextButton({range=i},colors=ButtonDefaults.textButtonColors(containerColor=if(range==i)accent.copy(.15f) else Color.Transparent,contentColor=if(range==i)accent else secondary)){
      Text(label)
     }
    }
   }
   CardBox{
    Small(if(days==1)"Sleep today" else "Average sleep window")
    Big(average?.let{duration(it)}?:"No nights yet")
    if(average==null)Small("Your sleep chart fills in as you track nights in this period.")
    else{
     if(days>1)SleepBars(nights,days,goal,today,open)
     HorizontalDivider(color=secondary.copy(.16f))
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
      Column{Small("At goal");Title("${spans.count{it>=goal*MIN}} of ${nights.size}")}
      Column{Small("Below goal in total");Title(duration(spans.sumOf{max(0L,goal*MIN-it)}))}
     }
    }
   }
   if(nights.isNotEmpty()){
    Fold("Insights","Compare periods","Timing, consistency and phone activity"){Patterns(done,days,goal)}
   }
   if(period.isNotEmpty())CardBox{
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
     Title("Recent sessions")
     TextButton({view=2}){Text("See all")}
    }
    period.take(3).forEach{n->History(n){open(n.id)}}
   }
  }
 }
}
@Composable fun SleepBars(nights:List<Night>,days:Int,goal:Int,today:LocalDate,open:(String)->Unit){
 val count=when(days){7->7;30->6;else->12}
 val groups=remember(nights,days,today){
  (0 until count).map{i->
   val start=today.minusDays(days-1L).plusDays((i*days/count).toLong())
   val end=today.minusDays(days.toLong()).plusDays(((i+1)*days/count).toLong())
   start to nights.filter{it.calendarDate() in start..end}
  }
 }
 var choice by remember(groups){mutableIntStateOf(groups.indexOfLast{it.second.isNotEmpty()}.coerceAtLeast(0))}
 val maximum=max(goal*MIN,groups.maxOf{meanSpan(it.second)?:0L})*1.12
 val tone=if(darkUi)mint else Color(0xff14816e)
 Box(Modifier.fillMaxWidth().height(152.dp)){
  val line=secondary
  Canvas(Modifier.fillMaxWidth().height(126.dp)){
   val level=size.height*(1-goal*MIN/maximum).toFloat()
   drawLine(line.copy(.6f),Offset(0f,level),Offset(size.width,level),1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(7f,6f)))
  }
  Row(Modifier.fillMaxSize()){
   groups.forEachIndexed{i,(date,list)->
    val span=meanSpan(list)
    val label=date.format(java.time.format.DateTimeFormatter.ofPattern(when(days){7->"EEEEE";30->"d";else->"MMMMM"}))
    val color=if((span?:0)>=goal*MIN)tone else accent
    Column(Modifier.weight(1f).clip(panel).clickable{choice=i}.semantics{contentDescription="$date · "+(span?.let{duration(it)}?:"No session")},horizontalAlignment=Alignment.CenterHorizontally){
     Box(Modifier.fillMaxWidth().height(126.dp),contentAlignment=Alignment.BottomCenter){
      Box(Modifier.fillMaxWidth(.54f).height(if(span==null)3.dp else max(6.0,126*span/maximum).dp).background(if(span==null)secondary.copy(.25f) else color.copy(if(i==choice)1f else .58f),CircleShape))
     }
     Text(label,fontSize=12.sp,color=if(i==choice)accent else secondary)
    }
   }
  }
 }
 val (day,records)=groups[choice]
 val period=if(days==7)day.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d")) else "From "+day.format(java.time.format.DateTimeFormatter.ofPattern("MMM d"))
 val caption=meanSpan(records)?.let{duration(it)}?:"No session"
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
  Small("$period · $caption")
  if(records.size==1)TextButton({open(records.first().id)}){Text("Report")}
 }
 Small("Dashed line · ${duration(goal*MIN)} goal")
}
