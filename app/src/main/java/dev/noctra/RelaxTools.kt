package dev.noctra

import android.media.*
import android.os.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*

@Composable fun Main.Mixer(){
 var levels by remember{mutableStateOf(voices.indices.map{prefs.getFloat("v$it",if(it==0).4f else 0f)})}
 var name by remember{mutableStateOf("")}
 var selected by remember{mutableStateOf("")}
 var names by remember{mutableStateOf(prefs.all.keys.filter{it.startsWith("mix/")}.map{it.removePrefix("mix/")}.sorted())}
 fun apply(values:List<Float>){
  val edit=prefs.edit()
  values.forEachIndexed{i,value->edit.putFloat("v$i",value)}
  edit.apply()
  levels=values
 }
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  voices.forEachIndexed{i,s->
   val tint=listOf(skyBlue,mint,peach,lilac,skyBlue)[i]
   Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    val on=levels[i]>0
    Box(Modifier.clickable{apply(levels.toMutableList().apply{set(i,if(on)0f else .35f)})}.semantics{contentDescription=if(on)"Mute $s" else "Enable $s"}){
     Badge(listOf("rain","waves","flame","sound","sound")[i],if(on)tint else secondary)
    }
    Column(Modifier.weight(1f)){
     Row(verticalAlignment=Alignment.CenterVertically){
      Text(s,Modifier.weight(1f))
      Small(if(on)"${(levels[i]*100).toInt()}%" else "Off")
     }
     Slider(levels[i],{v->apply(levels.toMutableList().apply{set(i,v)})},Modifier.semantics{contentDescription="$s volume"},colors=SliderDefaults.colors(activeTrackColor=if(darkUi)tint else accent,thumbColor=if(darkUi)tint else accent))
    }
   }
  }
 }
 Fold("files","Saved mixes",if(names.isEmpty())"Save these sound levels" else "${names.size} saved"){
 OutlinedTextField(name,{name=it.take(48)},label={Text("Mix name")},singleLine=true)
 val label=name.trim()
 if(label.isNotBlank()&&(label !in names||label==selected)){
  Go(if(selected=="")"Save mix" else "Update mix"){
   prefs.edit().remove("mix/$selected").putString("mix/$label",levels.joinToString(",")).apply()
   names=((names-selected)+label).distinct().sorted()
   selected=label
  }
 }
 if(selected!=""){
  TextButton({name="";selected=""}){Text("Save as a new mix")}
  var confirm by remember(selected){mutableStateOf(false)}
  TextButton({
   if(confirm){
    prefs.edit().remove("mix/$selected").apply()
    names=names-selected;selected="";name=""
   }else confirm=true
  }){Text(if(confirm)"Confirm deletion" else "Delete selected mix")}
 }
 names.forEach{preset->
  TextButton({
   val values=prefs.getString("mix/$preset","").orEmpty().split(",").mapNotNull{it.toFloatOrNull()}
   if(values.size==voices.size)apply(values)
   name=preset;selected=preset
  }){Text("Load · $preset")}
 }
 }
}

@Composable fun Main.Breathing(){
 CardBox{
  Title("Guided breathing")
  var mode by remember{mutableIntStateOf(0)}
  var minutes by remember{mutableIntStateOf(prefs.getInt("minutes",2))}
  var custom by remember{mutableStateOf((0..3).map{prefs.getInt("breath$it",4)})}
  val steps=listOf(listOf(4,0,6,0),listOf(4,4,4,4),listOf(4,7,8,0),custom)[mode]
  val phases=listOf("Inhale","Hold","Exhale","Rest")
  var running by remember{mutableStateOf(false)}
  var phase by remember{mutableIntStateOf(0)}
  var left by remember{mutableIntStateOf(0)}
  val radius=remember{Animatable(72f)}
  val view=androidx.compose.ui.platform.LocalView.current
  LifecycleEventEffect(Lifecycle.Event.ON_STOP){running=false}
  LaunchedEffect(running){
   if(!running)return@LaunchedEffect
   val tone=if(prefs.getBoolean("guidance",false))runCatching{ToneGenerator(AudioManager.STREAM_MUSIC,18)}.getOrNull() else null
   try{
    val finish=SystemClock.elapsedRealtime()+minutes*MIN
    radius.snapTo(72f)
    while(SystemClock.elapsedRealtime()<finish){
     for((index,seconds) in steps.withIndex()){
      if(seconds==0||SystemClock.elapsedRealtime()>=finish)continue
      phase=index
      tone?.startTone(if(index==0)ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP,130)
      if(prefs.getBoolean("haptics",false))view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
      if(!prefs.getBoolean("reduce",false))launch{radius.animateTo(if(index<2)145f else 72f,tween(seconds*1000,easing=LinearEasing))}
      for(t in seconds downTo 1){
       if(SystemClock.elapsedRealtime()>=finish)break
       left=t
       delay(1000)
      }
     }
    }
    running=false
   }finally{tone?.release()}
  }
  if(running){
   Box(Modifier.fillMaxWidth().height(160.dp),contentAlignment=Alignment.Center){
    Box(Modifier.size(radius.value.dp).background(lilac.copy(.4f),CircleShape))
    Text("${phases[phase]} · $left")
   }
   Go("Stop now"){running=false}
  }else{
   Segments(listOf("Gentle","Box","4-7-8","Custom"),mode){mode=it}
   Small(steps.mapIndexedNotNull{i,t->if(t>0)"${phases[i]} $t s" else null}.joinToString(" · "))
   if(mode==3)phases.forEachIndexed{i,label->
    Step("$label · ${custom[i]} s",custom[i],(if(i%2==0)1 else 0)..15){
     custom=custom.toMutableList().apply{set(i,it)}
     prefs.edit().putInt("breath$i",it).apply()
    }
   }
   Step("Duration · $minutes min",minutes,1..30){minutes=it;prefs.edit().putInt("minutes",it).apply()}
   Fold("tune","Guidance options"){
    Option("guidance","Audio cues")
    Option("haptics","Haptic cues")
    Option("reduce","Reduced motion")
   }
   Text("Breathe comfortably. Stop if you feel uncomfortable.")
   Go("Begin breathing"){running=true}
  }
 }
}
